package fr.arpet.app.lite;

import fr.arpet.app.lite.DepthSweep.View;
import fr.arpet.app.lite.SceneTriangulation.Camera;
import java.util.ArrayList;
import java.util.Arrays;

/** Gravity-aligned contours carry a range even when there is no visible
 * baseboard and the interior has too little texture for a patch match. */
final class UprightSweep {
    record Review(long time,int detected,int panels,int pixels,float[] spans){
        static final Review EMPTY=new Review(0,0,0,0,new float[0]);
    }
    private Review latest=Review.EMPTY;
    private int painted;
    Review latest(){return latest;}
    void begin(){latest=Review.EMPTY;painted=0;}

    private static final int LIMIT=10;
    private static double cross(double x,double z,double u,double v){return x*v-z*u;}
    private record Edge(int at,double slope,double vx,double vz,int sign,int low,int high,
                        int left,int right,int value){
        double x(double offset){return at+slope*offset;}
    }
    private record Survey(Camera c,Edge[] lines){}
    private record Rim(Edge edge,double range){}
    private record Pair(double range,double angle,int frame,int colour){}
    private final Survey[] cache=new Survey[9];
    private int pos;
    void clear(){Arrays.fill(cache,null);pos=0;begin();}
    private Survey survey(View now){
        var c=now.camera();
        for(var s:cache)if(s!=null&&s.c==c)return s;
        var s=new Survey(c,scan(now));cache[pos]=s;pos=(pos+1)%cache.length;
        return s;
    }

    private Edge[] scan(View now){
        var c=now.camera();var f=now.image();
        int w=f.width(),h=f.height();
        if(c.up().y()<.47||Math.abs(c.right().y())>.31)return new Edge[0];
        // Scan only the projected direction of gravity. Signed sides
        // distinguish the two borders of the same low-texture face.
        var candidates=new ArrayList<Edge>();
        for(int x=-5;x<w+5;x++){
            var ray=c.ray(x,c.cy());
            double norm=Math.hypot(ray.x(),ray.z());
            double vx=ray.x()/norm,vz=ray.z()/norm;
            double slope=-c.fx()*cross(vx,vz,c.up().x(),c.up().z())/(c.fy()*cross(vx,vz,c.right().x(),c.right().z()));
            int pos=0,neg=0,left=0,right=0,al=0,ar=0,top=-1,bottom=h,lo=h,hi=-1,p=0,n=0;
            for(int y=3;y<h-3;y+=4){
                int u=(int)Math.round(x+slope*(y-c.cy()));
                if(u<4||u>=w-4||now.mask()!=null&&SceneObjects.moving(now.mask().label(u,y)))continue;
                int a=(f.at(u-2,y)+f.at(u-1,y))/2,b=(f.at(u+2,y)+f.at(u+1,y))/2;
                int d=b-a;
                if(d>=19){
                    pos+=Math.min(65,d);left+=f.at(u-4,y);right+=f.at(u+4,y);
                    top=y;if(bottom>y)bottom=y;p++;
                }else if(d<=-19){
                    neg+=Math.min(65,-d);al+=f.at(u-4,y);ar+=f.at(u+4,y);
                    hi=y;if(lo>y)lo=y;n++;
                }
            }
            if(p>=11&&top-bottom<=7*p&&pos>=neg)
                candidates.add(new Edge(x,slope,vx,vz,1,bottom,top,left/p,right/p,pos));
            if(n>=11&&hi-lo<=7*n&&neg>pos)
                candidates.add(new Edge(x,slope,vx,vz,-1,lo,hi,al/n,ar/n,neg));
        }
        candidates.sort((a,b)->Integer.compare(b.value,a.value));
        var lines=new Edge[LIMIT];int count=0;
        outer:for(var line:candidates){
            for(int i=0;i<count;i++)if(Math.abs(lines[i].at-line.at)<5)continue outer;
            lines[count++]=line;
            if(count==LIMIT)break;
        }
        return Arrays.copyOf(lines,count);
    }

    // In the horizontal plane, intersect the current bearing with
    // measurements from two separated camera directions. A plausible
    // competing range is a reason to discard the whole edge.
    private Rim fit(Camera c,Edge edge,Survey[] all){
        var hits=new ArrayList<Pair>();
        for(int i=0;i<all.length;i++){
            var s=all[i];
            double dx=s.c.centre().x()-c.centre().x(),dz=s.c.centre().z()-c.centre().z();
            double shift=cross(dx,dz,edge.vx,edge.vz);
            if(Math.abs(shift)<.052)continue;
            for(var e:s.lines){
                double sin=cross(edge.vx,edge.vz,e.vx,e.vz);
                if(e.sign!=edge.sign||Math.abs(sin)<.026||edge.vx*e.vx+edge.vz*e.vz<.77)continue;
                double r=cross(dx,dz,e.vx,e.vz)/sin;
                if(r<.42||r>3.1||shift/sin<.22)continue;
                int colour=Math.abs(e.left-edge.left)+Math.abs(e.right-edge.right);
                if(colour>104)continue;
                hits.add(new Pair(r,sin,i,colour));
            }
        }
        double best=-1,range=0,rival=-1;
        for(int i=0;i<hits.size();i++)for(int j=0;j<i;j++){
            var a=hits.get(i);var b=hits.get(j);
            if(a.frame==b.frame||Math.abs(a.angle-b.angle)<.024)continue;
            double r=(a.range+b.range)*.5;
            double diff=Math.abs(a.range-b.range);
            if(diff>.045+.11*r)continue;
            double score=1-diff/(.08+.22*r)-(a.colour+b.colour)*.002+Math.min(.2,Math.abs(a.angle-b.angle));
            if(score>best){
                if(Math.abs(r-range)>.21*r)rival=best;
                best=score;range=r;
            }else if(Math.abs(r-range)>.21*range)rival=Math.max(rival,score);
        }
        if(best<.48||best-rival<.14)return null;
        return new Rim(edge,range);
    }

    byte[] extend(View now,View key,View[] checks,int n,byte[] field){
        begin();
        var a=survey(now);
        if(a.lines.length<2){
            latest=new Review(a.c.time(),a.lines.length,0,0,Review.EMPTY.spans);
            return field;
        }
        var old=new Survey[n+1];old[0]=survey(key);
        for(int i=0;i<n;i++)old[i+1]=survey(checks[i]);
        var rims=new ArrayList<Rim>();
        for(var e:a.lines){
            var fit=fit(a.c,e,old);
            if(fit!=null)rims.add(fit);
        }
        rims.sort((x,y)->x.edge.at-y.edge.at);
        // Four coordinates per triangulated edge for the diagnostic overlay.
        // Its full measured span is distinct from the rows allowed to occlude.
        float[] spans=new float[4*rims.size()];
        int next=0,panels=0;
        for(var rim:rims){
            var e=rim.edge;
            spans[next++]=(float)(a.c.centre().x()+rim.range*e.vx);
            spans[next++]=(float)(a.c.centre().z()+rim.range*e.vz);
            spans[next++]=(float)height(a.c,rim,e.low);
            spans[next++]=(float)height(a.c,rim,e.high);
        }
        for(int i=1;i<rims.size();i++){
            var l=rims.get(i-1);var r=rims.get(i);
            if(r.edge.at-l.edge.at<18||Math.abs(l.range-r.range)>.72)continue;
            int before=painted;
            field=panel(now,l,r,key,checks,n,field);
            if(painted>before)panels++;
        }
        latest=new Review(a.c.time(),a.lines.length,panels,painted,spans);
        return field;
    }

    private static double height(Camera c,Rim rim,int y){
        var ray=c.ray(rim.edge.x(y-c.cy()),y);
        return c.centre().y()+rim.range*ray.y()/Math.hypot(ray.x(),ray.z());
    }

    private static double length(Camera c,double x,double y){
        var a=c.ray(x,y);
        return Math.hypot(a.x(),a.z());
    }
    // A window can have two reliable jambs. Require independent interior
    // support for their plane by comparing it to deeper alternatives.
    private boolean attached(View now,Rim a,Rim b,View other,int lo,int hi){
        var c=now.camera();var f=now.image();var g=other.image();
        var warp=new RayTransfer(c,other.camera());
        int count=0,win=0,lose=0,total=0;
        double near=0,far=0,deep=0;
        for(int y=lo+5;y<=hi-5;y+=5){
            double x0=a.edge.x(y-c.cy()),x1=b.edge.x(y-c.cy());
            int left=Math.max(5,(int)x0+7),right=Math.min(f.width()-6,(int)x1-6);
            double d0=length(c,x0,y)/a.range,d1=length(c,x1,y)/b.range;
            for(int x=left;x<=right;x+=4){
                int dx=f.at(x+4,y)-f.at(x-4,y),dy=f.at(x,y+4)-f.at(x,y-4);
                int contrast=Math.abs(dx)+Math.abs(dy);
                if(contrast<3||contrast>49)continue;
                double z=1/(d0+(d1-d0)*(x-x0)/(x1-x0));
                int p=error(g,warp,x,y,z,dx,dy);
                int q=error(g,warp,x,y,1.42*z,dx,dy);
                int r=error(g,warp,x,y,1.95*z,dx,dy);
                if(p<0||q<0||r<0)continue;
                near+=Math.min(p,24);
                far+=Math.min(q,24);
                deep+=Math.min(r,24);
                total++;
                if(p<=10)count++;
                int alt=Math.min(q,r);
                if(p<=9&&p+2<alt)win++;
                if(alt<=9&&alt+2<p)lose++;
            }
        }
        if(total<8||count<.48*total)return false;
        return near+total*.45<Math.min(far,deep)&&win>Math.max(3,lose);
    }

    private int error(GroundFlow.Frame g,RayTransfer map,int x,int y,double z,int dx,int dy){
        double range=map.depth(x,y,z);
        if(range<.2)return -1;
        int i=(int)Math.round(map.x(x,y,z,range)),j=(int)Math.round(map.y(x,y,z,range));
        if(i<4||j<4||i>=g.width()-4||j>=g.height()-4)return -1;
        return Math.abs(dx-g.at(i+4,j)+g.at(i-4,j))+Math.abs(dy-g.at(i,j+4)+g.at(i,j-4));
    }

    // Equally spaced slats or a repeating print can appear to follow
    // both contours at an unrelated distance. Compare one period and
    // half a period on several interior rows before spending more CPU.
    private boolean repeated(View now,Rim a,Rim b,int lo,int hi){
        var c=now.camera();var f=now.image();
        for(int shift=5;shift<=14;shift++){
            int whole=0,half=0,count=0;
            for(int y=lo+4;y<=hi-4;y+=13){
                int left=Math.max(0,(int)a.edge.x(y-c.cy())+6);
                int end=Math.min(f.width(),(int)b.edge.x(y-c.cy())-5)-shift;
                for(int x=left;x<end;x+=2){
                    int v=f.at(x,y);
                    whole+=Math.min(22,Math.abs(v-f.at(x+shift,y)));
                    half+=Math.min(22,Math.abs(v-f.at(x+shift/2,y)));
                    count++;
                }
            }
            if(count>=12&&half>count*5&&whole*2<half)return true;
        }
        return false;
    }

    private byte[] panel(View now,Rim a,Rim b,View key,View[] checks,int n,byte[] field){
        var c=now.camera();var f=now.image();int w=f.width();
        int lo=Math.max(a.edge.low,b.edge.low),hi=Math.min(a.edge.high,b.edge.high);
        if(hi-lo<32||repeated(now,a,b,lo,hi))return field;
        // Require the most recent independent view as well as a second
        // exposure. A pair of old frames can agree on a background repeat.
        if(n<1||!attached(now,a,b,checks[n-1],lo,hi))return field;
        int votes=attached(now,a,b,key,lo,hi)?2:1;
        for(int i=0;i<n-1&&votes<2;i++)if(attached(now,a,b,checks[i],lo,hi))votes++;
        if(votes<2)return field;
        // Each row needs both contrasting boundaries. This excludes
        // openings between shelves. Independently discard moving pixels.
        for(int y=lo;y<=hi;y++){
            double x0=a.edge.x(y-c.cy()),x1=b.edge.x(y-c.cy());
            int left=Math.max(0,(int)x0+4),right=Math.min(w-1,(int)x1-3);
            int xl=(int)Math.round(x0),xr=(int)Math.round(x1);
            if(xl<2||xr>=w-2||right-left<4)continue;
            int edgeL=f.at(xl+2,y)-f.at(xl-2,y),edgeR=f.at(xr+2,y)-f.at(xr-2,y);
            if(edgeL*a.edge.sign<12||edgeR*b.edge.sign<12)continue;
            int min=256,max=-1;
            for(int x=left;x<=right;x+=2){
                int l=f.at(x,y);if(l<min)min=l;if(l>max)max=l;
            }
            if(max-min>36)continue;
            double d0=length(c,x0,y)/a.range,d1=length(c,x1,y)/b.range;
            for(int x=left;x<=right;x++){
                int k=y*w+x;
                if(field!=null&&field[k]!=0||now.mask()!=null&&SceneObjects.moving(now.mask().label(x,y)))continue;
                double z=1/(d0+(d1-d0)*(x-x0)/(x1-x0));
                double far=z*1.14+.09;
                double slope=c.forward().y()+(x-c.cx())*c.right().y()/c.fx()+(y-c.cy())*c.up().y()/c.fy();
                if(far>3.25||c.centre().y()+far*slope<.10)continue;
                if(field==null)field=new byte[w*f.height()];
                field[k]=(byte)Math.ceil(far/DepthMatte.STEP);painted++;
            }
        }
        return field;
    }
}
