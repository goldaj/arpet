package fr.arpet.app.lite;

import fr.arpet.app.lite.DepthSweep.Point;
import fr.arpet.app.lite.DepthSweep.View;
import fr.arpet.app.lite.SceneTriangulation.Camera;
import java.util.Arrays;
import java.util.List;

/** Expand an elevated triple match only where both original images still
 * support the predicted colour. An ephemeral screen mask, never an obstacle
 * observation or a camera measurement. Work in two-pixel tiles. */
final class ReliefFill {
    private static final int LIMIT=4600,RADIUS=18;
    // A matched corner can lie precisely on the foreground side of a
    // two-tone edge. Do not copy its depth over the other material.
    private static int edgeTone(GroundFlow.Frame f,int x,int y){
        int lo=255,hi=0;
        for(int j=y-1;j<=y+1;j++)for(int i=x-1;i<=x+1;i++){
            int grey=f.at(i,j);lo=Math.min(lo,grey);hi=Math.max(hi,grey);
        }
        if(hi-lo<61)return -1;
        int spread=0;
        for(int j=y-1;j<=y+1;j++)for(int i=x-1;i<=x+1;i++){
            int grey=f.at(i,j);
            spread+=Math.min(grey-lo,hi-grey);
        }
        return spread<=64?f.at(x,y):-1;
    }

    private int[] queue=new int[0],source=new int[0],tones=new int[0];
    private byte[] visits=new byte[0];

    private static final class Eye {
        final View view;
        final RayTransfer map;
        Eye(Camera a,View v){view=v;map=new RayTransfer(a,v.camera());}
        boolean fits(int x,int y,double d,int mean,int gx,int gy,int label){
            double px=x+.5,py=y+.5;
            double z=map.depth(px,py,d);
            if(z<.23)return false;
            double a=map.x(px,py,d,z),b=map.y(px,py,d,z);
            var f=view.image();
            if(!(a>=1&&b>=1&&a<f.width()-2&&b<f.height()-2))return false;
            int u=(int)a,v=(int)b;
            if(view.mask()!=null){
                int type=view.mask().label(u,v);
                if(SceneObjects.moving(type)||label!=0&&type!=0&&type!=label)return false;
            }
            int l=f.at(u,v),r=f.at(u+1,v),m=f.at(u,v+1),n=f.at(u+1,v+1);
            double sum=(l+(r-l)*(a-u))*(1-b+v)+(m+(n-m)*(a-u))*(b-v);
            if(Math.abs(sum-mean)>15+.105*(Math.abs(gx)+Math.abs(gy)))return false;
            return Math.abs(r+n-l-m-gx)+Math.abs(m+n-l-r-gy)<74+.65*(Math.abs(gx)+Math.abs(gy));
        }
    }

    // Require a small cluster. Depth error grows with distance.
    private static boolean supported(List<Point> points,Point p){
        // A low leg may have only one neighbour within the footprint.
        // Give that pair a small core but challenge its extension below.
        int required=p.depth()>1.38?3:p.world().y()<.34?1:2;
        for(Point q:points){
            if(q==p||!q.checked()||q.world().y()<.11)continue;
            int x=q.x()-p.x(),y=q.y()-p.y();
            if(x*x+y*y>32*32)continue;
            if(Math.abs(p.depth()-q.depth())>=.05+p.depth()*.082)continue;
            if(--required==0)return true;
        }
        return false;
    }

    byte[] build(View now,View pair,View[] checks,int available,List<Point> points,int[] witness){
        var f=now.image();var c=now.camera();
        int w=f.width(),h=f.height(),stride=w/2,size=stride*(h/2);
        if(available==0||points.isEmpty()||w%2!=0||h%2!=0)return null;
        if(queue.length<size){queue=new int[size];source=new int[size];visits=new byte[size];}
        Arrays.fill(visits,(byte)0);
        int tail=0;
        if(tones.length<points.size())tones=new int[points.size()];
        for(int i=0;i<points.size();i++){
            var p=points.get(i);
            if(!p.checked()||p.world().y()<.135||p.score()<.86||p.depth()>4.6)continue;
            if(!supported(points,p))continue;
            int k=p.y()/2*stride+p.x()/2;
            queue[tail++]=k;source[k]=i;visits[k]=1;
            tones[i]=edgeTone(f,p.x(),p.y());
        }
        if(tail==0)return null;
        Eye left=new Eye(c,pair);
        Eye[] others=new Eye[available];
        for(int i=0;i<available;i++)others[i]=new Eye(c,checks[i]);
        byte[] depth=new byte[w*h];
        int budget=LIMIT;
        for(int head=0;head<tail;head++){
            if((head&127)==0&&Thread.currentThread().isInterrupted())return null;
            int k=queue[head],index=source[k],x=(k%stride)*2,y=(k/stride)*2;
            var p=points.get(index);
            var right=others[witness[index]];
            int distance=(x-p.x())*(x-p.x())+(y-p.y())*(y-p.y());
            if(distance>RADIUS*RADIUS||x<2||y<2||x>=w-2||y>=h-2)continue;
            int label=now.mask()==null?0:now.mask().label(x,y);
            if(SceneObjects.moving(label)||now.mask()!=null&&(SceneObjects.moving(now.mask().label(x+1,y))||
                    SceneObjects.moving(now.mask().label(x,y+1))||SceneObjects.moving(now.mask().label(x+1,y+1)))||
                    label!=0&&p.label()!=0&&label!=p.label())continue;
            double sy=c.forward().y()+(x+.5-c.cx())*c.right().y()/c.fx()+(y+.5-c.cy())*c.up().y()/c.fy();
            double d=p.depth();
            int l=f.at(x,y),r=f.at(x+1,y),m=f.at(x,y+1),n=f.at(x+1,y+1);
            int mean=(l+r+m+n+2)/4,gx=r+n-l-m,gy=m+n-l-r;
            int anchor=tones[index];
            boolean edge=anchor>=0;
            if(edge&&distance>0&&Math.abs(anchor-mean)>32)continue;
            if(distance>64){
                int root=(f.at(p.x(),p.y())+f.at(p.x()+1,p.y())+f.at(p.x(),p.y()+1)+f.at(p.x()+1,p.y()+1))/4;
                if(Math.abs(root-mean)>37)continue;
                if(f.chroma()!=null&&w%4==0&&h%4==0&&f.chroma().length==w*h/8){
                    int a=2*((y/4)*(w/4)+x/4),b=2*((p.y()/4)*(w/4)+p.x()/4);
                    var uv=f.chroma();
                    if(Math.abs((uv[a]&255)-(uv[b]&255))+Math.abs((uv[a+1]&255)-(uv[b+1]&255))>34)continue;
                }
            }
            // Use the verified depth first. A tilted view over a tabletop
            // also permits the horizontal plane through the seed.
            if(!left.fits(x,y,d,mean,gx,gy,label)||!right.fits(x,y,d,mean,gx,gy,label)){
                if(distance==0){
                    if(p.score()<.91)continue;
                }else{
                    double flat=(p.world().y()-c.centre().y())/sy;
                    if(!(Math.abs(flat-d)<d*.13&&Math.abs(flat-d)>.015))continue;
                    if(!left.fits(x,y,flat,mean,gx,gy,label)||!right.fits(x,y,flat,mean,gx,gy,label))continue;
                    d=flat;
                }
            }
            double far=d+.10*d*Math.max(0,d-1)+(p.world().y()<.26?.13:.075)+.039*d+.003*Math.sqrt(distance);
            if(c.centre().y()+far*sy<.094)continue;
            // Near the floor, beyond the four-pixel core, even one
            // competing ground match can stop an uncertain lower edge.
            if(sy<-.18&&distance>4){
                double floor=-c.centre().y()/sy;
                if(floor<4.2){
                    boolean a=left.fits(x,y,floor,mean,gx,gy,label);
                    boolean b=right.fits(x,y,floor,mean,gx,gy,label);
                    if(p.world().y()<.34?distance>16&&(a||b):a&&b)continue;
                }
            }
            int start=y*w+x;
            byte q=(byte)Math.ceil(far/DepthMatte.STEP);
            if(!edge||Math.abs(l-anchor)<=40)depth[start]=q;
            if(!edge||Math.abs(r-anchor)<=40)depth[start+1]=q;
            if(!edge||Math.abs(m-anchor)<=40)depth[start+w]=q;
            if(!edge||Math.abs(n-anchor)<=40)depth[start+w+1]=q;
            if(distance>=RADIUS*RADIUS||budget<=0)continue;
            for(int j=0;j<4&&budget>0;j++){
                int cell=k+(j==0?-1:j==1?1:j==2?-stride:stride);
                if(visits[cell]!=0)continue;
                queue[tail++]=cell;source[cell]=index;visits[cell]=1;budget--;
            }
        }
        return depth;
    }
}
