package fr.arpet.app.lite;
import java.nio.ByteBuffer;
public final class SceneLightingTest {
    public static void main(String[] args){
        byte[] image=new byte[128*192];
        for(int i=0;i<image.length;i++)image[i]=(byte)(i%128<64?60:190);
        ByteBuffer uv=ByteBuffer.allocate(320*241);
        for(int i=0;i<uv.capacity();i+=2){uv.put(i,(byte)119);uv.put(i+1,(byte)151);}
        var u=uv.duplicate();
        var v=uv.duplicate();v.position(1);
        var colors=SceneLighting.sample(image,128,u,320,2,v,320,2,320,240);
        if(u.position()!=0||v.position()!=1||colors.colors()!=48||colors.blue()>=0
                ||colors.warmth()<=0||Math.abs(colors.side()-.2)>.001)throw new AssertionError("Décalage UV ou teinte");
        var light=new SceneLighting();
        long t=0;
        var view=MotionFixture.orientation(0,.57,.10);
        for(int i=0;i<160;i++)light.observe(t+=33_000_000L,255,colors,view);
        if(light.red()>1.1||light.red()<1.07||light.blue()>=1||light.keyX()<=-.4
                ||light.intensity()>1.201||light.intensity()<1.19)throw new AssertionError("Adaptation sur scène chaude");
        double last=light.intensity();
        light.observe(t-1,0,colors,view);light.observe(t+1,Double.NaN,colors,view);
        if(last!=light.intensity())throw new AssertionError("Date ou mesure invalide");
        var missing=SceneLighting.sample(image,128,ByteBuffer.allocate(17),320,2,ByteBuffer.allocate(17),320,2,320,240);
        if(missing.colors()!=0)throw new AssertionError("Tampon incomplet");
        light.observe(t+33_000_000L,10,missing,view);
        if(Math.abs(last-light.intensity())>.025)throw new AssertionError("Transition brutale");
        light.reset();
        if(light.intensity()!=1||light.red()!=1||light.blue()!=1)throw new AssertionError("Teinte persistante");
        var straight=MotionFixture.orientation(0,0,0);
        var crop=new LiteGeometry.Crop(1,1,.50,.75,0);
        double dark=0;
        for(double x:new double[]{-.7,.7}){
            light.focus(straight,crop,new fr.arpet.core.Vec2(x,-2),0);
            for(int i=0;i<100;i++)light.observe(t+=33_000_000L,125,colors,straight);
            if(x<0)dark=light.ambient();
            else if(light.ambient()-dark<.33||light.contrast()<.70)throw new AssertionError("Éclairage local");
        }
        light.focus(straight,crop,new fr.arpet.core.Vec2(.7,1),0);
        for(int i=0;i<130;i++)light.observe(t+=33_000_000L,125,colors,straight);
        if(Math.abs(light.ambient()-125./225)>.025)throw new AssertionError("Appui derrière le téléphone");
        var pet=new fr.arpet.core.PetController(new java.util.Random(6));
        pet.setMovementEnabled(false);
        pet.placeFixed(new fr.arpet.core.Vec2(0,-1),new fr.arpet.core.Vec2(0,0),p->true);
        int blinks=0;boolean shut=false;double peak=0,asym=0;
        for(int i=0;i<3600;i++){
            var s=pet.tick(1./60,new fr.arpet.core.Vec2(0,0),p->true);
            var p=s.pose();
            if(p.eyeOpen()<.1&&!shut)blinks++;
            shut=p.eyeOpen()<.1;
            asym=Math.max(asym,Math.abs(p.eyelid(s.age(),-1)-p.eyelid(s.age(),1)));
            peak=Math.max(peak,Math.abs(1-p.verticalScale()));
            if(p.elevation()!=0||s.heading()!=0||s.position().z()!=-1)throw new AssertionError("Ancre");
        }
        if(blinks<10||blinks>22||asym<.04||peak<.015||peak>.045)throw new AssertionError("Expression");
        System.out.println("Lumière · UV entrelacés, exposition, horloge et reprise vérifiés");
    }
}
