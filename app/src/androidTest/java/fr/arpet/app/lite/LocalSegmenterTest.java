package fr.arpet.app.lite;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;
import androidx.test.platform.app.InstrumentationRegistry;
import fr.arpet.core.Vec2;
import java.io.IOException;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public final class LocalSegmenterTest {
    @Test public void actualPackagedInterpreter() throws IOException {
        var instr=InstrumentationRegistry.getInstrumentation();
        try(var engine=new LocalSegmenter(instr.getTargetContext().getAssets())){
            var mask=engine.detect(frame(null));
            assertEquals(0,mask.objects().size());
        }
    }

    @Test public void referencePhotos() throws IOException {
        var instr=InstrumentationRegistry.getInstrumentation();
        var assets=instr.getContext().getAssets();
        assumeTrue("Fournir sceneFixtures",java.util.Arrays.asList(assets.list("")).contains("astronaut.png"));
        try(var engine=new LocalSegmenter(instr.getTargetContext().getAssets())){
            for(String file:new String[]{"astronaut","chelsea","camera"}){
                try(var in=assets.open(file+".png")){
                    var image=BitmapFactory.decodeStream(in);
                    GroundFlow.Frame f=frame(image);
                    image.recycle();
                    long start=System.nanoTime();
                    var mask=engine.detect(f);
                    int label=file.equals("chelsea")?8:SceneObjects.PERSON;
                    int pixels=mask.count(label);
                    Log.i("ARPet-test",file+" "+pixels+"/"+f.grey().length+" "+(System.nanoTime()-start)/1000000+" ms");
                    assertTrue(file+" "+pixels,pixels>f.grey().length/12);
                    if(label==8)assertTrue(mask.count(SceneObjects.PERSON)<pixels/3);
                }
            }
        }
    }

    // Same 128x192 bottom-up crop and interleaved CbCr path as a camera frame.
    private GroundFlow.Frame frame(Bitmap image){
        int w=128,h=192;
        byte[] y=new byte[w*h],uv=new byte[w*h/8];
        if(image!=null)for(int j=0;j<h;j++)for(int i=0;i<w;i++){
            int x=image.getWidth()/2+(i-w/2)*image.getHeight()/h;
            int rgb=image.getPixel(x,(h-j-1)*image.getHeight()/h);
            int r=(rgb>>16)&255,g=(rgb>>8)&255,b=rgb&255;
            y[j*w+i]=(byte)((77*r+150*g+29*b)>>8);
            int k=2*((j>>2)*(w/4)+(i>>2));
            if(i%4==2&&j%4==2){
                uv[k]=(byte)(128+((-43*r-85*g+128*b)>>8));
                uv[k+1]=(byte)(128+((128*r-107*g-21*b)>>8));
            }
        }else java.util.Arrays.fill(uv,(byte)128);
        return new GroundFlow.Frame(w,h,y,new float[16],new LiteGeometry.Crop(1,1,.4,.6,0),
            1.4,1,new Vec2(0,0),0,uv);
    }
}
