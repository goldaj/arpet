package fr.arpet.app.lite;

import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.List;
import java.util.Random;
import java.util.Set;

public final class RoomSurveyTest {
    private static MetricView face(int i,int dx,boolean localized){
        var c=new Camera(1_000_000_000L+230_000_000L*i,new V(dx*.01,1.24,0),
            new V(1,0,0),new V(0,1,0),new V(0,0,-1),64,96,160,160);
        var features=new PlacePrint.Feature[16];var z=new double[16];var r=new Random(14);
        for(int k=0;k<16;k++){
            features[k]=new PlacePrint.Feature(38+k%4*17-dx,56+k/4*17,r.nextLong(),r.nextLong());
            if(localized)z[k]=1.60;
        }
        return new MetricView(1,c,new LiteGeometry.Crop(1,1,.4,.6,0),.04,
            new PlacePrint.Signature(features),z,new MetricView.Sample[0]);
    }
    private static void require(boolean value,String what){if(!value)throw new AssertionError(what);}
    public static void main(String[] args)throws Exception{
        var a=face(0,-30,true);var b=face(1,30,true);var c=face(2,0,false);
        require(MetricView.support(a.encode())==16&&MetricView.support(c.encode())==0,"legacy index");
        require(MetricView.support(new byte[110])==0,"truncated index");
        var obs=new MetricWindow();obs.add(face(0,-30,false));
        require(obs.add(face(1,30,false)).samples().length==0,"one baseline cannot map");
        var measured=obs.add(c);
        require(measured.triangulated()==16&&c.localized()==0,"independent observations only");
        var empty=new RoomMemory.Preview(0,List.of(),new RoomMemory.Summary(0,0,0,0,0,0));
        // Three solved poses with no active metric map, no depths and
        // no edges. The first two alone must not create any drawing.
        for(int variant=0;variant<3;variant++){
            var atlas=new RoomAtlas();
            atlas.source(0,3,empty,Set.of());
            for(int i=0;i<3;i++){
                var shot=face(i,variant==2?0:15*(i-1),false);
                long visit=variant==1&&i==2?2:1;
                atlas.capture(1+i,0,visit,1,Rigid.ID,shot,null,shot.encode());
            }
            var plan=atlas.assemble();
            require(plan.frames()==3,"all depthless frames survive");
            if(variant>0)require(plan.map().dots().isEmpty(),"no cross-visit or stationary measurement");
            else{
                require(plan.map().dots().size()==16&&plan.map().stats().stable()==0,"third bearing before depth lock");
                for(var dot:plan.map().dots())require(dot.replayed()&&Math.abs(dot.point().z()+1.6)<.005,"depthless track");
            }
        }
        var image=DepthSweepTest.view(0,0).image();
        var view=new DepthSweep.View(image,c.camera(),null);
        var edge=new SceneTracks.Line(0,3,6,8,.35,new double[]{-.25,1.14,-1.6,.24,1.14,-1.6});
        var uncertain=new SceneTracks.Line(1,7,3,8,.35,edge.xyz());
        var wired=MetricView.decode(c.withEdges(List.of(edge,uncertain),view).encode());
        require(wired.edges().size()==1&&MetricView.support(wired.encode())==0,"edges separate from anchors");
        var wireSurvey=new RoomSurvey(empty.dots(),null);
        wireSurvey.add(wired,Rigid.ID,1);wireSurvey.add(wired,Rigid.ID,1);
        var drawn=RoomRelief.build(empty,wireSurvey.edges());
        require(drawn.edges().size()==1&&drawn.faces().isEmpty()&&drawn.points().isEmpty()&&!drawn.targets().isEmpty(),
            "a tracked edge is not a wall");
        var revised=new RoomSurvey(empty.dots(),Set.of(RoomMemory.key(new V(0,1.14,-1.6))));
        revised.add(wired,Rigid.ID,1);
        require(revised.edges().isEmpty(),"changed location");
        // Near-horizontal rays cannot be placed on horizontal planes.
        // Four independent depths seed a fit; other bearings must agree.
        var shallow=face(3,0,true);var query=face(4,0,false);
        for(int i=0;i<16;i++){
            var old=shallow.features().points()[i];
            var horizontal=new PlacePrint.Feature(old.x(),86+i/4*7,old.first(),old.second());
            shallow.features().points()[i]=query.features().points()[i]=horizontal;
            shallow.depth()[i]=1.06+(i*7%13)*.119;
            if(i%5==0)query.depth()[i]=shallow.depth()[i];
        }
        var pool=new RoomRegistration.Pool(query);var links=MetricView.links(query.features(),shallow.features());
        pool.add(shallow,Rigid.ID,null,links);
        require(pool.fit()==null,"unconfirmed single-source horizon");
        pool.add(shallow,Rigid.ID,null,links);
        var fit=pool.fit();
        require(fit!=null&&fit.inliers()==16&&fit.measured()==4&&query.localized()==4,"horizon fit cannot add depth");
        long gone=RoomMemory.key(a.point(4));
        var survey=new RoomSurvey(empty.dots(),Set.of(gone));
        survey.add(a,Rigid.ID,1);survey.add(a,Rigid.ID,1);
        require(survey.draw(empty)==empty,"repeated position");
        survey.add(b,Rigid.ID,1);
        var shown=survey.draw(empty);
        require(shown.stats().cells()==15&&shown.stats().stable()==0&&empty.dots().isEmpty(),"consultation only");
        for(var d:shown.dots())require(d.reconstructed()&&d.weight()==0&&RoomMemory.key(d.point())!=gone,"exclusion");
        System.out.printf("Archives · %d points de consultation · %d rayons indépendants%n",shown.dots().size(),measured.triangulated());
    }
}
