package fr.arpet.app.lite;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.ArrayList;

/** Fit the top independently of the visible base. Range is optical and
 * varies over the plane. Never turn its bounding rectangle into a mask. */
final class PlaneMatte {
    private record Pin(V p,boolean current){}
    record Top(double height,double near,double far,int votes,double minX,double minZ,double maxX,double maxZ,
               boolean photometric){
        double depth(V origin,V ray){
            if(ray.y()>-.19)return 0;
            double pad=votes>=5?.28:.16;
            double z=(height-origin.y())/ray.y();
            if(z<near-pad||z>far+pad||z<.29||z>4.4)return 0;
            double dx=distance(origin.x()+ray.x()*z,minX,maxX);
            double dz=distance(origin.z()+ray.z()*z,minZ,maxZ);
            return dx*dx+dz*dz>pad*pad?0:z;
        }
    }
    private static double distance(double x,double a,double b){return Math.max(0,Math.max(a-x,x-b));}
    static Top top(DepthSweep.View view,DepthSweep.Result stereo,SurfaceAtlas.Model model,SceneObjects.Shape s){
        var m=view.mask();var c=view.camera();
        if(s.label()!=SceneObjects.TABLE||s.confidence()<.74||s.pixels()<145||stereo.checked()==0||
            c.time()!=view.image().time()||model==null||model.time()!=c.time())return null;
        var pins=new ArrayList<Pin>();
        for(var p:stereo.points())if(p.checked()&&p.score()>=.79&&p.world().y()>=.21&&p.world().y()<1.38
                &&ObjectRanges.inside(m,s,p.x(),p.y()))
            pins.add(new Pin(p.world(),true));
        if(pins.isEmpty())return null;
        int fresh=pins.size();
        for(var q:model.cloud()){
            if(q.floor()||q.tone()<0||q.sampled()<0||q.sampled()>=c.time()||c.time()-q.sampled()>2_200_000_000L||q.hits()<2||
                q.point().y()<.21||q.point().y()>1.38||q.label()!=0&&q.label()!=s.label())continue;
            V d=q.point().minus(c.centre());
            double z=d.dot(c.forward());if(z<.3||z>4.5)continue;
            int x=(int)Math.round(c.cx()+c.fx()*d.dot(c.right())/z);
            int y=(int)Math.round(c.cy()+c.fy()*d.dot(c.up())/z);
            if(!ObjectRanges.inside(m,s,x,y))continue;
            if(q.label()==0&&Math.abs(q.tone()-view.image().at(x,y))>42)continue;
            pins.add(new Pin(q.point(),false));
        }
        if(pins.size()<3)return null;
        int best=0;
        Top result=null;
        for(int i=0;i<fresh;i++){
            double level=pins.get(i).p.y(),sum=0;int n=0,live=0;
            double near=10,far=0,left=1e6,right=-1e6,back=1e6,front=-1e6;
            for(var pin:pins){
                V p=pin.p;
                if(Math.abs(p.y()-level)>.046)continue;
                double z=p.minus(c.centre()).dot(c.forward());
                near=Math.min(near,z);far=Math.max(far,z);left=Math.min(left,p.x());
                right=Math.max(right,p.x());back=Math.min(back,p.z());front=Math.max(front,p.z());
                sum+=p.y();n++;if(pin.current)live++;
            }
            if(n<3||live==0||n+live<5||n+live<=best||live<.53*fresh||Math.hypot(right-left,front-back)<.16||
                    far-near<.065||sum/n>c.centre().y()-.19)continue;
            best=n+live;result=new Top(sum/n,near,far,n,left,back,right,front,false);
        }
        return result;
    }
    static int add(DepthSweep.View view,DepthSweep.Result stereo,SurfaceAtlas.Model model,byte[] field){
        return add(view,stereo,model,field,null);
    }
    static int add(DepthSweep.View view,DepthSweep.Result stereo,SurfaceAtlas.Model model,byte[] field,
                   java.util.List<ObjectRanges.Range> ranges){
        var m=view.mask();var c=view.camera();int changed=0;
        if(m==null)return 0;
        for(var s:m.objects()){
            Top top=ranges!=null&&ranges.size()==m.objects().size()?ranges.get(s.id()-1).top():top(view,stereo,model,s);
            if(top==null)continue;
            for(int y=s.bottom();y<=s.top();y++)for(int x=s.left();x<=s.right();x++){
                int k=y*m.w()+x;
                if((m.groups()[k]&255)!=s.id()||(m.weights()[k]&255)<186)continue;
                V ray=c.ray(x,y);
                double z=top.depth(c.centre(),ray);
                if(z<=0)continue;
                double bound=z+.061+.033*z+.035/-ray.y();
                if(field[k]!=0&&(field[k]&255)*DepthMatte.STEP<bound+.04)continue;
                field[k]=(byte)Math.ceil(bound/DepthMatte.STEP);changed++;
            }
        }
        return changed;
    }
}
