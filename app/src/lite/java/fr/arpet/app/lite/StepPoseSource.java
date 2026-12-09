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
        sensors.unregisterListener(this);selected=null;source=Source.NONE;fallback.reset();
        if(hardwareAllowed()&&register(Sensor.TYPE_STEP_DETECTOR)){source=Source.HARDWARE;return;}
        if(register(Sensor.TYPE_ACCELEROMETER))source=Source.ACCELEROMETER;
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
        selected=null;source=Source.NONE;orientation.stop();fallback.reset();odometer.reset();
    }
    @Override public void onSensorChanged(SensorEvent event){
        if(!active||event.sensor!=selected)return;
        long now=SystemClock.elapsedRealtimeNanos();
        if(source==Source.HARDWARE&&event.values.length>0&&event.values[0]>0){
            addStep(event.timestamp,now);
        }else if(source==Source.ACCELEROMETER&&event.values.length>=3){
            double x=event.values[0],y=event.values[1],z=event.values[2];
            for(long timestamp:fallback.accept(event.timestamp,Math.sqrt(x*x+y*y+z*z)))addStep(timestamp,now);
        }
    }
    private void addStep(long eventTime,long now){
        Estimate at=orientation.at(eventTime);
        if(at==null)return;
        Vec2 heading=StepOdometer.heading(at.deviceToEnu());
        odometer.accept(eventTime,now,heading);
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
    @Override public MotionStatus motionStatus(){
        return new MotionStatus(source.label,odometer.steps(),odometer.distance());
    }
}
