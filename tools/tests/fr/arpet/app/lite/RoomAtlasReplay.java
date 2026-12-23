package fr.arpet.app.lite;

import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Independent odd and even visits. A known non-identity transform
 * separates the two coordinate systems. Never read reference depth
 * when assembling the room. Include foreign rooms as negative controls. */
public final class RoomAtlasReplay {
    private record Visit(List<MetricView> shots,RoomMemory.Preview map,Rigid pose){}
    private static Visit visit(List<RgbdReplay.Sample> frames,int pass){
        var stereo=new DepthSweep();var recent=new MetricWindow();var memory=new RoomMemory();
        var shots=new ArrayList<MetricView>();
        var pose=pass==0?Rigid.ID:new Rigid(.8,.6,.70,-.34);
        int thin=Integer.getInteger("arpet.corners",0);
        boolean split=Boolean.getBoolean("arpet.split");
        int half=frames.size()/2;
        int begin=split?pass*half:pass,end=split&&pass==0?half:frames.size();
        for(int i=begin;i<end;i+=split?1:2){
            var item=frames.get(i);var v=item.view();
            var view=MetricView.capture(1+pass,v,stereo.measure(v),item.print());
            if(view==null)continue;
            view=recent.add(view);if(view==null)continue;
            if(thin>0){
                int n=0;
                for(int j=0;j<view.depth().length;j++)if(view.depth()[j]>0&&++n>thin)view.depth()[j]=0;
            }
            memory.add(view,pose,pass+1,1000+i);shots.add(view);
        }
        return new Visit(shots,memory.preview(0,Rigid.ID,null,0,5000),pose);
    }
    private static void add(RoomAtlas atlas,Visit visit,int id)throws java.io.IOException{
        atlas.source(id,visit.shots.size(),visit.map,Collections.emptySet());
        int seq=id*10000;
        for(var frame:visit.shots){
            var bits=frame.features().usable()?PlaceBook.sketch(frame.features()):null;
            var bytes=frame.encode();
            atlas.capture(++seq,id,id,id,visit.pose,MetricView.forPlan(bytes),bits,bytes);
        }
    }
    public static void main(String[] args)throws Exception{
        if(args.length==0)throw new IllegalArgumentException("Expected public RGB-D .apd samples");
        var first=new ArrayList<Visit>();var second=new ArrayList<Visit>();
        for(var file:args){
            try(var in=Files.newInputStream(Path.of(file))){
                var frames=RgbdReplay.read(in);
                first.add(visit(frames,0));second.add(visit(frames,1));
            }
        }
        int yes=0,falseJoin=0,total=0;
        for(int i=0;i<args.length;i++)for(int j=0;j<args.length;j++){
            var reader=new RoomAtlas();
            var a=first.get(i);var b=second.get(j);
            add(reader,a,1);add(reader,b,2);
            long start=System.nanoTime();var plan=reader.assemble();
            if(i!=j){total++;if(plan.visual()>0)falseJoin++;continue;}
            if(plan.visual()>0&&plan.situated()==plan.frames())yes++;
            if(plan.visual()==0){System.out.printf("Scène %d · en attente%n",i+1);continue;}
            double displacement=0,angle=0;
            var t=reader.relative(1,2);
            if(t!=null){
                angle=Math.toDegrees(t.angle(b.pose));
                for(var shot:a.shots){
                    V p=shot.camera().centre();
                    displacement=Math.max(displacement,t.apply(p).minus(b.pose.apply(p)).norm());
                }
                if(displacement>.16||angle>5)throw new AssertionError("incorrect alignment "+displacement+" / "+angle);
            }
            var relief=RoomRelief.build(plan.map(),plan.edges());
            System.out.printf("Scène %d · %d/%d vues · %d raccord · %d cumulé · %d par rayons · %d points · %d faces · %.1f cm · %.2f° · %.0f ms%n",
                i+1,plan.situated(),plan.frames(),plan.visual(),plan.cloud(),reader.rayLinks,relief.points().size(),
                relief.faces().size(),displacement*100,angle,(System.nanoTime()-start)*1e-6);
        }
        System.out.printf("Retours %d/%d · intrus %d/%d%n",yes,args.length,falseJoin,total);
        if(falseJoin>0)throw new AssertionError("foreign rooms");
        if(yes<Integer.getInteger("arpet.minimum",args.length))throw new AssertionError("unplaced visits");
    }
}
