package fr.arpet.app;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Point;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.widget.Toast;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A single user-authorized projection, never restarted. Projection state belongs
 * to the main looper. Disk access and encoder setup/finalization are serialized. */
public final class ScreenRecordingService extends Service {
    private static final String CHANNEL="arpet_video", STOP="fr.arpet.app.STOP_VIDEO";
    private static final int NOTICE=23;
    private static ScreenRecordingService current;

    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    // Keep an unstarted recorder ready while Android switches back from its
    // picker. Never feed an active recorder outside the visible foreground.
    private static final long FOCUS_TIMEOUT_MS=2000, INITIAL_CONTENT_TIMEOUT_MS=5000;
    private static final long INITIAL_CALLBACK_MS=500;
    private String waitingFor="";
    private final Runnable timeout=()->{if(!waitingFor.isEmpty())finish(waitingFor);};
    private final Runnable encode=this::startEncoder;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ScreenVideo video;
    private SessionLog.Recording journal;
    private boolean started,ending,detached,windowFocused=true,contentVisible=true,contentReported,startPending;
    private int preparedDpi;
    private long startMs=-1;

    private final MediaProjection.Callback callback=new MediaProjection.Callback(){
        @Override public void onStop(){finish("system");}
        @Override public void onCapturedContentVisibilityChanged(boolean visible){
            // Android 14+ can project a single task. Do not record a task
            // hidden behind the selected AR Pet screen.
            contentReported=true;
            contentVisible=visible;
            updateVisibility("projection");
        }
    };

    @SuppressWarnings("deprecation")
    static void launch(Activity activity,Intent grant){
        Point size=new Point();
        if(Build.VERSION.SDK_INT>=30){
            Rect bounds=activity.getWindowManager().getMaximumWindowMetrics().getBounds();
            size.set(bounds.width(),bounds.height());
        }else activity.getWindowManager().getDefaultDisplay().getRealSize(size);
        activity.startForegroundService(new Intent(activity,ScreenRecordingService.class)
            .putExtra("grant",grant).putExtra("width",size.x).putExtra("height",size.y)
            .putExtra("dpi",activity.getResources().getConfiguration().densityDpi));
    }
    static boolean recording(){return current!=null&&current.started&&!current.ending;}
    static boolean preparing(){return current!=null&&!current.started&&!current.ending;}
    static boolean busy(){return current!=null&&!recording();}
    static void stopRecording(String reason){if(current!=null)current.finish(reason);}
    static void visibility(boolean visible){
        if(current!=null){
            current.windowFocused=visible;
            current.updateVisibility("window");
        }
    }

    private Notification notification(){
        NotificationManager manager=getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Vidéo de test",NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null,null);
        manager.createNotificationChannel(channel);
        PendingIntent stop=PendingIntent.getService(this,0,
            new Intent(this,ScreenRecordingService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("AR Pet · Enregistrement de l’écran")
            .setContentText("Vidéo locale sans son")
            .setOngoing(true)
            .addAction(new Notification.Action.Builder(null,"Arrêter",stop).build());
        if(Build.VERSION.SDK_INT>=31)builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return builder.build();
    }
    @Override public IBinder onBind(Intent intent){return null;}

    @Override @SuppressWarnings("deprecation")
    public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null||STOP.equals(intent.getAction())){
            if(current==this)finish("notification");else stopSelf();
            return START_NOT_STICKY;
        }
        if(current!=null)return START_NOT_STICKY;
        current=this;
        ScreenRecording.serviceChanged();
        try{
            Notification n=notification();
            if(Build.VERSION.SDK_INT>=29)
                startForeground(NOTICE,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            else startForeground(NOTICE,n);
            if(!ScreenRecording.foreground()){
                finish("background");return START_NOT_STICKY;
            }
            Intent grant=intent.getParcelableExtra("grant");
            int width=intent.getIntExtra("width",0),height=intent.getIntExtra("height",0);
            int dpi=intent.getIntExtra("dpi",0);
            if(grant==null||width<=0||height<=0||dpi<=0)throw new IllegalArgumentException();
            // The grant is consumed exactly once, after promotion to the
            // mediaProjection foreground service. Never persist or log it.
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,grant);
            if(projection==null)throw new IllegalStateException();
            projection.registerCallback(callback,main);
            video=new ScreenVideo(getApplicationContext(),width,height);
            journal=SessionLog.recording(video.name);
            io.execute(()->prepare(dpi));
        }catch(RuntimeException error){fail("projection",error);}
        return START_NOT_STICKY;
    }
    private void prepare(int dpi){
        try{
            video.prepare((recorder,what,extra)->main.post(()->{
                if(ending)return;
                journal.event("video.error","stage","encoder","file",video.name,"what",what,"extra",extra);
                finish("encoder");
            }),(recorder,what,extra)->{
                if(what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED||
                    what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED)
                    main.post(()->finish("recorder_limit"));
            });
            main.post(()->{preparedDpi=dpi;updateVisibility("prepared");});
        }catch(IOException|RuntimeException error){main.post(()->fail("prepare",error));}
    }
    private void startEncoder(){
        startPending=false;
        if(ending||started||display==null)return;
        if(!windowFocused||!ScreenRecording.foreground()||!contentVisible||detached){
            updateVisibility("preflight");return;
        }
        try{
            video.start();
            startMs=journal.elapsedMs();started=true;
            journal.event("video.start","file",video.name,"startMs",startMs,
                "width",video.width,"height",video.height,"fpsTarget",ScreenVideo.FPS,
                "bitrate",ScreenVideo.BITRATE,"audio",false,"contentReported",contentReported);
            journal.metrics(true);
            ScreenRecording.serviceChanged();
        }catch(RuntimeException error){fail("start",error);}
    }

    private void updateVisibility(String source){
        if(ending)return;
        boolean foreground=windowFocused&&ScreenRecording.foreground();
        String wait=!foreground?"focus_lost":!contentVisible?"content_hidden":"";
        if(journal!=null)journal.event("video.visibility","source",source,"foreground",foreground,
            "contentReported",contentReported,"contentVisible",contentReported?contentVisible:null,
            "started",started,"waitingFor",wait);
        if(!wait.equals(waitingFor)){
            waitingFor=wait;
            main.removeCallbacks(timeout);
            if(!wait.isEmpty())main.postDelayed(timeout,
                foreground&&!started?INITIAL_CONTENT_TIMEOUT_MS:FOCUS_TIMEOUT_MS);
        }
        if(!wait.isEmpty()&&startPending){
            main.removeCallbacks(encode);
            startPending=false;
        }
        try{
            if(display==null&&foreground&&preparedDpi>0){
                display=projection.createVirtualDisplay("AR Pet",video.width,video.height,preparedDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,video.surface(),null,main);
                if(display==null)throw new IllegalStateException();
            }
            if(display==null)return;
            // MediaRecorder discards all frames before start(). Keep the virtual
            // display awake only in the foreground so a hidden task can report
            // becoming visible. A null surface acts like turning the display off.
            boolean attach=foreground&&(!started||contentVisible);
            if(attach==detached){
                display.setSurface(attach?video.surface():null);
                detached=!attach;
                journal.event(attach?"video.attached":"video.detached","file",video.name,
                    "started",started,"reason",wait);
            }
            if(!started&&!startPending&&wait.isEmpty()){
                // Allow initial visibility changes during Android 14+ task selection.
                // Permit devices with no callback, never override an explicit false.
                if(Build.VERSION.SDK_INT>=34){
                    startPending=true;
                    main.postDelayed(encode,INITIAL_CALLBACK_MS);
                }else startEncoder();
            }
        }catch(RuntimeException error){fail("visibility",error);}
    }

    private void error(String stage,Exception error){
        if(journal==null)journal=SessionLog.recording("");
        journal.event("video.error","stage",stage,"file",video==null?"":video.name,
            "error",error.getClass().getSimpleName());
    }
    private void fail(String stage,Exception error){
        if(ending)return;
        error(stage,error);
        finish(stage);
    }
    private void finish(String reason){
        if(ending)return;
        ending=true;
        if(journal==null)journal=SessionLog.recording("");
        long stopMs=journal.elapsedMs();
        if(started)journal.metrics(false);
        main.removeCallbacks(timeout);
        main.removeCallbacks(encode);
        ScreenRecording.serviceChanged();
        if(display!=null)try{display.release();}catch(RuntimeException error){error("display_release",error);}
        if(projection!=null){
            try{projection.unregisterCallback(callback);}catch(RuntimeException error){error("unregister",error);}
            try{projection.stop();}catch(RuntimeException error){error("projection_stop",error);}
        }
        journal.event("video.stop","file",video==null?"":video.name,"reason",reason,
            "startMs",startMs,"stopMs",stopMs,"durationMs",started?stopMs-startMs:0);
        // If a stop raced preparation, this task runs after the open operation.
        // Keep the result in the originating log even on a quick relaunch.
        io.execute(()->{
            long bytes=0;
            String failure=null;
            if(video!=null)try{bytes=video.finish(started);}
            catch(IOException|RuntimeException error){failure=error.getClass().getSimpleName();}
            SessionLog.Snapshot snapshot=journal.result(bytes,failure);
            long saved=bytes;
            main.post(()->complete(saved,reason,snapshot));
        });
        io.shutdown();
    }
    private void complete(long bytes,String reason,SessionLog.Snapshot snapshot){
        if(bytes>0&&video.published()!=null)
            VideoDelivery.saved(getApplicationContext(),video.published(),video.name,bytes,snapshot.uri(),snapshot.bytes());
        if(current!=this)return;
        if(bytes==0&&ScreenRecording.foreground()){
            String message=switch(reason){
                case "content_hidden" -> "Aucune vidéo. Réessaie en sélectionnant AR Pet et garde la fenêtre visible.";
                case "focus_lost" -> "Aucune vidéo. Garde AR Pet au premier plan pendant la capture.";
                case "cancelled","notification" -> "Enregistrement annulé.";
                default -> "Vidéo non enregistrée. Vérifie l’espace libre ou réessaie une prise plus longue.";
            };
            Toast.makeText(this,message,Toast.LENGTH_LONG).show();
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }
    @Override public void onDestroy(){
        if(current==this){
            finish("destroyed");
            current=null;
            ScreenRecording.serviceChanged();
        }
        super.onDestroy();
    }
}
