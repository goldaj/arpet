package fr.arpet.app;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

/** One file per foreground session. A dashboard round trip, a system consent
 * prompt or a window recreation does not end a test. */
public final class PetApplication extends Application implements Application.ActivityLifecycleCallbacks {
    private int started;
    @Override public void onCreate(){
        super.onCreate();
        registerActivityLifecycleCallbacks(this);
    }
    private void activity(Activity a,String what){SessionLog.event(what,"activity",a.getClass().getSimpleName());}
    @Override public void onActivityCreated(Activity a,Bundle state){
        SessionLog.start(this);activity(a,"app.create");
    }
    @Override public void onActivityStarted(Activity a){
        started++;
        SessionLog.start(this);activity(a,"app.start");
    }
    @Override public void onActivityResumed(Activity a){activity(a,"app.resume");}
    @Override public void onActivityPaused(Activity a){activity(a,"app.pause");}
    @Override public void onActivityStopped(Activity a){
        activity(a,"app.stop");
        if(--started==0&&!a.isChangingConfigurations()&&!ScreenRecording.requesting())SessionLog.finish();
    }
    @Override public void onActivityDestroyed(Activity a){activity(a,"app.destroy");}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle state){}
}
