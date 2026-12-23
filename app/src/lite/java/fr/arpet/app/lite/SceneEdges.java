package fr.arpet.app.lite;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Straight camera edges, independent of gravity and the estimated floor.
 * Pixel centres are integers, with (0,0) at the bottom left as in GroundFlow.
 * A line is an image observation only. It carries no range or object identity. */
final class SceneEdges {
    record Segment(double x0,double y0,double x1,double y1,double strength){}
    /** Alternatives are the distinct reserve candidates examined beyond the
     * initial 36. Promoted counts those actually included in the output. */
    record Detection(List<Segment> segments,int alternatives,int promoted){}
    private static final Detection EMPTY=new Detection(Collections.emptyList(),0,0);
    private static final int LIMIT=36,KEEP=24;
    private static final ThreadLocal<Workspace> WORK=new ThreadLocal<>();

    private SceneEdges(){}

    static List<Segment> detect(GroundFlow.Frame frame){
        return detectDetailed(frame).segments();
    }

    static Detection detectDetailed(GroundFlow.Frame frame){
        if(frame==null||frame.width()<8||frame.height()<8||Thread.currentThread().isInterrupted())
            return EMPTY;
        int w=frame.width(),h=frame.height();
        Workspace work=WORK.get();
        if(work==null||work.width!=w||work.height!=h){
            work=new Workspace(w,h);
            WORK.set(work);
        }
        return work.detect(frame.grey());
    }

    /** Reuse primitive buffers between frames on the visual worker. No camera
     * frame is retained and growth of each chain consumes its source pixels. */
    private static final class Workspace {
        final int width,height;
        final short[] smooth,gx,gy;
        final int[] energy,next;
        final int[] bins=new int[256];
        // A reserve by location and direction, rather than a second global
        // top-N list that the same set of parallel slats could also fill.
        final Segment[] reserve=new Segment[6*6*4],pool=new Segment[LIMIT+reserve.length];
        final double[] crowding=new double[pool.length];
        int count,first,last;
        double su,sv,suu,suv,svv,total;

        Workspace(int w,int h){
            width=w;height=h;
            smooth=new short[w*h];gx=new short[w*h];gy=new short[w*h];
            energy=new int[w*h];next=new int[w*h];
        }

        Detection detect(byte[] image){
            int noise=filter(image);
            if(Thread.currentThread().isInterrupted())return EMPTY;
            peaks(noise);
            Arrays.fill(reserve,null);
            List<Segment> lines=new ArrayList<>(LIMIT+1);
            for(int i=bins.length-1;i>=0;i--){
                if(Thread.currentThread().isInterrupted())return EMPTY;
                for(int p=bins[i];p!=0;p=next[p]){
                    if(gx[p]==0&&gy[p]==0)continue;
                    Segment line=trace(p);
                    if(line==null)continue;
                    Segment extra=insert(lines,line);
                    if(extra!=null&&extra.strength>=.07)offer(extra);
                }
            }
            return select(lines);
        }

        void offer(Segment s){
            int x=(int)((s.x0+s.x1)*3/width),y=(int)((s.y0+s.y1)*3/height);
            int angle=(int)Math.round(Math.atan2(s.y1-s.y0,s.x1-s.x0)*(4/Math.PI))&3;
            int bin=4*(6*y+x)+angle;
            if(reserve[bin]==null||s.strength>reserve[bin].strength)reserve[bin]=s;
        }

        /** Keep the strongest two thirds. For the remaining places, lower
         * the priority of directions and neighbourhoods already well covered.
         * Neither the strength nor the order used downstream is redefined. */
        Detection select(List<Segment> lines){
            var result=Collections.unmodifiableList(lines);
            if(lines.size()<LIMIT)return new Detection(result,0,0);
            int n=LIMIT;
            for(int i=0;i<LIMIT;i++)pool[i]=lines.get(i);
            double floor=.35*pool[LIMIT-1].strength;
            candidate: for(var s:reserve){
                if(s==null||s.strength<floor)continue;
                // This edge may have left the top 36 before a stronger
                // version of the same contour arrived. Keep only the latter.
                for(int i=0;i<LIMIT;i++)if(duplicate(pool[i],s))continue candidate;
                pool[n++]=s;
            }
            if(n==LIMIT)return new Detection(result,0,0);
            boolean parallel=true;
            for(int i=1;i<n&&parallel;i++)parallel=sinSquared(pool[0],pool[i])<.045;
            if(parallel)return new Detection(result,n-LIMIT,0);
            Arrays.fill(crowding,KEEP,n,1);
            int promoted=0;
            for(int i=0;i<LIMIT;i++){
                int best=i;
                if(i>=KEEP){
                    double score=-1;
                    for(int j=KEEP;j<n;j++){
                        var c=pool[j];
                        if(c!=null&&c.strength>score*crowding[j]){
                            best=j;score=c.strength/crowding[j];
                        }
                    }
                    if(best>=LIMIT)promoted++;
                    lines.set(i,pool[best]);
                }
                Segment chosen=pool[best];pool[best]=null;
                for(int j=KEEP;j<n;j++){
                    var c=pool[j];
                    if(c==null)continue;
                    // Continuous overlap in direction (within ~22 degrees)
                    // and proximity (within one third of the frame).
                    double same=Math.max(0,1-7*sinSquared(chosen,c));
                    if(best>=LIMIT&&j>=LIMIT&&same>0&&duplicate(chosen,c)){pool[j]=null;continue;}
                    double dx=(chosen.x0+chosen.x1-c.x0-c.x1)*1.5/width;
                    double dy=(chosen.y0+chosen.y1-c.y0-c.y1)*1.5/height;
                    double near=Math.max(0,1-dx*dx-dy*dy);
                    crowding[j]+=.11*same+.15*near*(1+same);
                }
            }
            lines.sort((a,b)->Double.compare(b.strength,a.strength));
            return new Detection(result,n-LIMIT,promoted);
        }

        /** The median absolute mixed difference mostly ignores long borders
         * and ramps. Estimate noise on disjoint 2x2 cells of this exposure. */
        int filter(byte[] image){
            int w=width,h=height,n=0;
            Arrays.fill(bins,0);
            for(int y=1;y<h;y+=2)for(int x=1,p=y*w+1;x<w;x+=2,p+=2){
                int d=(image[p]&255)+(image[p-w-1]&255)-(image[p-1]&255)-(image[p-w]&255);
                bins[Math.min(255,Math.abs(d))]++;n++;
            }
            int noise=0,remaining=n/2;
            while(remaining>bins[noise]){
                remaining-=bins[noise];
                noise++;
            }
            for(int y=1;y<h-1;y++)for(int x=1,p=y*w+1;x<w-1;x++,p++){
                int sum=(image[p-w-1]&255)+(image[p-w+1]&255)+(image[p+w-1]&255)+(image[p+w+1]&255)
                    +2*((image[p-w]&255)+(image[p+w]&255)+(image[p-1]&255)+(image[p+1]&255))
                    +4*(image[p]&255);
                smooth[p]=(short)sum;
            }
            // Sobel on the binomial blur. A step of one grey level gives
            // a peak of 48. A squared norm suffices until a chain is grown.
            for(int y=2;y<h-2;y++)for(int x=2,p=y*w+2;x<w-2;x++,p++){
                int a=smooth[p+w+1]-smooth[p-w-1],b=smooth[p-w+1]-smooth[p+w-1];
                int dx=a+b+2*(smooth[p+1]-smooth[p-1]);
                int dy=a-b+2*(smooth[p+w]-smooth[p-w]);
                gx[p]=(short)dx;gy[p]=(short)dy;
                energy[p]=dx*dx+dy*dy;
            }
            return noise;
        }

        /** Use distinct strong seeds first. Weaker peaks may extend an edge.
         * A deterministic tie break keeps one response on an exact pixel step. */
        void peaks(int noise){
            int weak=Math.max(2*48,noise*44),strong=Math.max(3*48,noise*66);
            Arrays.fill(bins,0);
            for(int y=3;y<height-3;y++)for(int x=3,p=y*width+3;x<width-3;x++,p++){
                int e=energy[p],dx=Math.abs(gx[p]),dy=Math.abs(gy[p]);
                int d=dx>=dy?1:width;
                if(e<weak*weak||e<=energy[p-d]||e<energy[p+d]){
                    gx[p]=gy[p]=0;
                }else if(e>=strong*strong){
                    int bin=Math.min(255,(dx+dy)/48);
                    next[p]=bins[bin];bins[bin]=p;
                }
            }
        }

        /** Fit v=a*u+b, choosing the axis with the larger tangent as u.
         * Refining the normal peak gives half-pixel steps, even on a crisp
         * horizontal edge. Update moments in place for both growth directions. */
        void add(int p,boolean horizontal){
            boolean normalX=Math.abs(gx[p])>=Math.abs(gy[p]);
            int d=normalX?1:width;
            double offset=.5*(energy[p+d]-energy[p-d])/(2*energy[p]-energy[p-d]-energy[p+d]);
            double x=p%width+(normalX?offset:0),y=p/width+(normalX?0:offset);
            double u=horizontal?x:y,v=horizontal?y:x;
            su+=u;sv+=v;suu+=u*u;suv+=u*v;svv+=v*v;count++;
            total+=Math.sqrt(energy[p])/48;
            gx[p]=gy[p]=0;
        }

        Segment trace(int seed){
            int dx=gx[seed],dy=gy[seed];
            boolean horizontal=Math.abs(dx)<Math.abs(dy);
            int u0=horizontal?seed%width:seed/width;
            int end=(horizontal?width:height)-3,far=(horizontal?height:width)-3;
            int stride=horizontal?width:1;
            double slope=horizontal?-(double)dx/dy:-(double)dy/dx;
            first=last=u0;count=0;su=sv=suu=suv=svv=total=0;
            add(seed,horizontal);
            for(int sign=1;sign>=-1;sign-=2){
                int gaps=0;
                for(int u=u0+sign;u>=3&&u<end&&gaps<=2;u+=sign){
                    if(count>=4)slope=(count*suv-su*sv)/(count*suu-su*su);
                    double v=(sv+slope*(count*u-su))/count;
                    int middle=(int)Math.round(v),best=0;
                    double distance=1.65;
                    for(int j=Math.max(3,middle-2);j<=Math.min(far-1,middle+2);j++){
                        int p=(horizontal?u:u*width)+j*stride;
                        int dot=gx[p]*dx+gy[p]*dy;
                        if(dot<=0||Math.abs(gx[p]*dy-gy[p]*dx)>.70*dot)continue;
                        double error=Math.abs(j-v);
                        if(error<distance){distance=error;best=p;}
                    }
                    if(best==0){gaps++;continue;}
                    gaps=0;
                    first=Math.min(first,u);last=Math.max(last,u);
                    add(best,horizontal);
                }
            }
            int span=last-first;
            if(count<12||count<.70*(span+1))return null;
            slope=(count*suv-su*sv)/(count*suu-su*su);
            double variance=(svv-sv*sv/count-slope*(suv-su*sv/count))/(count*(1+slope*slope));
            double length=span*Math.sqrt(1+slope*slope);
            if(length<15||variance>.36)return null;
            double start=(sv+slope*(count*first-su))/count,finish=start+slope*span;
            if(start<0||finish<0||start>far+2||finish>far+2)return null;
            double contrast=total/count;
            double strength=length/(length+26)*contrast/(contrast+12)*count/(span+1)
                /(1+Math.max(0,variance));
            return horizontal?new Segment(first,start,last,finish,strength)
                :new Segment(start,first,finish,last,strength);
        }
    }

    /** Thin painted lines can contribute two almost coincident borders.
     * Suppress only overlapping, parallel supports, strongest first. */
    private static boolean duplicate(Segment a,Segment b){
        double x=a.x1-a.x0,y=a.y1-a.y0,n=Math.sqrt(x*x+y*y);
        double u=b.x0-a.x0,v=b.y0-a.y0,s=b.x1-a.x0,t=b.y1-a.y0;
        if(Math.abs(x*v-y*u)>3.2*n||Math.abs(x*t-y*s)>3.2*n)return false;
        double left=(x*u+y*v)/n,right=(x*s+y*t)/n;
        double overlap=Math.min(n,Math.max(left,right))-Math.max(0,Math.min(left,right));
        return overlap>=.55*Math.min(n,Math.abs(right-left));
    }

    /** A thin stroke has two close, equally long edges. Their relative
     * contrast can reverse with sensor noise. Keep its centre stable between
     * views instead of jumping from one side to the other. */
    private static Segment centre(Segment a,Segment b){
        if(b.strength<.65*a.strength)return a;
        boolean flip=(a.x1-a.x0)*(b.x1-b.x0)+(a.y1-a.y0)*(b.y1-b.y0)<0;
        double x=flip?b.x1:b.x0,y=flip?b.y1:b.y0,u=flip?b.x0:b.x1,v=flip?b.y0:b.y1;
        if(Math.hypot(a.x0-x,a.y0-y)>4||Math.hypot(a.x1-u,a.y1-v)>4)return a;
        double x0=(a.x0+x)*.5,y0=(a.y0+y)*.5,x1=(a.x1+u)*.5,y1=(a.y1+v)*.5;
        return Math.hypot(x1-x0,y1-y0)<15?a:new Segment(x0,y0,x1,y1,a.strength);
    }

    private static double sinSquared(Segment a,Segment b){
        double x=a.x1-a.x0,y=a.y1-a.y0,u=b.x1-b.x0,v=b.y1-b.y0;
        double cross=x*v-y*u;
        return cross*cross/((x*x+y*y)*(u*u+v*v));
    }

    private static Segment insert(List<Segment> lines,Segment line){
        int i=0;
        while(i<lines.size()&&lines.get(i).strength>=line.strength){
            if(duplicate(lines.get(i),line)){
                lines.set(i,centre(lines.get(i),line));
                return null;
            }
            i++;
        }
        if(i==LIMIT)return line;
        for(int j=lines.size()-1;j>=i;j--){
            if(duplicate(line,lines.get(j)))line=centre(line,lines.remove(j));
        }
        lines.add(i,line);
        return lines.size()>LIMIT?lines.remove(LIMIT):null;
    }
}
