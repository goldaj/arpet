package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.V;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** A class contour is not a depth sensor. Compare independent stereo and
 * the visible floor contact, and carry the uncertainty to the depth test.
 * A person is dynamic and never turns into a saved post. */
final class ObjectRanges {
    enum Source { UNKNOWN, FEET, CROPPED, STEREO, BOTH, SILHOUETTE, BOUND, TOP }
    record Range(SceneObjects.Shape shape,double depth,double margin,double confidence,
                 Vec2 at,double width,Source source,int samples,PlaneMatte.Top top){
        Range(SceneObjects.Shape shape,double depth,double margin,double confidence,
              Vec2 at,double width,Source source,int samples){
            this(shape,depth,margin,confidence,at,width,source,samples,null);
        }
        boolean usable(){return source!=Source.UNKNOWN&&confidence>=.64;}
        boolean mobile(){return SceneObjects.moving(shape.label());}
        double far(){return depth+margin;}
    }
    private static Range unknown(SceneObjects.Shape s){
        return new Range(s,0,0,0,null,0,Source.UNKNOWN,0);
    }
    static List<Range> solve(DepthSweep.View view,DepthSweep.Result stereo,SurfaceAtlas.Model model){
        SceneObjects.Mask mask=view.mask();
        if(mask==null||mask.objects().isEmpty())return Collections.emptyList();
        ArrayList<Range> result=new ArrayList<>(mask.objects().size());
        for(var s:mask.objects())result.add(range(s,view,stereo,model));
        return Collections.unmodifiableList(result);
    }
    // The mask often arrives after stereo. An unlabelled point is useful if
    // deeply inside this instance in the exact exposure being classified.
    static boolean inside(SceneObjects.Mask mask,SceneObjects.Shape s,int x,int y){
        int w=mask.w();
        if(x<2||y<2||x>=w-2||y>=mask.h()-2)return false;
        int i=y*w+x,id=s.id();
        var group=mask.groups();
        return (group[i]&255)==id&&(mask.weights()[i]&255)>=172&&group[i-2]==id&&group[i+2]==id
            &&group[i-2*w]==id&&group[i+2*w]==id;
    }
    private static Range range(SceneObjects.Shape s,DepthSweep.View view,DepthSweep.Result stereo,SurfaceAtlas.Model model){
        Camera c=view.camera();var mask=view.mask();
        int label=s.label();
        boolean mobile=SceneObjects.moving(label);
        boolean person=label==SceneObjects.PERSON;
        double x=.5*(s.left()+s.right());
        boolean fixed=SceneObjects.fixed(label);
        if(s.confidence()<(fixed?.64:.69))return unknown(s);
        // The bottom of a large cut-off person gives only a conservative
        // upper bound from the ground ray. A cropped table gives no such bound.
        boolean feet=(person||label==8||label==12||SceneObjects.furniture(label)||label==16||label==2);
        double ground=0;
        V foot=c.ray(x,s.bottom());
        if(feet&&foot.y()<-.135&&(!s.cutBottom()||person&&s.pixels()>=.065*mask.w()*mask.h())){
            double z=-c.centre().y()/foot.y();
            double extent=s.height()*z/c.fy();
            double width=s.width()*z/c.fx();
            if(z>.18&&z<5.4&&extent>.13&&width>.095&&
                    (!person||extent>.31&&width<2.1&&(s.cutBottom()||extent<2.85)))ground=z;
        }

        // The lowest visible pixel of a tabletop often belongs to its
        // rim, not a foot. Fit a separate height, and never place an
        // invisible obstacle at that ray's intersection with the floor.
        var slab=PlaneMatte.top(view,stereo,model,s);
        if(slab==null&&stereo.challenge()!=null)slab=stereo.challenge().table(view,s);
        if(slab!=null){
            double z=(slab.near()+slab.far())*.5;
            return new Range(s,z,slab.far()-z+.12,s.confidence(),null,s.width()*z/c.fx(),Source.TOP,slab.votes(),slab);
        }
        if(person){
            double limit=SilhouetteLimit.estimate(c,s,mask,foot);
            if(limit>0&&(ground==0||limit<ground)){
                return new Range(s,limit,.085,s.confidence()*.84,null,
                    s.width()*limit/c.fx(),Source.SILHOUETTE,0);
            }
        }
        double[] depths=new double[0];int count=0;
        if(!mobile){
            depths=new double[stereo.points().size()+model.cloud().size()];
            for(var p:stereo.points()){
                if(!p.checked()||p.world().y()<.11)continue;
                if(p.label()!=label&&!(fixed&&p.label()==0&&inside(mask,s,p.x(),p.y())))continue;
                if(mask.groups()[p.y()*mask.w()+p.x()]==s.id())depths[count++]=p.depth();
            }
            int current=count;
            for(var q:model.cloud()){
                if(q.floor()||c.time()<q.seen()||c.time()-q.seen()>4_000_000_000L)continue;
                boolean unlabelled=fixed&&s.confidence()>=.8&&q.label()==0&&q.hits()>=2&&q.point().y()>.12
                    &&q.seen()<c.time()&&c.time()-q.seen()<=950_000_000L&&(current>=2||
                    ground==0&&s.confidence()>.87&&q.tone()>=0&&q.sampled()==q.seen()&&q.hits()>=3);
                if(!unlabelled&&q.label()!=label)continue;
                var d=q.point().minus(c.centre());
                double z=d.dot(c.forward());
                if(z<.2)continue;
                int u=(int)Math.round(c.cx()+c.fx()*d.dot(c.right())/z);
                int v=(int)Math.round(c.cy()+c.fy()*d.dot(c.up())/z);
                if(u>=0&&u<mask.w()&&v>=0&&v<mask.h()&&mask.groups()[v*mask.w()+u]==s.id()
                    &&(!unlabelled||inside(mask,s,u,v)&&(current>=2||Math.abs(q.tone()-view.image().at(u,v))<=22)))
                    depths[count++]=z;
            }
        }
        double depth,margin,confidence=s.confidence();
        Source source;
        // When the lower contour is above the floor, extending its ray to
        // y=0 gives a far bound, not a walkable position. Never use this for
        // locomotion or put it in the room map. Keep only the confident core.
        if(count<4&&fixed&&!s.cutBottom()&&(ground==0||confidence<.78)&&foot.y()<-.22&&
                s.pixels()>=mask.w()*mask.h()/45&&s.height()>12&&s.width()>10){
            double upper=-c.centre().y()/foot.y();
            int solid=0;
            for(int y=s.bottom();y<=s.top();y++)for(int u=s.left();u<=s.right();u++)
                if(inside(mask,s,u,y)&&(mask.weights()[y*mask.w()+u]&255)>=194)solid++;
            if(solid>=Math.max(32,s.pixels()/10)&&upper>.28&&upper<4.8){
                double width=s.width()*upper/c.fx();
                return new Range(s,upper,.14+.105*upper+.09*width,confidence,null,width,Source.BOUND,0);
            }
        }
        if(count>=4){
            Arrays.sort(depths,0,count);
            double lo=depths[count/5],mid=depths[count/2],hi=depths[4*count/5];
            if(!(hi-lo<Math.max(.63,.39*mid)))return unknown(s);
            depth=mid;
            margin=.035+.02*mid+.36*(hi-lo);
            source=Source.STEREO;
            if(fixed&&s.confidence()<.78&&ground==0)return unknown(s);
            if(fixed&&ground>0&&s.confidence()<.84)
                margin=Math.max(margin,ground-mid+.105+.10*ground);
            if(ground>0){
                if(Math.abs(ground-mid)>Math.max(.67,.44*mid))return unknown(s);
                // A few points on one side of a broad, uncertain shape
                // do not locate its other side. Respect the farther cue.
                if(count<10&&s.confidence()<.78)
                    margin=Math.max(margin,ground-mid+.105+.10*ground);
                source=Source.BOTH;
            }
        }else if(ground>0){
            if(confidence<.69)return unknown(s);
            depth=ground;
            source=s.cutBottom()?Source.CROPPED:Source.FEET;
            margin=.065+depth*(person?.045:.09);
            if(!person&&s.confidence()<.78){
                // Narrow legs and a seat often give a confident core with
                // uncertain edges. Keep only the core and add depth margin.
                if(!SceneObjects.furniture(label)||s.confidence()<.735||s.pixels()<mask.w()*mask.h()/12)
                    return unknown(s);
                int core=0;
                for(int y=s.bottom();y<=s.top();y++)for(int u=s.left();u<=s.right();u++){
                    int i=y*mask.w()+u;
                    if(mask.groups()[i]==s.id()&&(mask.weights()[i]&255)>=219)core++;
                }
                if(core<s.pixels()/6)return unknown(s);
                margin+=.12;
            }
            if(s.cutBottom())confidence*=.89;
        }else return unknown(s);
        // The position below a floor contact only serves navigation when
        // both feet and a recent pose are available. Never save a person.
        V world=c.centre().plus(c.ray(x,ground>0?s.bottom():.5*(s.top()+s.bottom())).times(ground>0?ground:depth));
        return new Range(s,depth,margin,confidence,new Vec2(world.x(),world.z()),
                s.width()*depth/c.fx(),source,count);
    }
}
