package fr.arpet.app.lite;

import fr.arpet.app.lite.DepthSweep.View;
import fr.arpet.app.lite.SceneTriangulation.Camera;
import java.util.Arrays;

/** Test a low, mostly plain vertical surface against the alternative of a
 * flat patch on the ground. Only add conservative far bounds to empty pixels.
 * A contact is a hypothesis, never an obstacle, camera constraint or anchor. */
final class BaseContour {
    private static final int CANDIDATES=168, RECHECKS=4800, MAX_SPANS=64;
    private static final float[] NONE=new float[0];
    record Review(long time,long elapsed,int tried,int columns,int pixels,int rechecks,boolean limited,float[] spans){
        static final Review EMPTY=new Review(0,0,0,0,0,0,false,NONE);
    }
    private final int[] rows=new int[96],tones=new int[96];
    private final double[] planes=new double[96];
    private final float[] spans=new float[6*MAX_SPANS];
    private final Eye[] eyes=new Eye[5];
    private int count,length,columns,painted,rechecks,tried;
    private boolean limited;
    private Review latest=Review.EMPTY;
    Review latest(){return latest;}
    void begin(){
        latest=Review.EMPTY;
        count=length=columns=painted=rechecks=tried=0;
        limited=false;
    }

    private static final class Eye {
        final RayTransfer map;
        final View other;
        Eye(View a,View b){map=new RayTransfer(a.camera(),b.camera());other=b;}

        int sample(int x,int y,double d){
            double z=map.depth(x,y,d);
            if(!(z>=.22))return -1;
            var f=other.image();
            int u=(int)Math.round(map.x(x,y,d,z)),v=(int)Math.round(map.y(x,y,d,z));
            if(u<1||v<1||u>=f.width()-1||v>=f.height()-1||!stable(other,u,v))return -1;
            return (f.at(u,v)*4+f.at(u-1,v)+f.at(u+1,v)+f.at(u,v-1)+f.at(u,v+1))>>3;
        }

        // If a small error in the pose can restore the floor match, abstain.
        boolean rejectsFloor(int x,int y,double d,int tone,int margin){
            double z=map.depth(x,y,d);
            if(!(z>=.22))return false;
            var f=other.image();
            int u=(int)Math.round(map.x(x,y,d,z)),v=(int)Math.round(map.y(x,y,d,z));
            if(u<margin||v<margin||u>=f.width()-margin||v>=f.height()-margin)return false;
            for(int j=-margin;j<=margin;j+=2)for(int i=-margin;i<=margin;i+=2)
                if(Math.abs(f.at(u+i,v+j)-tone)<28||!stable(other,u+i,v+j))return false;
            return true;
        }
    }

    private static double slope(Camera c,int x,int y){
        return c.forward().y()+c.right().y()*(x-c.cx())/c.fx()+c.up().y()*(y-c.cy())/c.fy();
    }
    private static double horizontal(Camera c,int x,int y,double vertical){
        double tx=(x-c.cx())/c.fx(),ty=(y-c.cy())/c.fy();
        return Math.sqrt(Math.max(.02,1+tx*tx+ty*ty-vertical*vertical));
    }
    private static int smoothed(GroundFlow.Frame f,int x,int y){
        return (f.at(x,y)*2+f.at(x-1,y)+f.at(x+1,y))>>2;
    }
    private static boolean stable(View now,int x,int y){
        return now.mask()==null||!SceneObjects.moving(now.mask().label(x,y));
    }

    /** DepthSweep has already excluded pure rotation and very short baselines.
     * Keep distinct witness centres even when the path returns to itself. */
    private void consider(View now,View other){
        var p=other.camera().centre();
        if(p.minus(now.camera().centre()).norm()<.06)return;
        for(int i=0;i<count;i++)if(p.minus(eyes[i].other.camera().centre()).norm()<.06)return;
        eyes[count++]=new Eye(now,other);
    }
    private int aligned(Camera c,int x,int edge,double range,int lo,int hi){
        double h=c.centre().y(),v=slope(c,x,edge+3);
        double upper=range/horizontal(c,x,edge+3,v),lower=-h/slope(c,x,edge-3);
        int keep=0;
        for(int i=0;i<count;i++){
            int b=eyes[i].sample(x,edge+3,upper),a=eyes[i].sample(x,edge-3,lower);
            if(a>=0&&b>=0&&Math.abs(a-lo)<35&&Math.abs(b-hi)<25)keep|=1<<i;
        }
        return keep;
    }

    // A broad untextured side can make every interior pixel ambiguous.
    // Test the *two* transitions together, using the bottom to predict
    // the height of the rim. A floor stripe projects differently. Both
    // other views must see the edge on the correct side at that depth.
    private boolean rim(View now,int x,int edge,int tone,double range,int aligned){
        var c=now.camera();var f=now.image();double height=c.centre().y();
        int top=edge+5;
        int direction=0;
        for(;top<f.height()-5;top++){
            if(!stable(now,x,top))return false;
            int delta=smoothed(f,x,top)-tone;
            if(Math.abs(delta)>28&&Math.abs(smoothed(f,x,top+2)-tone)>33){
                direction=Integer.signum(delta);break;
            }
        }
        if(direction==0||top-edge<14||x<6||x>=f.width()-6)return false;
        // A tile or a stripe can reproduce a contrast pair along one
        // narrow column. Require an uninterrupted interior across it.
        for(int y=edge+5;y<=top-5;y+=3)for(int u=x-5;u<=x+5;u+=2)
            if(!stable(now,u,y)||Math.abs(f.at(u,y)-tone)>24)return false;
        int a=top-3,b=top+3;
        int inside=smoothed(f,x,a),outside=smoothed(f,x,b);
        if(Math.abs(inside-tone)>16||(outside-inside)*direction<37)return false;
        double dy=slope(c,x,top),d=range/horizontal(c,x,top,dy);
        double h=height+dy*d;
        if(h<.19||h>1.18||dy>-.12||d<.35||d>3.1)return false;
        double pa=range/horizontal(c,x,a,slope(c,x,a)),pb=range/horizontal(c,x,b,slope(c,x,b));
        double flatA=-height/slope(c,x,a),flatB=-height/slope(c,x,b);
        int agree=0,different=0,against=0;
        for(int i=0;i<count;i++){
            if((aligned&(1<<i))==0)continue;
            int u=eyes[i].sample(x,a,pa),v=eyes[i].sample(x,b,pb);
            int l=eyes[i].sample(x,a,flatA),r=eyes[i].sample(x,b,flatB);
            if(Math.min(Math.min(u,v),Math.min(l,r))<0)continue;
            int e=Math.abs(u-inside)+Math.abs(v-outside);
            int floor=Math.abs(l-inside)+Math.abs(r-outside);
            if(floor<24&&floor+24<e){against++;continue;}
            if(e>39||(v-u)*direction<26)continue;
            agree++;
            if(floor>e+28&&floor>40&&(r-l)*direction<18&&
                (eyes[i].rejectsFloor(x,a,flatA,inside,4)||eyes[i].rejectsFloor(x,b,flatB,outside,4)))different++;
        }
        return agree>=2&&different>=2&&against==0;
    }

    /** Bottom-up pixel coordinates. Compare the projected range of the
     * vertical strip with the floor at each pixel. Out-of-view votes do
     * not count towards either hypothesis. */
    private int rows(View now,int x,int edge,int tone,double range,int aligned){
        var c=now.camera();
        double h=c.centre().y();
        var f=now.image();
        int margin=Math.abs(smoothed(f,x,edge-3)-tone)<91?4:2;
        int witnessed=0,oppose=0,like=0,tests=0,points=0,available=0;
        for(int v=edge+3;v<f.height()-1;v+=3){
            int light=smoothed(f,x,v);
            if(Math.abs(light-tone)>32||!stable(now,x,v))break;
            double ry=slope(c,x,v),d=range/horizontal(c,x,v,ry);
            if(ry*d+h<.085)continue;
            if(ry*d+h>1.3)break;
            int near=0,wrong=0;
            double far=ry>-.10?4.8:Math.min(4.8,-h/ry);
            for(int i=0;i<count;i++){
                if((aligned&(1<<i))==0)continue;
                int a=eyes[i].sample(x,v,d);
                if(a<0)continue;
                tests++;
                int da=Math.abs(a-light);
                if(da<23){like++;near++;}
                if(da>33)wrong++;
                int b=eyes[i].sample(x,v,far);
                if(b<0)continue;
                int db=Math.abs(b-light);
                if(da<17&&db>38&&db-da>25&&eyes[i].rejectsFloor(x,v,far,light,margin)){
                    witnessed|=1<<i;
                    points++;
                }
                if(db<19&&da>34&&da-db>25)oppose++;
            }
            if(near>=2&&wrong==0&&available<rows.length){
                rows[available]=v;
                tones[available]=light;
                planes[available++]=d;
            }
        }
        if(Integer.bitCount(witnessed)<2||points<3||points<=oppose*2||like<.84*tests){
            if(available<3||like<.75*tests||oppose>1||!rim(now,x,edge,tone,range,aligned))return 0;
        }
        return available;
    }

    private boolean agrees(int u,int v,int j,int aligned){
        int agree=0;
        for(int i=0;i<count;i++){
            if((aligned&(1<<i))==0)continue;
            int a=eyes[i].sample(u,v,planes[j]);
            if(a<0)continue;
            int diff=Math.abs(a-tones[j]);
            if(diff>25)return false;
            if(diff<19)agree++;
        }
        return agree>=2;
    }

    private void paint(View now,int x,int n,int aligned,byte[] field){
        var f=now.image();
        int w=f.width();
        for(int j=0;j<n;j++){
            // Bias to the far side. A fragment within the uncertainty band
            // should remain visible. Never overwrite another measurement.
            int far=(int)Math.ceil((planes[j]*1.12+.085)/DepthMatte.STEP);
            if(far<=0||far>255)continue;
            for(int v=rows[j]-1;v<=rows[j]+1;v++)for(int dir=-1;dir<=1;dir+=2){
                for(int dx=dir<0?0:1;dx<=9;dx++){
                    int u=x+dir*dx;
                    if(u<1||u>=w-1||Math.abs(f.at(u,v)-tones[j])>=16||!stable(now,u,v))break;
                    int k=v*w+u;
                    if(field[k]!=0)continue;
                    if(rechecks>=RECHECKS){limited=true;return;}
                    rechecks++;
                    if(agrees(u,v,j,aligned)){
                        field[k]=(byte)far;
                        painted++;
                    }
                }
            }
        }
    }

    private void mark(Camera c,int x,int y,double depth){
        var p=c.centre().plus(c.ray(x,y).times(depth));
        spans[length++]=(float)p.x();
        spans[length++]=(float)p.y();
        spans[length++]=(float)p.z();
    }

    byte[] extend(View now,View key,View[] checks,int n,byte[] field){
        begin();
        var c=now.camera();
        double h=c.centre().y();
        var f=now.image();
        int height=f.height();
        if(n<1||h<.28||h>2.25||c.up().y()<.35||Math.abs(c.right().y())>.31||height>320)return field;
        long start=System.nanoTime();
        consider(now,key);
        for(int i=n-1;i>=0&&count<eyes.length;i--)consider(now,checks[i]);
        if(count>=2)field=scan(now,field);
        Arrays.fill(eyes,null);
        latest=new Review(c.time(),System.nanoTime()-start,tried,columns,painted,rechecks,limited,
            length==0?NONE:Arrays.copyOf(spans,length));
        return field;
    }

    private byte[] scan(View now,byte[] field){
        var c=now.camera();
        var f=now.image();
        int w=f.width(),height=f.height();
        for(int x=3;x<w-3;x+=3)for(int y=4;y<height-9;y+=2){
            int lo=smoothed(f,x,y-3),hi=smoothed(f,x,y+3);
            int delta=hi-lo;
            if(Math.abs(delta)<39||!stable(now,x,y+2)||Math.abs(hi-smoothed(f,x,y+6))>17)continue;
            int edge=y,g=0;
            for(int j=y-2;j<=y+2;j++){
                int a=(smoothed(f,x,j+1)-smoothed(f,x,j-1))*Integer.signum(delta);
                if(a>g){g=a;edge=j;}
            }
            // In a dark band below a dim second tone, the upper boundary
            // is frequently the end of a shadow on the same flat floor.
            if(g<32||(delta>0&&lo<36&&hi<110))continue;
            y+=2;
            // Near the bottom there is little visible floor to check.
            // Require a more distinct transition in that part of the frame.
            if(edge<3||(edge<height/10&&Math.abs(delta)<72))continue;
            double sy=slope(c,x,edge);
            if(sy>=-.07)continue;
            double floor=-c.centre().y()/sy,range=floor*horizontal(c,x,edge,sy);
            if(floor>3.46||range<.30||range>3.1)continue;
            if(tried>=CANDIDATES||Thread.currentThread().isInterrupted()){limited=true;return field;}
            tried++;
            int aligned=aligned(c,x,edge,range,lo,hi);
            if(Integer.bitCount(aligned)<2)continue;
            if((g<37||Math.abs(delta)<53)&&!rim(now,x,edge,hi,range,aligned))continue;
            int n=rows(now,x,edge,hi,range,aligned);
            if(n<3)continue;
            if(field==null)field=new byte[w*height];
            int before=painted;
            paint(now,x,n,aligned,field);
            if(painted>before){
                columns++;
                if(length<spans.length){
                    mark(c,x,edge,floor);
                    mark(c,x,rows[n-1],planes[n-1]);
                }
            }
            if(limited)return field;
        }
        return field;
    }
}
