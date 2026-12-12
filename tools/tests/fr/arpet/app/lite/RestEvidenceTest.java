package fr.arpet.app.lite;
import fr.arpet.core.Vec2;

public final class RestEvidenceTest {
    private static final long MS=1_000_000L;
    private static final float[] R={1,0,0,0,1,0,0,0,1};
    private static long at(int i){return (1250+20L*i)*MS;}
    private static void require(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        RestEvidence sensor=new RestEvidence();
        for(int i=0;i<30;i++)require(!sensor.update(at(i),R,0,true));
        sensor.reset();
        LivePoseFusion f=new LivePoseFusion();
        f.reset(1.47);
        var zero=new Vec2(0,0);
        for(int i=0;i<430;i++){
            sensor.sample(at(i),.012*Math.cos(i),.012*Math.sin(i),9.78+.03*Math.sin(i*.22));
            boolean supported=sensor.update(at(i),R,0,true);
            if(i<23)require(!supported);
            if(i>=30){
                require(supported);
                if(i==32)require(f.observe(new AnchoredPose.Pose(new Vec2(.12,0),1.32),zero,at(i)-MS,at(i),17));
                var camera=f.supported(zero,at(i),at(i));
                require(camera.horizontal().equals(zero)&&camera.height()==1.47);
            }
        }
        require(sensor.resting());
        for(int i=430;i<=464;i++)sensor.sample(at(i),0,0,9.81);
        require(sensor.update(at(464),R,0,true));
        sensor.sample(at(465),.52,0,9.81);
        require(!sensor.update(at(465),R,0,true));
        require(!sensor.update(at(466),R,0,false));
        require(!sensor.update(at(650),R,0,true));
        for(int i=0;i<80;i++){
            sensor.sample(at(651+i),0,0,9.8);
            sensor.update(at(651+i),R,0,true);
        }
        require(sensor.resting());
        require(!sensor.update(at(731),R,1,true));
        sensor.reset();
        for(int i=0;i<70;i++){
            sensor.sample(at(i),0,0,9.81);
            sensor.update(at(i),R,0,true);
        }
        require(sensor.resting());
        float[] turned={.99995f,.010f,0,-.010f,.99995f,0,0,0,1};
        require(!sensor.update(at(70),turned,0,true));
        for(int i=71;i<120;i++){
            sensor.sample(at(i),0,0,9.81);
            sensor.update(at(i),turned,0,true);
        }
        require(sensor.resting());
        for(int i=120;i<123;i++){
            sensor.sample(at(i),0,0,9.81);
            sensor.optical(new DirectFloor.Delta(at(i-1),at(i),new Vec2(.0006,0),1,260,14,.97,.45,.08));
            sensor.update(at(i),turned,0,true);
        }
        require(!sensor.resting());
        sensor.reset();
        for(int i=0;i<200;i++){
            sensor.sample(at(i),.15*Math.sin(i*.19),0,9.81);
            require(!sensor.update(at(i),R,0,true));
        }
        System.out.println("PASS support, moving scene, step, gentle travel, pan and sensor loss");
    }
}
