package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.List;

public final class SupportedViewTest {
    private static final long MS=1_000_000L;
    private static final GroundFlow.Frame IMAGE=DepthSweepTest.view(4,0).image();
    private static final Vec2 POST=new Vec2(0,-.6);
    private static final SceneTracks.Line LEG=new SceneTracks.Line(0,1,6,6,.45,
        new double[]{0,.08,-.6,.02,.68,-.58});
    private static final AnchoredPose.Pose STILL=pose(0);

    private static void check(boolean value,String what){if(!value)throw new AssertionError(what);}
    private static AnchoredPose.Pose pose(double x){return new AnchoredPose.Pose(new Vec2(x,0),1.37);}
    private static GroundFlow.Frame frame(long t,int brightness,int cover,double yaw,double smear){
        byte[] grey=IMAGE.grey().clone();
        for(int i=0;i<grey.length;i++){
            int v=(grey[i]&255)+brightness;
            grey[i]=(byte)(i%IMAGE.width()<cover?124:Math.min(255,Math.max(0,v)));
        }
        return new GroundFlow.Frame(IMAGE.width(),IMAGE.height(),grey,MotionFixture.orientation(yaw,.50,0),
            IMAGE.crop(),1.37,t*MS,STILL.horizontal(),smear);
    }
    private static GroundFlow.Frame still(long t){return frame(t,0,0,0,0);}
    private static RoomMap map(){
        var m=new RoomMap(new ObstacleMemory());
        m.measured(still(800),pose(-.12),List.of(LEG));
        m.measured(still(1000),STILL,List.of(LEG));
        check(m.confirmed()==1&&!m.canOccupy(POST),"initial post");
        return m;
    }
    public static void main(String[] args){
        var m=map();
        check(!m.supported(still(1000),STILL,true),"duplicate");
        check(!m.supported(still(1100),STILL,false),"motion without visible change");
        check(!m.supported(still(1150),pose(.07),true),"moved lens");
        check(!m.supported(frame(1200,0,0,.06,0),STILL,true),"rotated lens");
        check(!m.supported(frame(1300,0,0,0,34),STILL,true),"blur");
        check(!m.supported(frame(1350,54,0,0,0),STILL,true),"light discontinuity");
        for(int s=2;s<=15;s++){
            var f=frame(s*1000,s%2==0?13:-5,12,0,0);
            check(m.supported(f,STILL,true),"modest exposure or partial cover "+s);
            m.expire(f.time());
            check(!m.canOccupy(POST)&&m.confirmed()==1&&m.added()==1,"vanishing obstacle "+s);
        }
        check(m.supported(still(16000),STILL,true),"view");
        m.expire(16000*MS);
        check(m.expired()==1&&m.canOccupy(POST),"same frame must never refresh a post");
        m=map();
        for(int s=2;s<=4;s++){
            var f=frame(s*1000,0,82,0,0);
            check(!m.supported(f,STILL,true),"changed room");
            m.expire(f.time());
        }
        check(m.canOccupy(POST)&&!m.supported(still(4100),STILL,true),"gap invalidation");
        m=map();m.clear();
        check(!m.supported(still(1100),STILL,true),"world reset");
        var flat=frame(2000,0,128,0,0);
        m.measured(flat,STILL,List.of(LEG));
        check(!m.supported(frame(2100,0,128,0,0),STILL,true),"untextured");
        m.measured(still(2500),STILL,List.of(LEG));
        check(m.supported(still(2700),STILL,true)&&m.confirmed()==0,"single view promoted a post");

        var atlas=new SurfaceAtlas();
        for(int i=0;i<3;i++)SurfaceAtlasTest.table(atlas,i,.81,true,false);
        var ref=SurfaceAtlasTest.table(atlas,3,.81,true,false);
        check(!ref.cloud().isEmpty()&&ref.shelter(ref.shelves().get(0)),"mapped table");
        var saved=ref;
        for(int i=1;i<=26;i++){
            var camera=SceneTriangulation.Camera.from(still(ref.time()/MS+1000*i),STILL);
            saved=atlas.hold(camera);
            if(i<=13)check(saved.cloud().equals(ref.cloud())&&saved.shelter(saved.shelves().get(0)),
                "hold changed surface measurements");
            if(i>=15)check(saved.floor().isEmpty(),"old floor");
        }
        check(saved.cloud().isEmpty()&&saved.shelves().isEmpty(),"old furniture");
        System.out.println("Stationary view retained verified geometry beyond 2 s, no new evidence, timed out");
    }
}
