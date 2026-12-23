package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Snapshot produced by GL. The camera can continue registering intermediate
 * exposures while the GPU renders fur or the system captures the screen.
 * The callback reads only synchronised histories. It cannot change a pose,
 * a reference or the placement. Unknown camera clocks use the GL path. */
record EarlyFrame(DirectWorker worker,long generation,LitePoseSource sensors,
                  ExposureHistory history,LiteGeometry.Crop crop,int rotation,double height,
                  double yaw,long configured,int width,int rows) {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);

    boolean offer(long stamp,byte[] grey,long now){
        if(stamp<=0||stamp>now||now-stamp>CaptureTiming.MAX_IMAGE_AGE||
                now<configured||now-configured>450*MS||grey==null||grey.length!=width*rows||
                !worker.pending(stamp,generation))return false;
        var exposure=history.lookup(stamp);
        if(exposure==null||exposure.start()!=stamp)return false;
        long time=stamp+exposure.midpointOffset();
        if(time>now||time<=0)return false;
        var pose=sensors.sampleAt(time,now);
        // A missing second orientation sample is common on fast devices.
        // Wait for the next Y plane or the matching GL preview in that case.
        if(pose==null||pose.timestampNanos()!=time)return false;
        var view=new float[16];
        LiteGeometry.view(FloorGuide.orient(pose.deviceToEnu(),yaw),rotation,ZERO,height,view);
        var frame=new GroundFlow.Frame(width,rows,grey,view,crop,height,time,pose.owner());
        return worker.offer(frame,stamp,generation,true);
    }
}
