package fr.arpet.app;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/** One file per foreground session. A dashboard round trip, a system consent
 * prompt or a window recreation does not end a test. */
public final class PetApplication extends Application implements Application.ActivityLifecycleCallbacks {
    private int started;
    // The system file chooser covers the whole application. Do not
    // split a capture and the result of its export into two sessions.
    // No camera or sensor stays active while the app is covered.
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable closePickerSession=()->{if(started==0)SessionLog.finish();};
    @Override public void onCreate(){
        super.onCreate();
        registerActivityLifecycleCallbacks(this);
    }
    private void activity(Activity a,String what){SessionLog.event(what,"activity",a.getClass().getSimpleName());}
    @Override public void onActivityCreated(Activity a,Bundle state){
        SessionLog.start(this);activity(a,"app.create");
    }
    @Override public void onActivityStarted(Activity a){
        main.removeCallbacks(closePickerSession);
        started++;
        SessionLog.start(this);activity(a,"app.start");
    }
    @Override public void onActivityResumed(Activity a){
        activity(a,"app.resume");
        GardenStore.camera(this,!(a instanceof DashboardActivity));
    }
    @Override public void onActivityPaused(Activity a){
        activity(a,"app.pause");GardenStore.camera(this,false);
    }
    @Override public void onActivityStopped(Activity a){
        activity(a,"app.stop");
        if(--started==0&&!a.isChangingConfigurations()&&!ScreenRecording.requesting()){
            if(ScreenRecording.selectingDestination(a))main.postDelayed(closePickerSession,120_000L);
            else SessionLog.finish();
        }
    }
    @Override public void onActivityDestroyed(Activity a){activity(a,"app.destroy");}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle state){}
}
