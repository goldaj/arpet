package fr.arpet.app.lite;

import android.content.Context;
import fr.arpet.app.SessionLog;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import fr.arpet.core.Vec2;
import java.util.ArrayDeque;

/** Android's fused rotation vector. Deliberately never integrates acceleration into position. */
final class OrientationPoseSource implements LitePoseSource,SensorEventListener {
    private static final Vec2 FIXED_OWNER=new Vec2(0,0);
    private final SensorManager sensors;
    private volatile Estimate latest;
    private final ArrayDeque<Estimate> history=new ArrayDeque<>();
    private boolean active;
    private Sensor selected;
    OrientationPoseSource(Context context){sensors=(SensorManager)context.getSystemService(Context.SENSOR_SERVICE);}
    @Override public boolean start(){
        stop();
        if(sensors==null)return false;
        for(int type:new int[]{Sensor.TYPE_GAME_ROTATION_VECTOR,Sensor.TYPE_ROTATION_VECTOR}){
            Sensor sensor=sensors.getDefaultSensor(type);
            if(sensor!=null && sensors.registerListener(this,sensor,SensorManager.SENSOR_DELAY_GAME,new Handler(Looper.getMainLooper()))){
                selected=sensor;active=true;return true;
            }
        }
        return false;
    }
    @Override public void stop(){active=false;latest=null;selected=null;synchronized(history){history.clear();}if(sensors!=null)sensors.unregisterListener(this);}
    @Override public void onSensorChanged(SensorEvent event){
        if(!active||event.sensor!=selected)return;
        float[] r=new float[9];SensorManager.getRotationMatrixFromVector(r,event.values);
        for(float v:r)if(!Float.isFinite(v))return;
        Estimate e=new Estimate(r,FIXED_OWNER,event.timestamp);
        SessionLog.event("lite.rotation","sensorNs",event.timestamp,"accuracy",event.accuracy,
            "sensorType",event.sensor.getType(),"rotation",event.values,"deviceToEnu",r);
        latest=e;
        synchronized(history){
            history.addLast(e);
            while(!history.isEmpty()&&event.timestamp-history.peekFirst().timestampNanos()>3_000_000_000L)history.removeFirst();
        }
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
    /** Match delayed hardware step events to the orientation at the time of the step. */
    Estimate at(long timestamp){
        synchronized(history){
            Estimate before=null,after=null;
            for(Estimate e:history){
                if(e.timestampNanos()<=timestamp)before=e;
                if(e.timestampNanos()>=timestamp){after=e;break;}
            }
            long left=before==null?Long.MAX_VALUE:timestamp-before.timestampNanos();
            long right=after==null?Long.MAX_VALUE:after.timestampNanos()-timestamp;
            if(Math.min(left,right)>CaptureTiming.MAX_ORIENTATION_GAP)return null;
            if(left==0||right==0||Math.max(left,right)>CaptureTiming.MAX_ORIENTATION_GAP)
                return left<=right?before:after;
            float[] r=CaptureTiming.interpolate(before.deviceToEnu(),after.deviceToEnu(),left/(double)(left+right));
            return r==null?null:new Estimate(r,FIXED_OWNER,timestamp);
        }
    }
    @Override public Estimate sample(long now){
        Estimate e=latest;
        return e!=null && now>=e.timestampNanos() && now-e.timestampNanos()<200_000_000L?e:null;
    }
}
