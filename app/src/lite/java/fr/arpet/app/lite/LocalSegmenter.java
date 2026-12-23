package fr.arpet.app.lite;

import android.content.res.AssetManager;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import org.tensorflow.lite.Interpreter;

/** One interpreter per foreground worker. This class never opens a network connection. */
final class LocalSegmenter implements MaskWorker.Engine {
    private static final int N=SceneObjects.SIZE;
    private final Interpreter engine;
    private final float[] pixels=new float[3*N*N];
    private final float[] row=new float[N*SceneObjects.CLASSES];
    private long prepareNs,runNs,decodeNs;
    @Override public long prepareNs(){return prepareNs;}
    @Override public long runNs(){return runNs;}
    @Override public long decodeNs(){return decodeNs;}
    private float[] colors;
    private final ByteBuffer input=buffer(3*N*N*4),output=buffer(SceneObjects.CLASSES*N*N*4);
    private static ByteBuffer buffer(int n){return ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder());}
    LocalSegmenter(AssetManager assets) throws IOException {
        ByteBuffer model=buffer(2780176);
        try(var stream=assets.open("scene.tflite",AssetManager.ACCESS_STREAMING)){
            byte[] b=new byte[32768];
            for(int n;(n=stream.read(b))>0;)model.put(b,0,n);
            if(model.hasRemaining())throw new IOException("Incomplete scene model");
        }
        model.rewind();
        engine=new Interpreter(model,new Interpreter.Options().setNumThreads(1).setUseXNNPACK(true));
        if(!Arrays.equals(engine.getInputTensor(0).shape(),new int[]{1,N,N,3})
                ||!Arrays.equals(engine.getOutputTensor(0).shape(),new int[]{1,N,N,SceneObjects.CLASSES})){
            close();throw new IOException("Unexpected scene model");
        }
    }
    @Override public SceneObjects.Mask detect(GroundFlow.Frame frame){
        long start=android.os.SystemClock.elapsedRealtimeNanos();
        var layout=SceneObjects.Layout.from(frame);
        input.clear();output.clear();
        int samples=3*frame.width()*frame.height();
        if(colors==null||colors.length<samples)colors=new float[samples];
        layout.encode(frame,input.asFloatBuffer(),colors,pixels);
        long ready=android.os.SystemClock.elapsedRealtimeNanos();
        engine.run(input,output);
        long done=android.os.SystemClock.elapsedRealtimeNanos();
        output.rewind();
        var result=layout.decode(output.asFloatBuffer(),row);
        prepareNs=ready-start;
        runNs=done-ready;
        decodeNs=android.os.SystemClock.elapsedRealtimeNanos()-done;
        return result;
    }
    @Override public void close(){engine.close();}
}
