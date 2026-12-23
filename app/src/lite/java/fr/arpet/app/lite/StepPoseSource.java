package fr.arpet.app.lite;

import android.Manifest;
import fr.arpet.app.SessionLog;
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

/** Foreground motion sensors. Metrics go only to this launch's local journal. */
final class StepPoseSource implements LitePoseSource,SensorEventListener {
    private enum Source {
        HARDWARE("Détecteur de pas"), ACCELEROMETER("Accéléromètre"), NONE("Orientation seule");
        final String label;Source(String label){this.label=label;}
    }
    private final Context context;
    private VerticalMotion vertical;
    private HorizontalMotion horizontal;
    private RestEvidence rest;
    void motion(VerticalMotion v,HorizontalMotion h,RestEvidence r){rest=r;vertical=v;horizontal=h;}
    private final SensorManager sensors;
    private final OrientationPoseSource orientation;
    private final StepOdometer odometer=new StepOdometer();
    private final StepConfirmation confirmation=new StepConfirmation(odometer,this::headingAt,this::resolved);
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
    void stride(double metres){odometer.stride(metres);SessionLog.event("lite.stride","metres",metres);}
    @Override public boolean start(){
        stop();
        if(!orientation.start())return false;
        active=true;refreshStepSensor();
        SessionLog.event("lite.sensors","hardware",hardwareAvailable(),"allowed",hardwareAllowed(),
            "steps",source,"accelerometer",motionSensor!=null);return true;
    }
    /** Called after permission changes. Preserve accumulated steps, do not double count sources. */
    void refreshStepSensor(){
        if(!active||sensors==null)return;
        confirmation.reset(SystemClock.elapsedRealtimeNanos());
        sensors.unregisterListener(this);selected=null;motionSensor=null;source=Source.NONE;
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
        confirmation.reset(SystemClock.elapsedRealtimeNanos());
        if(vertical!=null)vertical.clearSamples();
        if(horizontal!=null)horizontal.clearSamples();
        selected=null;motionSensor=null;source=Source.NONE;orientation.stop();
    }
    @Override public void onSensorChanged(SensorEvent event){
        if(!active)return;
        long now=SystemClock.elapsedRealtimeNanos();
        if(event.sensor==motionSensor&&event.values.length>=3){
            double x=event.values[0],y=event.values[1],z=event.values[2];
            if(rest!=null)rest.sample(event.timestamp,x,y,z);
            double magnitude=Math.sqrt(x*x+y*y+z*z);
            var basis=orientation.at(event.timestamp);
            double up=Double.NaN,east=Double.NaN,south=Double.NaN;
            if(basis!=null&&vertical!=null){
                float[] r=basis.deviceToEnu();
                up=x*r[6]+y*r[7]+z*r[8];
                vertical.sample(event.timestamp,up);
                east=x*r[0]+y*r[1]+z*r[2];
                south=-(x*r[3]+y*r[4]+z*r[5]);
                horizontal.sample(event.timestamp,east,south);
            }
            SessionLog.event("lite.accel","sensorNs",event.timestamp,"accuracy",event.accuracy,
                "xyz",event.values,"magnitude",magnitude,"verticalMs2",up,"eastMs2",east,"southMs2",south,"source",source,"receivedNs",now);
            confirmation.acceleration(event.timestamp,now,magnitude,source==Source.HARDWARE);
            return;
        }
        if(event.sensor==selected&&source==Source.HARDWARE&&event.values.length>0&&event.values[0]>0){
            confirmation.hardware(event.timestamp,now);
        }
    }
    private Vec2 headingAt(long eventTime){
        Estimate at=orientation.at(eventTime);
        return at==null?null:StepOdometer.heading(at.deviceToEnu());
    }
    private void resolved(StepConfirmation.Decision step){
        if(!step.accepted())ignoredSteps++;
        SessionLog.event("lite.step","source",source,"sensorNs",step.sensor(),"receivedNs",step.received(),
            "delayNs",step.received()-step.sensor(),"effectiveNs",step.effective(),"resolvedNs",step.resolved(),
            "motion",step.motion(),"trigger",step.trigger(),"heading",step.heading(),
            "accepted",step.accepted(),"reason",step.reason());
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
    @Override public Estimate sample(long now){
        Estimate r=orientation.sample(now);
        return r==null?null:new Estimate(r.deviceToEnu(),odometer.position(now),r.timestampNanos());
    }
    @Override public Estimate sampleAt(long frameNanos,long nowNanos){
        Estimate r=orientation.at(frameNanos);
        if(r==null||nowNanos-frameNanos>CaptureTiming.MAX_IMAGE_AGE||frameNanos>nowNanos)return null;
        return new Estimate(r.deviceToEnu(),odometer.position(frameNanos),r.timestampNanos());
    }
    @Override public MotionStatus motionStatus(){
        return new MotionStatus(source.label,odometer.steps(),odometer.distance(),ignoredSteps);
    }
}
