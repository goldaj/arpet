package fr.arpet.app;

import android.content.Context;
import android.os.SystemClock;
import android.provider.Settings;
import fr.arpet.core.Garden;
import java.util.Calendar;
import java.util.TimeZone;

/** Small, private checkpoint. Called on visits, home-screen widget updates
 * and camera transitions. The widget alone never creates a session log. */
final class GardenStore {
    private static boolean awayFromGarden;
    private GardenStore(){}
    static synchronized void camera(Context context,boolean active){
        if(awayFromGarden==active)return;
        visit(context);
        awayFromGarden=active;
        GardenWidget.refresh(context);
    }
    static boolean inScene(){return awayFromGarden;}
    static int hour(){return Calendar.getInstance().get(Calendar.HOUR_OF_DAY);}
    static synchronized Garden visit(Context context){
        var prefs=context.getSharedPreferences("garden",Context.MODE_PRIVATE);
        var previous=new Garden(prefs.getLong("wall",0),prefs.getLong("elapsed",0),prefs.getInt("boot",-1),
            prefs.getLong("remainder",0),prefs.getInt("moments",0),prefs.getInt("flowers",0),
            prefs.getInt("walks",0),prefs.getInt("naps",0),prefs.getInt("recent",0));
        long now=System.currentTimeMillis();
        int boot;
        try{boot=Settings.Global.getInt(context.getContentResolver(),Settings.Global.BOOT_COUNT,-1);}
        catch(SecurityException ignored){boot=-1;}
        var current=previous.advance(now,SystemClock.elapsedRealtime(),boot,TimeZone.getDefault().getOffset(now),
            BondStore.load(context),awayFromGarden);
        prefs.edit().putLong("wall",current.lastWall()).putLong("elapsed",current.uptime())
            .putInt("boot",current.boot()).putLong("remainder",current.remainder())
            .putInt("moments",current.moments()).putInt("flowers",current.flowers())
            .putInt("walks",current.walks()).putInt("naps",current.naps())
            .putInt("recent",current.recent()).apply();
        return current;
    }
}
