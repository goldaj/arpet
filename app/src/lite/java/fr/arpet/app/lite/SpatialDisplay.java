package fr.arpet.app.lite;

import android.content.Context;
import android.os.SystemClock;
import fr.arpet.app.SessionLog;
import fr.arpet.app.render.Guides;
import fr.arpet.app.render.PetRenderer;
import fr.arpet.app.render.VisualFrameReader;
import java.util.Collections;

/** GL side of scene perception. Never writes to a camera pose or a pet transform. */
final class SpatialDisplay {
    private static final long MS=1_000_000L;
    private static final int W=VisualFrameReader.WIDTH,H=VisualFrameReader.HEIGHT;
    private final TrackingLoop tracking;
    final ScenePerception perception;
    private final DepthMatte depth=new DepthMatte(W,H);
    private ScenePerception.Result last;
    private DepthMatte.Frame painted;
    private DepthMatte.Layer layer,extra,previousMesh;
    private int epoch;
    private long paintedAt,recorded,reported;
    private String reason="initial";
    GroundFlow.Frame recent;
    SpatialDisplay(Context app,TrackingLoop tracking){
        this.tracking=tracking;perception=new ScenePerception(app);epoch=tracking.room.epoch;
    }
    void reset(){
        perception.reset();recent=null;painted=null;last=null;layer=extra=previousMesh=null;
        epoch=tracking.room.epoch;paintedAt=0;tracking.room.terrain.clear();
    }
    void scene(SceneWorker.Result result,long now,boolean vision){
        if(epoch!=tracking.room.epoch)reset();
        var archive=perception.geometry();
        boolean current=vision&&archive.aligned()&&now>=archive.stamp()&&now-archive.stamp()<=1300*MS;
        tracking.room.forecast=current?archive.forecast():null;
        tracking.closure.offer(current?archive.correction():null);
        if(!vision)return;
        if(result!=null&&result.measured()&&!result.reset()&&result.pose()!=null){
            perception.offer(result.frame(),result.pose(),result.lines(),true,strained());
        }
        var update=perception.current();
        if(update!=null&&now-update.stamp()>1800*MS)update=null;
        if(update==last)return;
        last=update;
        var terrain=tracking.room.terrain;
        if(update==null){previousMesh=null;terrain.clear();return;}
        if(now-update.model().time()<1800*MS)terrain.update(update.model());
        var semantic=update.segmentation();
        // An empty preview does not erase the last static measurement. Keep
        // its original exposure and run every usual reprojection/age check.
        if(semantic!=null&&semantic.view().mask()!=null&&semantic.view().mask().hasMotion())
            previousMesh=null;
        else {
            // A measured response can be packaged with semantic labels
            // instead of a separate mesh. Retain the same static surface
            // in either case. A late revision replaces its original image,
            // even if the revised mask becomes empty.
            var geometry=update.geometry();
            if(geometry!=null&&geometry.covered()>=10)previousMesh=geometry;
            if(semantic!=null){
                var classified=semantic.matte();
                long t=classified.view().camera().time();
                if(previousMesh==null||t>=previousMesh.view().camera().time()){
                    if(classified.mobiles()==0&&classified.covered()>=10&&
                        (classified.geometry()>0||classified.atlasPixels()>0))previousMesh=classified;
                    else if(previousMesh!=null&&classified.view().sameImage(previousMesh.view()))previousMesh=null;
                }
            }
        }
        if(semantic!=null&&now-semantic.view().camera().time()<650*MS)
            terrain.objects(semantic.view().camera().time(),semantic.objects());
        terrain.familiar(!perception.visit().selected().isEmpty()||update.place()!=null&&update.place().known()?1:0);
    }
    void fallback(GroundFlow.Frame f,LivePoseFusion.Pose p){
        recent=f;
        var pose=new AnchoredPose.Pose(p.horizontal(),p.height());
        boolean held=tracking.room.supported(f,pose,tracking.rest.resting());
        perception.offer(f,pose,Collections.emptyList(),false,strained(),held);
    }
    // At risk of losing a visual update, give priority to tracking for the
    // next interval. A supported camera may still segment moving people.
    private boolean strained(){
        return tracking.stats.strained()||!tracking.rest.resting()&&tracking.forecast.risk()>.38;
    }

    void occlusion(PetRenderer renderer,long time,LivePoseFusion.Pose lens,LiteGeometry.Crop crop,
                   float[] view,int width,int height,boolean ready){
        var seg=last==null?null:last.segmentation();
        var mesh=last==null?null:last.geometry();
        if((mesh==null||mesh.covered()<10)&&previousMesh!=null&&time>=previousMesh.view().camera().time()
                &&time-previousMesh.view().camera().time()<=850*MS)mesh=previousMesh;
        var checked=perception.rechecked();
        if(checked!=null&&checked.covered()>=10&&(mesh==null||checked.view().camera().time()>mesh.view().camera().time()))mesh=checked;
        DepthMatte.Layer surface=null;
        if(seg!=null&&time-seg.view().camera().time()<=850*MS&&seg.matte().covered()>0&&crop.equals(seg.view().image().crop())){
            if(mesh!=null&&mesh!=seg.matte()&&!mesh.view().sameImage(seg.view())&&
                mesh.covered()>0&&crop.equals(mesh.view().image().crop()))surface=mesh;
            mesh=seg.matte();
        }
        String absent=!ready?"disabled":epoch!=tracking.room.epoch?"epoch":recent==null?"noView":
            mesh==null?"noLayer":!crop.equals(mesh.view().image().crop())?"crop":
            time<=0||Math.abs(recent.time()-time)>180*MS?"unsynced":null;
        if(absent!=null){
            if(SessionLog.enabled()&&(!absent.equals(reason)||time-reported>500*MS)){
                SessionLog.event("lite.occlusion","captureNs",time,"result",absent,"pixels",0);
                reported=time;
            }
            reason=absent;
            painted=null;layer=extra=null;renderer.clearDepth();return;
        }
        if(mesh==layer&&surface==extra&&time>=paintedAt&&time-paintedAt<28*MS)return;
        long start=SystemClock.elapsedRealtimeNanos();
        var frame=new GroundFlow.Frame(W,H,recent.grey(),view,crop,lens.height(),time,lens.horizontal());
        var target=SceneTriangulation.Camera.from(frame,new AnchoredPose.Pose(lens.horizontal(),lens.height()));
        painted=depth.project(mesh,surface,target,recent);
        layer=mesh;extra=surface;paintedAt=time;reason=depth.result();
        if(painted==null)renderer.clearDepth();
        else renderer.depth(painted.texture(),W,H,width,height);
        if(SessionLog.enabled())SessionLog.event("lite.occlusion","captureNs",time,"sourceNs",mesh.view().camera().time(),
            "retainedStatic",previousMesh!=null&&(previousMesh==mesh||previousMesh==surface),
            "secondSourceNs",surface==null?null:surface.view().camera().time(),
            "result",reason,"appearanceDropped",depth.removed(),"outside",depth.offscreen(),
            "atlasPixels",mesh.atlasPixels()+(surface==null?0:surface.atlasPixels()),
            "meshSamples",mesh.geometry()+(surface==null?0:surface.geometry()),"mobile",mesh.mobiles(),"pixels",painted==null?0:painted.pixels(),
            "moving",painted==null?0:painted.shifted(),"rejected",painted==null?mesh.mobiles():painted.stale(),
            "partialCandidates",depth.partialCandidates(),"partialBlocks",depth.partialBlocks(),
            "partialPixels",depth.partialPixels(),"magnifiedPixels",depth.magnified,
            "projectNs",SystemClock.elapsedRealtimeNanos()-start);
    }
    String report(){
        if(last==null)return "";
        StringBuilder text=new StringBuilder("\nRelief · ").append(last.model().cloud().size()).append(" pts · ")
            .append(last.model().shelves().size()).append(" plans")
            .append(" · masque ").append(painted==null?"—":painted.pixels()+" px");
        var forecast=tracking.room.forecast;
        if(forecast!=null){
            if(forecast.dots().isEmpty())text.append(" · recalé, sans appui proche");
            else text.append(" · carte · ").append(forecast.dots().size()).append(" repères proches");
        }
        else if(last.place()!=null&&last.place().known())text.append(" · lieu reconnu");
        if(last.segmentation()!=null&&SystemClock.elapsedRealtimeNanos()-last.segmentation().view().camera().time()<850*MS){
            int shown=0;
            for(var obj:last.segmentation().objects()){
                if(shown>=3)break;
                if(!obj.usable()&&!SceneObjects.fixed(obj.shape().label())&&obj.shape().confidence()<.81)continue;
                text.append(shown++==0?"\n":" · ").append(SceneObjects.name(obj.shape().label()));
                if(obj.top()!=null)text.append(" · plateau à ").append(Math.round(obj.top().height()*100)).append(" cm du sol");
                else if(obj.source()==ObjectRanges.Source.BOUND)text.append(" ≤ ").append(Math.round(obj.far()*100)).append(" cm");
                else if(obj.usable())text.append(" ≈ ").append(Math.round(obj.depth()*100)).append(" cm");
                else text.append(" ?");
            }
        }
        return text.toString();
    }

    void guides(Guides g,float[] vp,long now,boolean visible){
        if(!visible&&now-recorded<150*MS)return;
        recorded=now;
        var map=tracking.room.terrain.model();
        if(last!=null&&now>=last.uprights().time()&&now-last.uprights().time()<650*MS){
            float[] edges=last.uprights().spans();
            for(int i=0;i<edges.length;i+=4)
                g.world("surface.upright",0xEDFFA45D,vp,edges[i],edges[i+2],edges[i+1],
                    edges[i],edges[i+3],edges[i+1]);
        }
        if(last!=null&&now>=last.contacts().time()&&now-last.contacts().time()<650*MS){
            float[] edges=last.contacts().spans();
            for(int i=0;i<edges.length;i+=6)
                g.world("surface.base",0xDE65C8FF,vp,edges[i],edges[i+1],edges[i+2],
                    edges[i+3],edges[i+4],edges[i+5]);
        }
        // Project the contour of the actual instance rather than a rectangle.
        var sem=last==null?null:last.segmentation();
        if(sem!=null&&now>=sem.view().camera().time()&&now-sem.view().camera().time()<750*MS){
            var mask=sem.view().mask();var lens=sem.view().camera();
            int left=150;
            for(var obj:sem.objects()){
                if(!obj.usable()||obj.mobile()||!SceneObjects.fixed(obj.shape().label()))continue;
                var s=obj.shape();int w=mask.w();
                for(int y=Math.max(1,s.bottom());y<=Math.min(mask.h()-2,s.top())&&left>0;y+=2)
                    for(int x=Math.max(1,s.left());x<=Math.min(w-2,s.right())&&left>0;x++){
                        int k=y*w+x;var g0=mask.groups();
                        if(g0[k]!=s.id()||g0[k-1]==s.id()&&g0[k+1]==s.id()&&g0[k-w]==s.id()&&g0[k+w]==s.id())continue;
                        var ray=lens.ray(x,y);
                        double z=obj.top()==null?obj.depth():obj.top().depth(lens.centre(),ray);
                        if(z<=0)continue;
                        var a=lens.centre().plus(ray.times(z));
                        g.world("surface.object",0xFFBB94FF,vp,(float)a.x(),(float)a.y(),(float)a.z(),
                            (float)a.x(),(float)a.y()+.017f,(float)a.z());
                        left--;
                    }
            }
        }
        for(var face:map.layout().faces()){
            int tint=face.reachesBody()?0xEDFFA45D:0xDEBFBFFF;
            float ax=(float)face.a().x(),az=(float)face.a().z(),bx=(float)face.b().x(),bz=(float)face.b().z();
            float lo=(float)face.low(),hi=(float)face.high();
            g.world("surface.face",tint,vp,ax,lo,az,bx,lo,bz);
            g.world("surface.face",tint,vp,ax,hi,az,bx,hi,bz);
            g.world("surface.face",tint,vp,ax,lo,az,ax,hi,az);
            g.world("surface.face",tint,vp,bx,lo,bz,bx,hi,bz);
        }
        for(var gate:map.layout().openings())if(gate.floor()){
            g.world("surface.passage",0xED61F3AC,vp,(float)gate.a().x(),.02f,(float)gate.a().z(),
                (float)gate.b().x(),.02f,(float)gate.b().z());
        }
        int cap=Math.max(1,(map.cloud().size()+149)/150);
        for(int i=0;i<map.cloud().size();i+=cap){
            var cell=map.cloud().get(i);
            var p=cell.point();
            float x=(float)p.x(),y=(float)p.y(),z=(float)p.z();
            g.world("surface.point",cell.floor()?0xAD7AFDD7:0xEAFFB376,vp,x-.012f,y,z,x+.012f,y,z);
        }
        for(var p:map.shelves()){
            int tint=map.shelter(p)?0xFF61F3AC:0xFFDBACFF;
            float x=(float)p.centre().x(),y=(float)p.height(),z=(float)p.centre().z();
            float a=(float)(p.axis().x()*p.span()),b=(float)(p.axis().z()*p.span());
            float c=(float)(-p.axis().z()*p.depth()),d=(float)(p.axis().x()*p.depth());
            float[] edge=p.rim();
            for(int i=0;i<edge.length;i+=4){
                g.world("surface.rim",tint,vp,x+a*edge[i]+c*edge[i+1],y,z+b*edge[i]+d*edge[i+1],
                    x+a*edge[i+2]+c*edge[i+3],y,z+b*edge[i+2]+d*edge[i+3]);
            }
        }
        for(var b:map.blocks()){
            float x=(float)b.at().x(),z=(float)b.at().z();
            g.world("surface.block",0xDEFFA2CE,vp,x,(float)b.bottom(),z,x,(float)b.top(),z);
        }
        if(painted==null||now-paintedAt>300*MS)return;
        var buffer=painted.texture();
        int n=0;
        for(int y=1;y<H-1&&n<360;y+=2)for(int x=1;x<W-1&&n<360;x++){
            int i=2*(y*W+x)+1;
            if(buffer.get(i)==0||buffer.get(i-2)!=0&&buffer.get(i+2)!=0&&
                    buffer.get(i-2*W)!=0&&buffer.get(i+2*W)!=0)continue;
            g.point("surface.occlusion",0xFFF9F081,(x+.5f)/W,1-(y+.5f)/H);n++;
        }
    }
}
