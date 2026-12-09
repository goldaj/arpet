package fr.arpet.app.lite;

import android.content.Context;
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
            Estimate best=null;long gap=Long.MAX_VALUE;
            for(Estimate e:history){
                long d=Math.abs(e.timestampNanos()-timestamp);
                if(d<gap){gap=d;best=e;}
            }
            return gap<=250_000_000L?best:null;
        }
    }
    @Override public Estimate sample(long now){
        Estimate e=latest;
        return e!=null && now>=e.timestampNanos() && now-e.timestampNanos()<1_000_000_000L?e:null;
    }
}
