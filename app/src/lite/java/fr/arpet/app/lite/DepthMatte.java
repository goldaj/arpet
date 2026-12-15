package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;

/** A low-resolution per-pixel far bound, in the same bottom-up viewport
 * as the camera. The GPU compares it to each fur, eye and shadow fragment.
 * The mask is transient. Neither a box nor the room map erases pixels. */
final class DepthMatte {
    private static final long MS=1_000_000L;
    static final double STEP=.025;
    record Layer(DepthSweep.View view,byte[] distances,byte[] moving,int covered,int geometry,int mobiles,int atlasPixels,int verifiedPixels,int topPixels,byte[] fresh){
        Layer(DepthSweep.View view,byte[] distances,byte[] moving,int covered,int geometry,int mobiles){
            this(view,distances,moving,covered,geometry,mobiles,0,0,0,null);
        }
    }
    record Frame(int w,int h,ByteBuffer texture,int pixels,int shifted,int stale,long stamp){}
    private final int w,h;
    private final byte[] near,footprints;
    int magnified;
    private final byte[] upload;
    private final ByteBuffer texture;
    private final int[] sx=new int[25],sy=new int[25];
    private final boolean[] valid=new boolean[25],partial=new boolean[25];
    private final int[] dx=new int[29],dy=new int[29];
    private final int[] sortedX=new int[29],sortedY=new int[29];
    private final SilhouetteMotion motion=new SilhouetteMotion();
    private final PartialSilhouette patches;
    int partialCandidates(){return patches.candidates();}
    int partialBlocks(){return patches.blocks();}
    int partialPixels(){return patches.pixels();}

    DepthMatte(int w,int h){
        this.w=w;this.h=h;
        patches=new PartialSilhouette(w,h);
        near=new byte[w*h];footprints=new byte[w*h];upload=new byte[w*h*2];texture=ByteBuffer.allocateDirect(upload.length);
    }
    private static void write(byte[] distances,int at,double bound){
        int n=(int)Math.ceil(bound/STEP);
        if(n>0&&n<=255&&(distances[at]==0||(distances[at]&255)>n))distances[at]=(byte)n;
    }
    static Layer build(DepthSweep.View view,DepthSweep.Result stereo,List<ObjectRanges.Range> objects){
        return build(view,stereo,objects,null);
    }
    static Layer build(DepthSweep.View view,DepthSweep.Result stereo,List<ObjectRanges.Range> objects,SurfaceAtlas.Model model){
        int w=view.image().width(),h=view.image().height();
        byte[] depth=stereo.field()==null?new byte[w*h]:stereo.field().clone(),moving=new byte[w*h];
        SceneObjects.Mask mask=view.mask();
        if(mask!=null&&stereo.field()!=null)mask.clearMoving(depth);
        var c=view.camera();
        int mesh=0,mobiles=0;
        // Only fill contiguous measured quadrilaterals. Never bridge the
        // depth discontinuity between a table rim and the far wall.
        if(stereo.points().size()>=4){
            float[] z=new float[w*h];
            for(var p:stereo.points())if(p.checked()&&p.world().y()>.095){
                z[p.y()*w+p.x()]=(float)p.depth();
            }
            for(var p:stereo.points()){
                int i=p.y()*w+p.x();
                if(p.x()+6>=w||p.y()+6>=h||z[i]==0)continue;
                double a=z[i],b=z[i+6],d=z[i+6*w],e=z[i+6*w+6];
                double lo=Math.min(Math.min(a,b),Math.min(d,e)),hi=Math.max(Math.max(a,b),Math.max(d,e));
                if(lo<=0||hi-lo>Math.min(.205,.09*lo+.035))continue;
                for(int y=0;y<6;y++)for(int x=0;x<6;x++){
                    int k=i+y*w+x;
                    double range=((a*(6-x)+b*x)*(6-y)+(d*(6-x)+e*x)*y)/36;
                    if(mask==null||!SceneObjects.moving(mask.label(p.x()+x,p.y()+y)))
                        write(depth,k,range+.05+.028*range);
                }
            }
        }
        SurfaceCover.extend(view,stereo,depth);
        int atlasPixels=AtlasMatte.add(view,stereo,model,depth);
        int verified=stereo.challenge()==null?0:stereo.challenge().add(view,stereo,model,depth);
        atlasPixels+=verified;
        byte[] fresh=null;
        if(atlasPixels>0){
            fresh=depth.clone();
            if(stereo.field()!=null)for(int i=0;i<fresh.length;i++)if(stereo.field()[i]!=0)fresh[i]=0;
            if(mask!=null)mask.clearMoving(fresh);
        }
        int added=stereo.band()==null?0:stereo.band().add(view,stereo.points(),depth);
        if(model!=null&&(stereo.checked()>=3||added>25)){
            atlasPixels+=DepthLinks.join(view,depth);
            atlasPixels+=SurfaceInterior.join(view,depth);
        }
        for(byte d:depth)if(d!=0)mesh++;
        if(mask!=null)for(var object:objects){
            if(!object.usable()||object.top()!=null)continue;
            var s=object.shape();boolean dynamic=object.mobile();
            if(dynamic)mobiles++;
            // A standing person's points are roughly on the vertical plane
            // through the feet. Camera-space depth varies along that plane.
            V bottom=c.ray(.5*(s.left()+s.right()),s.bottom());
            double norm=Math.hypot(bottom.x(),bottom.z());
            double slopeX=bottom.x()/Math.max(.15,norm),slopeZ=bottom.z()/Math.max(.15,norm);
            int minimum=object.source()==ObjectRanges.Source.BOUND?191:145;
            if(!dynamic&&s.confidence()<.78){
                if(object.source()==ObjectRanges.Source.FEET)minimum=200;
                if(object.source()==ObjectRanges.Source.STEREO)minimum=180;
                if(object.source()==ObjectRanges.Source.BOTH&&object.samples()<10)minimum=215;
            }
            for(int y=s.bottom();y<=s.top();y++)for(int x=s.left();x<=s.right();x++){
                int k=y*w+x;
                if(mask.groups()[k]!=s.id()||(mask.weights()[k]&255)<minimum)continue;
                double far=object.far();
                if(dynamic||object.source()==ObjectRanges.Source.BOUND){
                    double tx=(x-c.cx())/c.fx(),ty=(y-c.cy())/c.fy();
                    double dot=(c.forward().x()+tx*c.right().x()+ty*c.up().x())*slopeX+
                        (c.forward().z()+tx*c.right().z()+ty*c.up().z())*slopeZ;
                    if(dot<.115)continue;
                    far=object.depth()*(norm/dot)+object.margin();
                    if(s.label()==SceneObjects.PERSON)far+=SilhouetteLimit.edge(mask,s.id(),x,y);
                    if(dynamic)moving[k]=(byte)s.id();
                }
                write(depth,k,far);
            }
        }
        int top=PlaneMatte.add(view,stereo,model,depth,objects);
        // Current geometry and silhouettes always win. This final pass is
        // display-only. The cache for future frames was already copied.
        if(stereo.pause()!=null&&(mask==null||!mask.hasMotion())){
            byte[] old=stereo.pause().field();
            for(int i=0;i<depth.length;i++)if(depth[i]==0&&old[i]!=0){
                depth[i]=old[i];mesh++;
            }
        }
        if(stereo.challenge()!=null){
            mesh-=stereo.challenge().clearFloor(view,depth,moving,fresh);
            mesh=Math.max(0,mesh-stereo.challenge().clearMeasured(view,stereo.points(),depth,moving,fresh));
        }
        int count=0; // final texture occupancy
        for(byte v:depth)if(v!=0)count++;
        return new Layer(view,depth,moving,count,mesh,mobiles,atlasPixels+top,verified,top,fresh);
    }

    /** Reproject using the *current* lens, even between segmentation passes.
     * Moving shapes additionally need matching patches on the current Y plane. */
    Frame project(Layer layer,Camera target,GroundFlow.Frame recent){
        return project(layer,null,target,recent);
    }
    private int shifted,stale,removed,offscreen;
    private String rejection;
    String result(){return rejection;}
    int removed(){return removed;}
    int offscreen(){return offscreen;}
    Frame project(Layer layer,Layer extra,Camera target,GroundFlow.Frame recent){
        patches.begin();magnified=removed=offscreen=0;rejection="pose";
        if(target==null)return null;
        rejection="empty";
        Arrays.fill(near,(byte)0);Arrays.fill(footprints,(byte)0);
        shifted=stale=0;
        long lastSource=accumulate(layer,target,recent);
        // Keep the new stereo surface between predictions of a person.
        // Each layer has its own lens, mask age and appearance check.
        if(extra!=null&&extra!=layer&&extra.mobiles==0)
            lastSource=Math.max(lastSource,accumulate(extra,target,recent));
        if(lastSource<0)return null;
        texture.clear();
        int count=0;
        for(int i=0;i<near.length;i++){
            int d=near[i]&255;
            if(d==0&&footprints[i]!=0){d=footprints[i]&255;magnified++;}
            if(d==0&&i>w&&i<near.length-w-1&&i%w!=0&&i%w!=w-1){
                int a=near[i-w]&255,b=near[i+w]&255,c=near[i+1]&255,e=near[i-1]&255;
                if(a>0&&b>0&&c>0&&e>0&&Math.abs(a-b)+Math.abs(c-e)<8)
                    d=Math.max(Math.max(a,b),Math.max(c,e));
            }
            if(d!=0)count++;
            upload[2*i]=(byte)d;upload[2*i+1]=(byte)(d==0?0:255);
        }
        texture.put(upload);
        texture.flip();
        rejection=count>=10?"ok":removed>0?"appearance":offscreen>0?"outside":"sparse";
        return count<10?null:new Frame(w,h,texture,count,shifted,stale,lastSource);
    }

    private long accumulate(Layer layer,Camera target,GroundFlow.Frame recent){
        if(layer==null||layer.covered<10||layer.distances.length!=near.length)return -1;
        var source=layer.view.camera();
        long age=target.time()-source.time();
        V delta=source.centre().minus(target.centre());
        if(age<0||age>850*MS){rejection="age";return -1;}
        if(delta.norm()>.48||source.forward().dot(target.forward())<.87){rejection="motion";return -1;}
        var original=layer.view.image();
        boolean colour=layer.mobiles>0&&age>50*MS&&recent!=null&&w%4==0&&h%4==0
            &&original.chroma()!=null&&recent.chroma()!=null
            &&original.chroma().length==w*h/8&&recent.chroma().length==w*h/8;
        var map=new RayTransfer(source,target);
        if(layer.mobiles>0){
            Arrays.fill(valid,false);Arrays.fill(partial,false);Arrays.fill(sx,0);Arrays.fill(sy,0);
            int budget=3;
            for(var s:layer.view.mask().objects())if(SceneObjects.moving(s.label())){
                if(age>510*MS){stale++;continue;}
                boolean ok=age<=50*MS;
                if(!ok&&recent!=null&&recent.width()==w&&recent.height()==h&&
                        Math.abs(target.time()-recent.time())<=90*MS){
                    ok=match(layer,s,target,recent,delta);
                    if(!ok&&budget>0&&s.pixels()>=150){
                        budget--;
                        if(motion.follow(layer,s,target,recent,delta)){
                            sx[s.id()]=motion.x;sy[s.id()]=motion.y;
                            partial[s.id()]=motion.partial;
                            ok=!motion.partial||patches.verify(layer,s,map,recent,motion.x,motion.y);
                        }
                    }
                }
                if(ok){
                    valid[s.id()]=true;
                    if(Math.abs(sx[s.id()])+Math.abs(sy[s.id()])>0)shifted++;
                }else stale++;
            }
        }
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int i=y*w+x,n=layer.distances[i]&255;
            if(n==0)continue;
            int id=layer.moving[i]&255;
            if(id!=0&&!valid[id]){removed++;continue;}
            double range=STEP*n,z=map.depth(x,y,range);
            if(z<.13||z>255*STEP)continue;
            double a=map.x(x,y,range,z)+sx[id];
            double b=map.y(x,y,range,z)+sy[id];
            if(!(a>=-.5&&b>=-.5&&a<w-.5&&b<h-.5)){offscreen++;continue;}
            int u=(int)(a+.5),v=(int)(b+.5),p=v*w+u;
            if(id!=0&&partial[id]){
                if(!patches.matches(id,original,x,y,recent,u,v))continue;
                // Increase the far bound for unobserved motion in depth.
                z+=.026+.36e-9*age;
            }else if(id!=0&&age>50*MS){
                int diff=Math.abs(recent.at(u,v)-original.at(x,y));
                if(diff>42)continue;
                if(colour){
                    int j=2*((v>>2)*(w>>2)+(u>>2)),k=2*((y>>2)*(w>>2)+(x>>2));
                    var aUV=original.chroma();var bUV=recent.chroma();
                    int change=Math.abs((bUV[j]&255)-(aUV[k]&255))+Math.abs((bUV[j+1]&255)-(aUV[k+1]&255));
                    if(change>50||diff+change/2>42)continue;
                }
            }
            if(id==0&&age>115*MS&&recent!=null&&recent.width()==w&&recent.height()==h&&
                    Math.abs(recent.at(u,v)-layer.view.image().at(x,y))>48){removed++;continue;}
            write(near,p,z-1e-6);
            // During an approach, a source pixel can project to more
            // than one target pixel. Single-pixel reprojection leaves
            // regular transparent slits even within a measured surface.
            if(id==0&&z<.94*range&&x>0&&x<w-1&&y>0&&y<h-1&&u>0&&u<w-1&&v>0&&v<h-1){
                double limit=Math.max(.08,1-.5*range/z);
                int ex=Math.abs(a-u)<limit?0:(a>u?1:-1),ey=Math.abs(b-v)<limit?0:(b>v?w:-w);
                if((ex!=0||ey!=0)&&interior(layer,i,n)){
                    if(ex!=0)extend(p+ex,i,layer,recent,z);
                    if(ey!=0)extend(p+ey,i,layer,recent,z);
                    if(ex!=0&&ey!=0)extend(p+ex+ey,i,layer,recent,z);
                }
            }
        }
        return source.time();
    }
    private boolean interior(Layer layer,int i,int value){
        for(int j=0;j<4;j++){
            int q=i+(j==0?-1:j==1?1:j==2?-w:w);
            if(layer.moving[q]!=0||layer.distances[q]==0||Math.abs((layer.distances[q]&255)-value)>3)return false;
        }
        return true;
    }
    private void extend(int target,int origin,Layer layer,GroundFlow.Frame recent,double z){
        if(near[target]!=0||recent==null||recent.width()!=w||recent.height()!=h||
            Math.abs((recent.grey()[target]&255)-(layer.view.image().grey()[origin]&255))>34)return;
        // Never replace a direct projection with a splat. On collision,
        // favour the more distant bound so the extension remains cautious.
        int n=(int)Math.ceil(z/STEP)+1;
        if(n<=255&&n>(footprints[target]&255))footprints[target]=(byte)n;
    }

    // Median of locally unique displacement estimates. Never feed object
    // motion into the camera pose. Bound the search even for a full screen.
    private boolean match(Layer layer,SceneObjects.Shape shape,Camera to,GroundFlow.Frame recent,V delta){
        int n=0,tested=0,same=0;
        var old=layer.view.image();var a=layer.view.camera();
        int skipX=Math.max(3,shape.width()/6),skipY=Math.max(3,shape.height()/7);
        for(int y=Math.max(2,shape.bottom()+1);y<=Math.min(h-3,shape.top())&&n<dx.length&&tested<30;y+=skipY)
            for(int x=Math.max(2,shape.left()+1);x<=Math.min(w-3,shape.right())&&n<dx.length&&tested<30;x+=skipX){
                int i=y*w+x;
                if(layer.moving[i]!=shape.id()||layer.distances[i]==0)continue;
                var dir=delta.plus(a.ray(x,y).times((layer.distances[i]&255)*STEP));
                double z=dir.dot(to.forward());if(z<.15)continue;
                int u=(int)Math.round(to.cx()+to.fx()*dir.dot(to.right())/z);
                int v=(int)Math.round(to.cy()+to.fy()*dir.dot(to.up())/z);
                if(u<2||v<2||u>=w-2||v>=h-2)continue;
                tested++;
                int base=diff(old,recent,x,y,u,v);
                if(base<72)same++;
                if(base<32){dx[n]=0;dy[n++]=0;continue;}
                int best=base,du=0,dv=0,rival=3000;
                for(int j=-10;j<=10;j+=2)for(int k=-10;k<=10;k+=2){
                    if(j==0&&k==0||u+k<2||v+j<2||u+k>=w-2||v+j>=h-2)continue;
                    int cost=diff(old,recent,x,y,u+k,v+j);
                    if(cost<best){rival=best;best=cost;du=k;dv=j;}
                    else rival=Math.min(rival,cost);
                }
                if(best<108&&best+16<=rival){dx[n]=du;dy[n++]=dv;}
            }
        if(tested<4)return false;
        if(same>=.72*tested)return true;
        if(n<5||n<.34*tested)return false;
        System.arraycopy(dx,0,sortedX,0,n);System.arraycopy(dy,0,sortedY,0,n);
        Arrays.sort(sortedX,0,n);Arrays.sort(sortedY,0,n);int u=sortedX[n/2],v=sortedY[n/2],agree=0;
        for(int i=0;i<n;i++)if(Math.abs(dx[i]-u)+Math.abs(dy[i]-v)<=3)agree++;
        if(agree<n*.62)return false;
        sx[shape.id()]=u;sy[shape.id()]=v;
        return true;
    }
    private static int diff(GroundFlow.Frame f,GroundFlow.Frame g,int x,int y,int u,int v){
        int cost=0;
        for(int j=-2;j<=2;j+=2)for(int i=-2;i<=2;i+=2)cost+=Math.abs(f.at(x+i,y+j)-g.at(u+i,v+j));
        return cost;
    }
}
