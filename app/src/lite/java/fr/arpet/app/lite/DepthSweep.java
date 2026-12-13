package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Sparse asynchronous stereo on consecutive positions of a single lens.
 * Plane sweep in inverse depth. Reject a rotation-only baseline, flat or
 * repetitive patches, and intersections below the assumed floor. */
final class DepthSweep {
    record View(GroundFlow.Frame image,Camera camera,SceneObjects.Mask mask){}
    record Point(int x,int y,V world,double depth,double score,int label,boolean checked){}
    record Result(List<Point> points,int tested,int checked,double baseline,long keyTime){}
    private final ArrayList<View> keys=new ArrayList<>(7);
    private static final double LOW=1/5.,HIGH=1/.32;
    private static final int R=2,WIDTH=R*2+1;
    private final double[] costs=new double[86];
    private final double[] patch=new double[WIDTH*WIDTH];
    private final double[] offX=new double[WIDTH*WIDTH],offY=new double[WIDTH*WIDTH];

    void clear(){keys.clear();}
    Result measure(View now){
        var f=now.image;
        var c=now.camera;
        if(f.blurred()||c==null)return new Result(Collections.emptyList(),0,0,0,-1);
        View key=null,check=null;
        double best=1e6,span=0;
        for(int i=keys.size()-1;i>=0;i--){
            View v=keys.get(i);
            long age=c.time()-v.camera.time();
            if(age>4_200_000_000L||age<=0||!f.crop().equals(v.image.crop())){
                keys.remove(i);continue;
            }
            double distance=c.centre().minus(v.camera.centre()).norm();
            double cos=c.forward().dot(v.camera.forward());
            if(distance<.075||distance>.68||cos<.824)continue;
            double cost=Math.abs(distance-.225)+.83*(1-cos)+age*2.7e-11;
            if(cost<best){key=v;span=distance;best=cost;}
        }
        if(key!=null){
            double separation=.062;
            for(var k:keys)if(k!=key&&c.forward().dot(k.camera.forward())>.86){
                double d=c.centre().minus(k.camera.centre()).norm();
                if(d>.54)continue;
                double gap=Math.min(d,k.camera.centre().minus(key.camera.centre()).norm());
                if(gap>separation){check=k;separation=gap;}
            }
        }
        if(keys.isEmpty()||different(keys.get(keys.size()-1).camera,c)){
            if(keys.size()>=7)keys.remove(0);
            keys.add(now);
        }
        if(key==null)return new Result(Collections.emptyList(),0,0,0,-1);
        ArrayList<Point> cloud=new ArrayList<>();
        int count=0,checked=0;
        var other=key.camera;
        var d=c.centre().minus(other.centre());
        double dx=d.dot(other.right()),dy=d.dot(other.up()),dz=d.dot(other.forward());
        // Rotate the sampling grid. The patch fit can tolerate some shear,
        // but never move a sample away from its epipolar ray to force a hit.
        offsets(c,other);
        for(int y=4;y<f.height()-4;y+=6){
            if(Thread.currentThread().isInterrupted())break;
            for(int x=4;x<f.width()-4;x+=6){
                int type=now.mask==null?0:now.mask.label(x,y);
                if(SceneObjects.moving(type))continue;
                double power=prepare(f,x,y);
                if(power<25*25)continue;
                V ray=c.ray(x,y);
                double a=ray.dot(other.right()),b=ray.dot(other.up()),z=ray.dot(other.forward());
                if(z<=.45)continue;
                double shift=Math.hypot((dx*z-dz*a)*other.fx(),(dy*z-dz*b)*other.fy())/(z*z);
                if(shift<4)continue;
                double start=Math.max(LOW,-ray.y()/(c.centre().y()+.36));
                double end=HIGH;
                if(end-start<.16)continue;
                int n=Math.min(costs.length-1,Math.max(8,(int)Math.ceil((end-start)*shift/1.05)));
                double step=(end-start)/n;
                int winner=-1;
                double match=.79;
                count++;
                for(int i=0;i<=n;i++){
                    double inv=start+step*i;
                    double denom=z+dz*inv;
                    if(denom<=.48||denom>1.8){costs[i]=-1;continue;}
                    double u=other.cx()+other.fx()*(a+dx*inv)/denom;
                    double v=other.cy()+other.fy()*(b+dy*inv)/denom;
                    double value=correlate(key,u,v,1/denom,power,type);
                    costs[i]=value;
                    if(value>match){winner=i;match=value;}
                }
                if(winner<=0||winner>=n)continue;
                double rival=-1;
                for(int i=0;i<=n;i++)if(Math.abs(i-winner)>2)rival=Math.max(rival,costs[i]);
                if(match-rival<.105)continue;
                double prev=costs[winner-1],next=costs[winner+1];
                double curvature=2*match-prev-next;
                if(curvature<.04||prev==-1||next==-1)continue;
                double inv=start+step*(winner+.5*(next-prev)/curvature);
                double depth=1/inv;
                if(inv*shift<4.2||depth>5||!Double.isFinite(depth))continue;
                V p=c.centre().plus(ray.times(depth));
                if(p.y()<-.115||p.y()>3.)continue;
                boolean verified=false;
                if(check!=null){
                    V delta=p.minus(check.camera.centre());
                    double zz=delta.dot(check.camera.forward());
                    if(zz>.30){
                        double u=check.camera.cx()+check.camera.fx()*delta.dot(check.camera.right())/zz;
                        double v=check.camera.cy()+check.camera.fy()*delta.dot(check.camera.up())/zz;
                        if(u>6&&v>6&&u<f.width()-7&&v<f.height()-7){
                            offsets(c,check.camera);
                            double confidence=correlate(check,u,v,depth/zz,power,type);
                            offsets(c,other);
                            if(confidence<.63)continue;
                            checked++;verified=true;
                        }
                    }
                }
                if(!verified&&match<.9)continue;
                cloud.add(new Point(x,y,p,depth,match,type,verified));
            }
        }
        return new Result(Collections.unmodifiableList(cloud),count,checked,span,key.camera.time());
    }

    private boolean different(Camera a,Camera b){
        return a.centre().minus(b.centre()).norm()>.067||a.forward().dot(b.forward())<.963||
            b.time()-a.time()>1_000_000_000L;
    }
    private void offsets(Camera a,Camera b){
        double xx=a.right().dot(b.right())*b.fx()/a.fx(),xy=a.up().dot(b.right())*b.fx()/a.fy();
        double yx=a.right().dot(b.up())*b.fy()/a.fx(),yy=a.up().dot(b.up())*b.fy()/a.fy();
        int i=0;
        for(int j=-R;j<=R;j++)for(int k=-R;k<=R;k++){
            offX[i]=k*xx+j*xy;offY[i++]=k*yx+j*yy;
        }
    }
    private double prepare(GroundFlow.Frame f,int x,int y){
        int n=0;double sum=0,power=0;
        for(int j=y-R;j<=y+R;j++)for(int i=x-R;i<=x+R;i++){
            int v=f.at(i,j);sum+=v;patch[n++]=v;power+=v*v;
        }
        for(int i=0;i<n;i++)patch[i]-=sum/n;
        return power-sum*sum/n;
    }
    private double correlate(View other,double x,double y,double scale,double power,int type){
        var f=other.image;
        if(!(x>=4&&y>=4&&x<f.width()-5&&y<f.height()-5))return -1;
        if(other.mask!=null){
            int label=other.mask.label((int)(x+.5),(int)(y+.5));
            if(SceneObjects.moving(label)||label!=0&&type!=0&&label!=type)return -1;
        }
        double sum=0,square=0,ab=0;
        for(int i=0;i<patch.length;i++){
            double u=x+offX[i]*scale,v=y+offY[i]*scale;
            if(!(u>=0&&u<f.width()-1&&v>=0&&v<f.height()-1))return -1;
            int a=(int)u,b=(int)v;
            double fx=u-a,fy=v-b;
            double top=f.at(a,b)*(1-fx)+f.at(a+1,b)*fx;
            double bottom=f.at(a,b+1)*(1-fx)+f.at(a+1,b+1)*fx;
            double value=top*(1-fy)+bottom*fy;
            sum+=value;square+=value*value;ab+=patch[i]*value;
        }
        double q=square-sum*sum/patch.length;
        return q<Math.max(12*patch.length,power*.15)||q>power*5?-1:ab/Math.sqrt(power*q);
    }
}
