package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.ArrayList;

/** Perspective range on the measured part of an instance. A visible
 * table foot can be much farther than its rim. Require a supported plane
 * and keep holes in the silhouette, including the space between legs. */
final class PlaneMatte {
    private record Pin(V p,int x,int y,int tone,boolean current){}
    static int add(DepthSweep.View view,DepthSweep.Result stereo,SurfaceAtlas.Model model,byte[] field){
        var m=view.mask();var c=view.camera();
        if(m==null||stereo.checked()==0||c.time()!=view.image().time()||model==null||model.time()!=c.time())return 0;
        int cost=m.w()*m.h()*6,changed=0;
        for(var s:m.objects()){
            if(s.label()!=SceneObjects.TABLE||s.confidence()<.74||s.pixels()<145)continue;
            var anchors=new ArrayList<Pin>();
            for(var p:stereo.points())if(p.checked()&&p.score()>=.86&&p.world().y()>=.23&&p.world().y()<1.3
                    &&ObjectRanges.inside(m,s,p.x(),p.y()))
                anchors.add(new Pin(p.world(),p.x(),p.y(),view.image().at(p.x(),p.y()),true));
            if(anchors.isEmpty())continue;
            int current=anchors.size();
            for(var q:model.cloud()){
                if(q.tone()<0||q.sampled()>=c.time()||c.time()-q.sampled()>1_100_000_000L||q.hits()<2||
                    q.point().y()<.23||q.point().y()>1.3||q.label()!=0&&q.label()!=s.label())continue;
                V d=q.point().minus(c.centre());
                double z=d.dot(c.forward());if(z<.3||z>4.5)continue;
                int x=(int)Math.round(c.cx()+c.fx()*d.dot(c.right())/z);
                int y=(int)Math.round(c.cy()+c.fy()*d.dot(c.up())/z);
                if(!ObjectRanges.inside(m,s,x,y)||Math.abs(q.tone()-view.image().at(x,y))>20)continue;
                anchors.add(new Pin(q.point(),x,y,q.tone(),false));
            }
            if(anchors.size()<5)continue;
            double best=0,height=0;
            for(int i=0;i<current;i++){
                double level=anchors.get(i).p.y(),sum=0;int n=0,fresh=0;
                for(var pin:anchors)if(Math.abs(pin.p.y()-level)<.04){
                    sum+=pin.p.y();n++;if(pin.current)fresh++;
                }
                if(n>=5&&fresh>=2&&n+fresh*.6>best){height=sum/n;best=n+fresh*.6;}
            }
            if(height==0||height>c.centre().y()-.21)continue;
            double plane=height;
            anchors.removeIf(q->Math.abs(q.p.y()-plane)>.05);
            if(anchors.size()<5)continue;
            // Each candidate pixel needs two close samples on different
            // sides. Do not extend an inferred plane through the whole box.
            int w=m.w();
            for(int y=s.bottom();y<=s.top();y++)for(int x=s.left();x<=s.right();x++){
                int k=y*w+x;
                if((m.groups()[k]&255)!=s.id()||(m.weights()[k]&255)<186)continue;
                V ray=c.ray(x,y);
                if(ray.y()>-.19)continue;
                double z=(plane-c.centre().y())/ray.y();
                if(z<.29||z>4.4)continue;
                double bound=z+.061+.033*z+.035/-ray.y();
                if(field[k]!=0&&(field[k]&255)*DepthMatte.STEP<bound+.04)continue;
                double px=c.centre().x()+ray.x()*z,pz=c.centre().z()+ray.z()*z;
                int light=view.image().at(x,y);
                int n=0;boolean fresh=false;double dx=0,dz=0;
                boolean spans=false;
                for(var pin:anchors){
                    if(--cost<0)return changed;
                    double a=pin.p.x()-px,b=pin.p.z()-pz;
                    if(a*a+b*b>.053||Math.abs(pin.tone-light)>54)continue;
                    if(n==0){dx=a;dz=b;}
                    else if(a*dx+b*dz<=.0001)spans=true;
                    n++;fresh|=pin.current;
                    if(n>=3&&spans&&fresh)break;
                }
                if(n>=3&&spans&&fresh){field[k]=(byte)Math.ceil(bound/DepthMatte.STEP);changed++;}
            }
        }
        return changed;
    }
}
