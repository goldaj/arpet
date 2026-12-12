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
        System.out.println("Lumière · UV entrelacés, exposition, horloge et reprise vérifiés");
    }
}
