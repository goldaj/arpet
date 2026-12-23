package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayDeque;

/** Local pedestrian dead reckoning: one bounded stride per accepted step.
 * Rendering interpolates to measured step endpoints, never extrapolates velocity.
 * Thread safe: sensor events on the UI looper, snapshots on the GL thread.
 */
final class StepOdometer {
    static final double DEFAULT_STRIDE=.70;
    static final long MIN_STEP_NS=240_000_000L;
    // Late confirmation may return two pulses together. The old pulse is
    // history, not another stride due at the instant of receipt.
    static final long MAX_DELAY_NS=240_000_000L;
    private static final long BLEND_NS=220_000_000L;
    private Vec2 start=new Vec2(0,0),target=start;
    private record Segment(long time,Vec2 start,Vec2 target){}
    private final ArrayDeque<Segment> history=new ArrayDeque<>();
    private long started,lastStep=-1;
    private int steps;
    private double distance,stride=DEFAULT_STRIDE;

    synchronized void reset(){start=target=new Vec2(0,0);started=0;lastStep=-1;steps=0;distance=0;history.clear();}
    synchronized void stride(double value){if(Double.isFinite(value))stride=Math.max(.35,Math.min(1.05,value));}
    boolean accept(long eventTime,long receivedTime,Vec2 heading){
        return "ok".equals(recordStep(eventTime,receivedTime,heading));
    }
    synchronized String recordStep(long eventTime,long receivedTime,Vec2 heading){
        if(eventTime<0||receivedTime<eventTime)return "clock";
        if(receivedTime-eventTime>MAX_DELAY_NS)return "stale";
        if(lastStep>=0&&eventTime-lastStep<MIN_STEP_NS)return "duplicate";
        if(steps>0&&receivedTime-started<BLEND_NS)return "blending";
        if(heading==null||heading.length()<.5)return "orientation";
        start=position(receivedTime);
        target=start.plus(heading.unit().times(stride));
        started=receivedTime;lastStep=eventTime;steps++;distance+=stride;
        history.addLast(new Segment(started,start,target));
        while(history.size()>1&&(history.size()>40||receivedTime-history.peekFirst().time()>5_000_000_000L))history.removeFirst();
        return "ok";
    }
    synchronized Vec2 position(long now){
        if(history.isEmpty())return target;
        // Camera frames can predate the most recently received step. Never evaluate
        // their position with a future interpolation segment.
        var iterator=history.descendingIterator();
        while(iterator.hasNext()){
            Segment s=iterator.next();
            if(now>=s.time()){
                double t=Math.max(0,Math.min(1,(now-s.time())/(double)BLEND_NS));
                t=t*t*(3-2*t);
                return s.start().plus(s.target().minus(s.start()).times(t));
            }
        }
        return history.peekFirst().start();
    }
    synchronized int steps(){return steps;}
    synchronized double distance(){return distance;}
    synchronized double stride(){return stride;}
    /** Android row-major rotation matrix, same local horizontal frame as LiteGeometry.
     * Rear-camera azimuth is an assumption of walking direction, not a compass heading.
     * Pointing straight down: use portrait top edge projected on the floor.
     */
    static Vec2 heading(float[] r){
        if(r==null||r.length!=9)return null;
        for(float value:r)if(!Float.isFinite(value))return null;
        Vec2 forward=new Vec2(-r[2],r[5]);
        if(forward.length()>=.25)return forward.unit();
        if(r[8]<.7f)return null; // pointing up: no reliable walking azimuth
        Vec2 top=new Vec2(r[1],-r[4]);
        return top.length()>=.25?top.unit():null;
    }
}
