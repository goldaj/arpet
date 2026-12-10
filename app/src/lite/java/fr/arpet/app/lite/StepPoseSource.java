package fr.arpet.app.lite;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import fr.arpet.core.Vec2;

/** V2 pose backend. Sensor events are local, foreground-only and never stored or transmitted. */
final class StepPoseSource implements LitePoseSource,SensorEventListener {
    private enum Source {
        HARDWARE("Détecteur de pas"), ACCELEROMETER("Accéléromètre"), NONE("Orientation seule");
        final String label;Source(String label){this.label=label;}
    }
    private final Context context;
    private final SensorManager sensors;
    private final OrientationPoseSource orientation;
    private final StepOdometer odometer=new StepOdometer();
    private final StepPulseDetector fallback=new StepPulseDetector();
    private final MotionEvidence motion=new MotionEvidence();
    private final HardwareStepGate gate=new HardwareStepGate();
    private Sensor motionSensor;
    private volatile int ignoredSteps;
    private Sensor selected;
    private boolean active;
    private volatile Source source=Source.NONE;
    StepPoseSource(Context context){
        this.context=context;
        sensors=(SensorManager)context.getSystemService(Context.SENSOR_SERVICE);
        orientation=new OrientationPoseSource(context);
    }
    boolean hardwareAvailable(){return sensors!=null&&sensors.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)!=null;}
    boolean hardwareAllowed(){return Build.VERSION.SDK_INT<29||
        context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)==PackageManager.PERMISSION_GRANTED;}
    void stride(double metres){odometer.stride(metres);}
    @Override public boolean start(){
        stop();
        if(!orientation.start())return false;
        active=true;refreshStepSensor();return true;
    }
    /** Called after permission changes. Preserve accumulated steps, do not double count sources. */
    void refreshStepSensor(){
        if(!active||sensors==null)return;
        sensors.unregisterListener(this);selected=null;motionSensor=null;source=Source.NONE;fallback.reset();motion.reset();gate.reset();
        if(hardwareAllowed()&&register(Sensor.TYPE_STEP_DETECTOR)){
            source=Source.HARDWARE;
            Sensor accel=sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if(accel!=null){
                try{if(sensors.registerListener(this,accel,SensorManager.SENSOR_DELAY_GAME,new Handler(Looper.getMainLooper())))motionSensor=accel;}
                catch(SecurityException ignored){/* unavailable evidence; cadence gate still applies */}
            }
            return;
        }
        if(register(Sensor.TYPE_ACCELEROMETER)){source=Source.ACCELEROMETER;motionSensor=selected;}
    }
    private boolean register(int type){
        Sensor candidate=sensors.getDefaultSensor(type);
        if(candidate==null)return false;
        try{
            if(sensors.registerListener(this,candidate,SensorManager.SENSOR_DELAY_GAME,new Handler(Looper.getMainLooper()))){
                selected=candidate;return true;
            }
        }catch(SecurityException ignored){/* optional step permission refused; use fallback */}
        return false;
    }
    @Override public void stop(){
        active=false;if(sensors!=null)sensors.unregisterListener(this);
        selected=null;motionSensor=null;source=Source.NONE;orientation.stop();fallback.reset();odometer.reset();motion.reset();gate.reset();ignoredSteps=0;
    }
    @Override public void onSensorChanged(SensorEvent event){
        if(!active)return;
        long now=SystemClock.elapsedRealtimeNanos();
        if(event.sensor==motionSensor&&event.values.length>=3){
            double x=event.values[0],y=event.values[1],z=event.values[2];
            double magnitude=Math.sqrt(x*x+y*y+z*z);
            motion.observe(event.timestamp,magnitude);
            if(source==Source.ACCELEROMETER&&event.sensor==selected)
                for(long timestamp:fallback.accept(event.timestamp,magnitude))addStep(timestamp,now);
            return;
        }
        if(event.sensor==selected&&source==Source.HARDWARE&&event.values.length>0&&event.values[0]>0){
            if(gate.accept(event.timestamp,motion.at(event.timestamp)))addStep(event.timestamp,now);
            else ignoredSteps++;
        }
    }
    private void addStep(long eventTime,long now){
        Estimate at=orientation.at(eventTime);
        if(at==null){ignoredSteps++;return;}
        Vec2 heading=StepOdometer.heading(at.deviceToEnu());
        if(!odometer.accept(eventTime,now,heading))ignoredSteps++;
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
    @Override public Estimate sample(long now){
        Estimate r=orientation.sample(now);
        return r==null?null:new Estimate(r.deviceToEnu(),odometer.position(now),r.timestampNanos());
    }
    @Override public Estimate sampleAt(long frameNanos,long nowNanos){
        Estimate r=orientation.at(frameNanos);
        if(r==null||nowNanos-frameNanos>350_000_000L||frameNanos>nowNanos)return sample(nowNanos);
        return new Estimate(r.deviceToEnu(),odometer.position(frameNanos),r.timestampNanos());
    }
    @Override public boolean motionUnconfirmedAt(long timestamp){return motion.at(timestamp)!=MotionEvidence.State.MOVING;}
    @Override public MotionStatus motionStatus(){
        return new MotionStatus(source.label,odometer.steps(),odometer.distance(),ignoredSteps);
    }
}
