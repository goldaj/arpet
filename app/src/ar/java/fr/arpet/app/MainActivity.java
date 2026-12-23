package fr.arpet.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.google.ar.core.ArCoreApk;
import com.google.ar.core.Config;
import com.google.ar.core.Session;
import com.google.ar.core.exceptions.CameraNotAvailableException;
import com.google.ar.core.exceptions.UnavailableException;
import fr.arpet.app.ar.ArRenderer;
import fr.arpet.app.location.ForegroundLocation;

/** The POC owns camera and location only while the activity is resumed. */
public final class MainActivity extends Activity {
    private static final int CAMERA_REQUEST = 100, LOCATION_REQUEST = 101;
    private GLSurfaceView surface;
    private TextView status;
    private ArRenderer renderer;
    private ForegroundLocation location;
    private Session session;
    private boolean foreground, running, installRequested, permissionRequested, locationRequested, cameraBlocked;
    private int availabilityChecks;
    private String lastStatus = "";
    private volatile int generation;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        FrameLayout root = new FrameLayout(this);
        surface = new GLSurfaceView(this);
        surface.setEGLContextClientVersion(2);
        surface.setEGLConfigChooser(8,8,8,8,16,0);
        surface.setPreserveEGLContextOnPause(true);
        location = new ForegroundLocation(this);
        renderer = new ArRenderer(() -> getWindowManager().getDefaultDisplay().getRotation(),
            location::latest, SystemClock::elapsedRealtime,
            message -> {
                int source=generation;
                runOnUiThread(() -> { if (foreground && source==generation) show(message); });
            });
        surface.setRenderer(renderer);
        surface.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
        root.addView(surface,new FrameLayout.LayoutParams(-1,-1));
        status = new TextView(this);
        status.setTextColor(0xFFFFFFFF); status.setTextSize(15);
        status.setBackgroundColor(0xB0222222); status.setPadding(20,14,20,14);
        status.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);
        params.topMargin = (int)(42*getResources().getDisplayMetrics().density);
        root.addView(status,params);
        android.widget.Button menu=new android.widget.Button(this);menu.setText(R.string.menu);menu.setAllCaps(false);
        FrameLayout.LayoutParams menuParams=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.START);
        root.addView(menu,menuParams);menu.setOnClickListener(v->finish());
        android.widget.ToggleButton traces=new android.widget.ToggleButton(this);
        traces.setTextOff(getString(R.string.guides));traces.setTextOn(getString(R.string.guides_on));traces.setText(R.string.guides);
        traces.setAllCaps(false);traces.setTextSize(13);
        traces.setOnCheckedChangeListener((button,checked)->surface.queueEvent(()->renderer.guides(checked)));
        root.addView(traces,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL));
        setContentView(root);
        ScreenRecording.attach(this, root);
        show("Initialisation de la réalité augmentée…");
        status.setOnClickListener(v -> {
            if (!foreground || (running && !lastStatus.startsWith("Suivi interrompu"))) return;
            if(cameraBlocked && !granted(Manifest.permission.CAMERA)){
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package",getPackageName(),null)));
                return;
            }
            if(running) { stopSession(); disposeSession(); }
            generation++;availabilityChecks=0;installRequested=false;
            permissionRequested = false;
            startIfReady();
        });
    }

    private void show(String text) {
        if (text == null) text="";
        if (text.equals(lastStatus)) return;
        lastStatus=text;
        status.setText(text); status.setVisibility(text.isEmpty()?View.GONE:View.VISIBLE);
    }
    private boolean granted(String permission) {
        return checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;
    }
    @Override protected void onResume() {
        super.onResume(); foreground=true; generation++;availabilityChecks=0;startIfReady();
    }
    private void startIfReady() {
        if (!foreground || running) return;
        if (!granted(Manifest.permission.CAMERA)) {
            show(cameraBlocked ? "Caméra bloquée. Touchez pour ouvrir les autorisations de l'application."
                : "La caméra est nécessaire à la vue AR. Touchez pour réessayer.");
            if (!permissionRequested) {
                permissionRequested=true;
                requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA_REQUEST);
            }
            return;
        }
        if (!locationRequested && !granted(Manifest.permission.ACCESS_COARSE_LOCATION) && !granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            locationRequested=true;
            show("Localisation facultative pour le diagnostic. La vue AR fonctionne aussi sans elle.");
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION},LOCATION_REQUEST);
            return;
        }
        try {
            if (session==null) {
                ArCoreApk.Availability a=ArCoreApk.getInstance().checkAvailability(this);
                SessionLog.event("ar.availability","state",a);
                if (a.isTransient() && availabilityChecks++ < 20) {
                    show("Vérification de la compatibilité ARCore…");
                    int g=generation;
                    surface.postDelayed(() -> { if(foreground && generation==g) startIfReady(); },250);
                    return;
                }
                if (a==ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE) {
                    show("Cet appareil n'est pas compatible ARCore."); return;
                }
                if (!a.isSupported()) {
                    show("Compatibilité ARCore non confirmée. Touchez pour réessayer."); return;
                }
                if (ArCoreApk.getInstance().requestInstall(this,!installRequested)
                        ==ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                    SessionLog.event("ar.install");installRequested=true; return;
                }
                session=new Session(this);
                Config config=new Config(session);
                config.setPlaneFindingMode(Config.PlaneFindingMode.HORIZONTAL);
                config.setFocusMode(Config.FocusMode.AUTO);
                config.setUpdateMode(Config.UpdateMode.BLOCKING);
                config.setLightEstimationMode(Config.LightEstimationMode.AMBIENT_INTENSITY);
                session.configure(config);
                renderer.attach(session);
            }
            session.resume();SessionLog.event("ar.resume");
            running=true;
            show("Orientez doucement le téléphone vers un sol éclairé.");
            renderer.begin();
            surface.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
            surface.onResume();
            location.start();
        } catch (UnavailableException | CameraNotAvailableException | RuntimeException e) {
            SessionLog.event("ar.error","type",e.getClass().getSimpleName());
            stopSession(); disposeSession();
            show("Réalité augmentée indisponible. Touchez pour réessayer.");
        }
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        SessionLog.event("ar.permission","code",code,"result",results);
        if(code==CAMERA_REQUEST){
            cameraBlocked=results.length>0 && !granted(Manifest.permission.CAMERA)
                    && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA);
        }
        if((code==CAMERA_REQUEST || code==LOCATION_REQUEST) && foreground) startIfReady();
    }
    private void stopSession() {
        location.stop();
        if (running) {
            surface.onPause(); // stop GL calls before pausing Session
            renderer.end();
            if(session!=null) session.pause();
            running=false;
        }
    }
    @Override protected void onPause() {
        foreground=false;
        stopSession();generation++;
        super.onPause();
    }
    private void disposeSession() {
        if(session!=null) {
            // GL is paused first. Detach while the session is valid, then hand exclusive
            // ownership to the closing thread. ARCore may take seconds to free native state.
            renderer.release();
            Session retiring=session;
            session=null;
            new Thread(retiring::close,"ARPet-close").start();
        }
    }
    @Override protected void onDestroy() {
        stopSession(); disposeSession();
        super.onDestroy();
    }
}
