package fr.arpet.app;

import android.Manifest;
import java.lang.ref.WeakReference;
import android.app.Activity;
import android.app.Fragment;
import android.app.FragmentManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Toast;

/** One button per screen. Android owns the consent UI and returns a single-use grant.
 * All callbacks, including the service's UI hooks, run on the main looper. */
@SuppressWarnings("deprecation") // Platform activities, no AndroidX dependencies.
public final class ScreenRecording extends Fragment {
    private static final String TAG="arpet.video";
    private static final int CAPTURE=1, STORAGE=2;
    private static WeakReference<ScreenRecording> front=new WeakReference<>(null), requesting=new WeakReference<>(null);
    private static boolean starting;
    private Intent grant;
    private final VideoDelivery delivery=new VideoDelivery(this);

    static boolean selectingDestination(Activity activity){
        if(activity.isFinishing()||activity.isDestroyed())return false;
        Fragment control=activity.getFragmentManager().findFragmentByTag(TAG);
        return control instanceof ScreenRecording screen&&screen.delivery.selecting();
    }
    static void videoSettings(Activity activity){
        ScreenRecording control=(ScreenRecording)activity.getFragmentManager().findFragmentByTag(TAG);
        if(control!=null&&foreground()&&front.get()==control){
            if(starting||requesting()||ScreenRecordingService.busy()||ScreenRecordingService.recording()){
                Toast.makeText(activity,"Termine la capture avant de gérer les vidéos.",Toast.LENGTH_SHORT).show();
            }else control.delivery.settings();
        }
    }
    /** Lite can associate an unassigned visit before presenting the video options. */
    public interface VisitHost { boolean beforeVideoDelivery(Runnable resume); }
    static void presentVideo(){
        if(foreground()&&!starting&&!requesting()&&!ScreenRecordingService.busy()&&!ScreenRecordingService.recording())
            front.get().delivery.present();
    }
    @Override public void onCreate(android.os.Bundle state){
        super.onCreate(state);
        if(state!=null)delivery.restore(state);
    }
    @Override public void onSaveInstanceState(android.os.Bundle state){
        super.onSaveInstanceState(state);
        delivery.save(state);
    }
    private View button;
    private final ViewTreeObserver.OnWindowFocusChangeListener focus=this::focusChanged;

    public static void attach(Activity activity, ViewGroup container){
        FragmentManager manager=activity.getFragmentManager();
        ScreenRecording control=(ScreenRecording)manager.findFragmentByTag(TAG);
        if(control==null){
            control=new ScreenRecording();
            manager.beginTransaction().add(control,TAG).commitNow();
        }
        control.mount(activity,container);
    }

    private int dp(int size){return Math.round(size*getResources().getDisplayMetrics().density);}

    private void mount(Activity activity,ViewGroup container){
        if(container instanceof LinearLayout line&&line.getOrientation()==LinearLayout.VERTICAL){
            Button action=new Button(activity);
            action.setAllCaps(false);
            action.setMinHeight(dp(48));
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
            params.topMargin=dp(12);
            container.addView(action,params);
            button=action;
        }else{
            ImageButton action=new ImageButton(activity);
            action.setPadding(dp(15),dp(15),dp(15),dp(15));
            if(container instanceof FrameLayout){
                FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.BOTTOM|Gravity.END);
                params.setMarginEnd(dp(12));params.bottomMargin=dp(12);
                container.addView(action,params);
            }else{
                LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(dp(48),dp(48));
                params.gravity=Gravity.CENTER_VERTICAL;
                container.addView(action,params);
            }
            button=action;
        }
        button.setOnClickListener(v->toggle());
        refresh();
    }

    public static boolean requesting(){return requesting.get()!=null;}
    static boolean foreground(){
        ScreenRecording active=front.get();
        return active!=null&&active.isResumed()&&active.button!=null&&active.button.hasWindowFocus()
            &&!active.getActivity().isFinishing()&&!active.getActivity().isInMultiWindowMode();
    }
    static void serviceChanged(){
        starting=false;
        ScreenRecording active=front.get();if(active!=null)active.refresh();
        presentVideo();
    }
    private void refresh(){
        boolean recording=ScreenRecordingService.recording();
        boolean preparing=ScreenRecordingService.preparing();
        boolean busy=starting||ScreenRecordingService.busy()||requesting();
        String label=recording?"Arrêter l’enregistrement":preparing?"Annuler la préparation vidéo":
            ScreenRecordingService.busy()?"Finalisation de la vidéo…":busy?"Vidéo en préparation…":"Enregistrer l’écran sans son";
        button.setEnabled(preparing||!busy);
        button.setContentDescription(label);
        button.setTooltipText(label);
        if(button instanceof Button action){
            action.setText(label);
            action.setTextColor(Color.WHITE);
            action.setBackgroundTintList(ColorStateList.valueOf(recording?0xFFAA2435:0xFF36454E));
        }else{
            ImageButton action=(ImageButton)button;
            GradientDrawable circle=new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(recording?0xFFBC2433:preparing?0xFF825100:0xE6273139);
            circle.setStroke(dp(1),0xBBFFFFFF);
            action.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF),circle,null));
            GradientDrawable icon=new GradientDrawable();
            icon.setShape(recording||preparing?GradientDrawable.RECTANGLE:GradientDrawable.OVAL);
            icon.setColor(recording||preparing?Color.WHITE:busy?0xFFBBBBBB:0xFFFF6368);
            icon.setSize(dp(18),dp(18));
            action.setImageDrawable(icon);
        }
    }

    private void toggle(){
        if(ScreenRecordingService.preparing()){
            ScreenRecordingService.stopRecording("cancelled");
            return;
        }
        if(ScreenRecordingService.recording()){
            ScreenRecordingService.stopRecording("button");
            return;
        }
        if(starting||requesting()||ScreenRecordingService.busy())return;
        if(getActivity().isInMultiWindowMode()){
            Toast.makeText(getActivity(),"Ouvre AR Pet en plein écran pour éviter de filmer une autre fenêtre.",Toast.LENGTH_LONG).show();
            return;
        }
        requesting=new WeakReference<>(this);refresh();
        SessionLog.event("video.request");
        if(Build.VERSION.SDK_INT<=28&&getActivity().checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                !=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},STORAGE);
        }else askForScreen();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        if(code!=STORAGE||requesting.get()!=this)return;
        if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)askForScreen();
        else cancel("storage_denied");
    }
    private void askForScreen(){
        try{
            MediaProjectionManager manager=getActivity().getSystemService(MediaProjectionManager.class);
            startActivityForResult(manager.createScreenCaptureIntent(),CAPTURE);
        }catch(RuntimeException error){cancel(error.getClass().getSimpleName());}
    }
    private void cancel(String reason){
        grant=null;requesting.clear();refresh();
        SessionLog.event("video.cancel","reason",reason);
        Toast.makeText(getActivity(),"Enregistrement annulé.",Toast.LENGTH_SHORT).show();
    }
    @Override public void onActivityResult(int code,int result,Intent data){
        if(code!=CAPTURE){delivery.result(code,result,data);return;}
        if(requesting.get()!=this)return;
        if(result!=Activity.RESULT_OK||data==null){cancel("consent_denied");return;}
        grant=data;
        if(foreground())focusChanged(true);
    }

    @Override public void onResume(){
        super.onResume();
        front=new WeakReference<>(this);
        button.getViewTreeObserver().addOnWindowFocusChangeListener(focus);
        refresh();
        if(button.hasWindowFocus())focusChanged(true);
    }
    private void focusChanged(boolean focused){
        if(front.get()!=this)return;
        if(!focused||!foreground()){
            ScreenRecordingService.visibility(false);
            return;
        }
        ScreenRecordingService.visibility(true);
        if(grant==null||requesting.get()!=this){presentVideo();return;}
        Intent data=grant;
        grant=null;requesting.clear();starting=true;refresh();
        try{
            ScreenRecordingService.launch(getActivity(),data);
        }catch(RuntimeException error){
            starting=false;refresh();
            SessionLog.event("video.error","stage","launch","error",error.getClass().getSimpleName());
            Toast.makeText(getActivity(),"Impossible de démarrer la capture.",Toast.LENGTH_LONG).show();
        }
    }
    @Override public void onMultiWindowModeChanged(boolean multi,android.content.res.Configuration config){
        super.onMultiWindowModeChanged(multi,config);
        if(multi&&front.get()==this)ScreenRecordingService.stopRecording("multi_window");
    }
    @Override public void onPause(){
        button.getViewTreeObserver().removeOnWindowFocusChangeListener(focus);
        if(front.get()==this){front.clear();ScreenRecordingService.visibility(false);}
        super.onPause();
    }
    @Override public void onStop(){
        // During an in-app transition the next attached activity resumes first.
        if(front.get()==null)ScreenRecordingService.stopRecording("background");
        super.onStop();
    }
    @Override public void onDestroy(){
        if(requesting.get()==this){requesting.clear();grant=null;SessionLog.event("video.cancel","reason","destroyed");}
        delivery.close();
        button=null;
        super.onDestroy();
    }
}
