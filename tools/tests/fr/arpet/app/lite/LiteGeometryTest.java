package fr.arpet.app.lite;
import fr.arpet.core.PetController;
import fr.arpet.core.Vec2;
import java.util.Random;
public final class LiteGeometryTest {
    private static void check(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    private static void near(double a,double b){check(Math.abs(a-b)<.00001,"Expected "+b+", got "+a);}
    private static final Vec2 ORIGIN=new Vec2(0,0);
    private static float[] tilt(double radians){
        float s=(float)Math.sin(radians),c=(float)Math.cos(radians);
        return new float[]{1,0,0,0,s,-c,0,c,s};
    }
    public static void main(String[] args){
        float[] v=new float[16];LiteGeometry.view(tilt(0),0,ORIGIN,1.25,v);
        near(v[0],1);near(v[5],1);near(v[10],1);near(v[13],-1.25);
        check(LiteGeometry.groundHit(v,ORIGIN,1.25)==null,"horizontal ray must not intersect");
        LiteGeometry.view(tilt(Math.PI/4),0,ORIGIN,1.25,v);
        Vec2 p=LiteGeometry.groundHit(v,ORIGIN,1.25);check(p!=null,"ground hit");near(p.x(),0);near(p.z(),-1.25);
        near(v[1]*p.x()+v[9]*p.z()+v[13],0);
        check(v[2]*p.x()+v[10]*p.z()+v[14]<0,"intersection behind camera");
        System.out.println("PASS gravity-aligned view and centre ground intersection");
        Vec2 origin=new Vec2(3,4);LiteGeometry.view(tilt(Math.PI/4),0,origin,1.25,v);
        p=LiteGeometry.groundHit(v,origin,1.25);near(p.x(),3);near(p.z(),2.75);
        LiteGeometry.view(tilt(Math.PI/4),90,origin,1.25,v);
        Vec2 turned=LiteGeometry.groundHit(v,origin,1.25);near(turned.x(),p.x());near(turned.z(),p.z());
        near(v[4],(float)Math.cos(Math.PI/4));near(v[1],-1);
        System.out.println("PASS display roll changes view axes but not centre ray or owner");
        var optics=new LiteGeometry.Optics(1280,720,90,.8,.45);
        var crop=LiteGeometry.crop(optics,1080,2400,0);
        near(crop.y(),1);near(crop.x(),.8);near(crop.tanX(),.36);near(crop.tanY(),.8);
        float[] proj=new float[16];LiteGeometry.projection(crop,proj,.04f,30);
        near(proj[0],1/.36);near(proj[5],1/.8);near(proj[11],-1);
        check(LiteGeometry.inView(v,crop,turned,0),"centre hit outside frustum");
        System.out.println("PASS portrait crop and matching 3D projection");
        float[] producer=new float[16];producer[0]=1;producer[5]=-1;
        check(LiteGeometry.producerRotation(producer)==0,"vertical flip mistaken for rotation");
        producer[0]=0;producer[1]=-1;producer[4]=-1;producer[5]=0;
        check(LiteGeometry.producerRotation(producer)==90,"producer rotation detection");
        float[] corrected=LiteGeometry.textureCoordinates(crop,90);
        near(corrected[0],.1);near(corrected[1],0);near(corrected[6],.9);near(corrected[7],1);
        float[] raw=LiteGeometry.textureCoordinates(crop,0);
        near(raw[0],1);near(raw[1],.1);near(raw[6],0);near(raw[7],.9);
        for(float x:raw)check(x>=-.00001&&x<=1.00001,"UV bounds");
        System.out.println("PASS camera producer rotation is not applied twice");
        var world=new LiteWorld(new Random(5));
        check(!world.step(.1,ORIGIN,null,true).visible(),"spawned without ray");
        check(!world.step(.1,ORIGIN,new Vec2(0,-4),true).visible(),"spawned outside preferred range");
        Vec2 hit=new Vec2(0,-1.25);
        var s=world.step(0,ORIGIN,hit,true);check(s.visible(),"valid placement failed");
        check(s.position().equals(hit),"not placed at centre ray");
        var initial=world.snapshot();
        world.step(0,ORIGIN,new Vec2(1,0),true);
        check(world.snapshot().position().equals(initial.position()),"camera rotation relocated pet");
        System.out.println("PASS automatic centre placement once, independent of camera rotations");
        for(int i=0;i<600;i++){
            s=world.step(.1,ORIGIN,null,true);
            check(s.position().distance(ORIGIN)<=2.00001,"stationary radius");
        }
        var before=world.snapshot();var hidden=world.step(.1,ORIGIN,null,false);
        check(!hidden.visible()&&before.position().equals(hidden.position()),"lost sensor frame must freeze");
        near(before.age(),hidden.age());check(world.step(0,ORIGIN,null,true).visible(),"resume");
        world.reset();check(!world.placed(),"reset");check(world.step(0,ORIGIN,hit,true).visible(),"recenter");
        System.out.println("PASS shared autonomous movement, sensor loss and reset");
        var pet=new PetController(new Random(1));check(!pet.spawnAt(ORIGIN,hit,q->false),"unsupported placement");
        check(pet.spawnAt(ORIGIN,hit,q->true),"supported placement");
        check(!pet.spawnAt(ORIGIN,new Vec2(1,0),q->true),"existing pet overwritten");
        System.out.println("PASS explicit shared placement preserves normal spawn constraints");
        System.out.println("Lite V1 contracts: 7 passed");
    }
}
