package fr.arpet.app.lite;

import android.Manifest;
import fr.arpet.app.SessionLog;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;

/** Lite camera experience. UI commands are serialized on the GL thread. */
public final class LiteActivity extends Activity {
    private static final int CAMERA_REQUEST=63, STEP_REQUEST=64;
    private GLSurfaceView surface;
    private LiteRenderer renderer;
    private LiteMapView plan;
    private StepPoseSource poseSource;
    private LiteCamera camera;
    private SurfaceTexture texture;
    private TextView status,heightLabel,title;
    private final Runnable clock=new Runnable(){
        @Override public void run(){
            if(!showGuides||!foreground||destroyed)return;
            long tenths=SessionLog.elapsedMs()/100;
            if(guideMode.map)plan.update(renderer.plan);
            title.setText((tenths/10)+"."+tenths%10+" s");
            ui.postDelayed(this,100);
        }
    };
    private TraceMode guideMode=TraceMode.ALL;
    private boolean foreground,destroyed,permissionAsked,orientationAvailable,stepPermissionAsked;
    private boolean movementAllowed=true,sessionCreated,details,expanded,showGuides;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final CameraRecovery recovery=new CameraRecovery();
    private final Runnable reopen=()->{if(foreground&&!destroyed&&hasCamera())startCamera();};
    private final Runnable watchdog=new Runnable(){
        @Override public void run(){
            if(!foreground||destroyed)return;
            if(hasCamera()&&texture!=null){
                long now=SystemClock.elapsedRealtimeNanos();
                if(recovery.shouldRestart(now,renderer.lastDelivery()))restartCamera(false);
            }
            ui.postDelayed(this,800);
        }
    };
    private float touchStartX,touchStartY;
    @Override public void onCreate(Bundle bundle){
        super.onCreate(bundle);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout top=new LinearLayout(this),bottom=new LinearLayout(this);
        FrameLayout root=new FrameLayout(this){
            @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
                super.onLayout(changed,l,t,r,b);
                if(plan.getVisibility()!=VISIBLE)return;
                var dial=TraceMode.dial(top.getBottom(),bottom.getTop(),plan.getMeasuredWidth(),dp(6));
                int left=getLayoutDirection()==LAYOUT_DIRECTION_RTL?plan.getRight()-dial.size():plan.getLeft();
                plan.layout(left,dial.top(),left+dial.size(),dial.top()+dial.size());
            }
        };
        root.setBackgroundColor(Color.BLACK);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;
        });
        poseSource=new StepPoseSource(this);camera=new LiteCamera(this);
        surface=new GLSurfaceView(this);
        surface.setEGLContextClientVersion(2);surface.setEGLConfigChooser(8,8,8,8,16,0);
        surface.setPreserveEGLContextOnPause(true);
        renderer=new LiteRenderer(poseSource,camera.exposures,camera.luma,t->runOnUiThread(()->textureReady(t)),
            text->runOnUiThread(()->{if(foreground&&!destroyed)show(text);}));
        renderer.assist.enable(LiveAssist.enabled(this));
        surface.setRenderer(renderer);surface.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        root.addView(surface,new FrameLayout.LayoutParams(-1,-1));
        plan=new LiteMapView(this);
        int diameter=Math.min(dp(132),getResources().getDisplayMetrics().widthPixels/3);
        var mapLayout=new FrameLayout.LayoutParams(diameter,diameter,Gravity.START|Gravity.CENTER_VERTICAL);
        mapLayout.setMarginStart(dp(10));root.addView(plan,mapLayout);
        surface.setContentDescription("Vue caméra. En mode fixe, toucher le sol pour placer le compagnon.");
        surface.setOnTouchListener((v,event)->{
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                touchStartX=event.getX();touchStartY=event.getY();return true;
            }
            if(event.getActionMasked()==MotionEvent.ACTION_UP){
                v.performClick();
                if(!movementAllowed&&Math.hypot(event.getX()-touchStartX,event.getY()-touchStartY)<=dp(18)
                    &&v.getWidth()>0&&v.getHeight()>0){
                    double x=event.getX()/v.getWidth(),y=event.getY()/v.getHeight();
                    surface.queueEvent(renderer.placement(x,y));
                }
                return true;
            }
            return true;
        });
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(dp(12),dp(8),dp(12),dp(8));top.setBackgroundColor(0xB020252B);top.setClickable(true);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);top.addView(header);
        title=label("Lite",14);title.setSingleLine(true);title.setGravity(Gravity.CENTER_VERTICAL);
        title.setAutoSizeTextTypeUniformWithConfiguration(9,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        header.addView(title,new LinearLayout.LayoutParams(0,dp(45),.70f));
        Button stats=headerAction(header,"Mesures");
        stats.setOnClickListener(v->{
            details=!details;boolean open=details;
            stats.setText(open?"Réduire":"Mesures");
            surface.queueEvent(()->renderer.diagnostics(open));
        });
        Button traces=headerAction(header,"Tracés");
        Button menu=headerAction(header,"Menu");
        fr.arpet.app.ScreenRecording.attach(this, header);
        menu.setOnClickListener(v->finish());
        LinearLayout filters=new LinearLayout(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(filters);
        TraceMode[] modes=TraceMode.values();
        Button[] layers=new Button[modes.length];
        for(var mode:modes)layers[mode.ordinal()]=headerAction(filters,mode.label);
        filters.setVisibility(View.GONE);
        TextView key=label("",11);
        key.setVisibility(View.GONE);top.addView(key);
        for(int i=0;i<layers.length;i++){
            TraceMode choice=modes[i];
            var button=layers[i];
            button.getLayoutParams().height=dp(40);
            button.setOnClickListener(v->{
                guideMode=choice;
                plan.update(null);
                plan.setVisibility(choice.map?View.VISIBLE:View.GONE);
                renderer.indicator.invalidate();
                selectLayer(layers,key);
                surface.queueEvent(()->renderer.guides(true,choice));
            });
        }
        selectLayer(layers,key);
        traces.setOnClickListener(v->{
            showGuides=!showGuides;boolean enabled=showGuides;
            plan.update(null);
            plan.setVisibility(enabled&&guideMode.map?View.VISIBLE:View.GONE);
            renderer.indicator.invalidate();
            ui.removeCallbacks(clock);
            if(enabled)clock.run();else title.setText("Lite");
            traces.setText(enabled?"Masquer":"Tracés");
            key.setVisibility(enabled?View.VISIBLE:View.GONE);
            status.requestLayout();
            filters.setVisibility(enabled?View.VISIBLE:View.GONE);
            TraceMode choice=guideMode;
            surface.queueEvent(()->renderer.guides(enabled,choice));
        });
        ScrollView messages=new ScrollView(this){
            @Override protected void onMeasure(int w,int h){
                int max=getResources().getDisplayMetrics().heightPixels/(showGuides?5:3);
                if(MeasureSpec.getMode(h)!=MeasureSpec.UNSPECIFIED)max=Math.min(max,MeasureSpec.getSize(h));
                super.onMeasure(w,MeasureSpec.makeMeasureSpec(max,MeasureSpec.AT_MOST));
                // Ne pas entamer la ligne suivante en haut de la liste.
                // Le texte garde sa hauteur complète pour le défilement.
                var layout=status.getLayout();
                int room=getMeasuredHeight()-getPaddingTop()-getPaddingBottom();
                if(layout!=null&&status.getMeasuredHeight()>room){
                    int line=layout.getLineForVertical(room);
                    if(line>0)setMeasuredDimension(getMeasuredWidthAndState(),
                        layout.getLineTop(line)+getPaddingTop()+getPaddingBottom());
                }
            }
        };
        messages.setVerticalScrollBarEnabled(true);
        messages.setScrollbarFadingEnabled(false);
        messages.setScrollBarStyle(View.SCROLLBARS_INSIDE_INSET);
        messages.setScrollBarSize(dp(3));
        if(Build.VERSION.SDK_INT>=29)
            messages.setVerticalScrollbarThumbDrawable(new android.graphics.drawable.ColorDrawable(0xFF80D6C1));
        status=label("Initialisation…",13);status.setIncludeFontPadding(false);messages.addView(status);
        top.addView(messages,new LinearLayout.LayoutParams(-1,-2));
        status.setOnClickListener(v->{
            if(!foreground)return;
            if(!hasCamera()){askCamera();return;}
            long last=renderer.lastCameraImage();
            if(last<0||SystemClock.elapsedRealtimeNanos()-last>1_500_000_000L||!camera.running()||status.getText().toString().startsWith("Aperçu interrompu"))
                restartCamera(true);
        });
        root.addView(top,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(dp(10),dp(4),dp(10),dp(5));bottom.setBackgroundColor(0xB020252B);bottom.setClickable(true);
        heightLabel=label("Hauteur initiale · 1,25 m · modifier efface la carte",12);bottom.addView(heightLabel);
        LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER_VERTICAL);bottom.addView(controls);
        SeekBar height=new SeekBar(this);height.setMax(24);height.setProgress(12);
        controls.addView(height,new LinearLayout.LayoutParams(0,dp(44),1));
        height.setContentDescription("Hauteur initiale de l’objectif au-dessus du sol. Modifier ce réglage efface les vues mémorisées.");
        height.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            private boolean dragging;
            @Override public void onProgressChanged(SeekBar s,int progress,boolean user){
                if(user&&!dragging){double adjusted=.65+.05*progress;surface.queueEvent(()->renderer.cameraHeight(adjusted));}
                double metres=.65+.05*progress;heightLabel.setText(String.format(Locale.FRANCE,"Hauteur initiale · %.2f m · modifier efface la carte",metres));
            }
            @Override public void onStartTrackingTouch(SeekBar s){dragging=true;}
            @Override public void onStopTrackingTouch(SeekBar s){dragging=false;double metres=.65+.05*s.getProgress();surface.queueEvent(()->renderer.cameraHeight(metres));}
        });
        Button reset=new Button(this);reset.setText("Replacer");reset.setAllCaps(false);
        controls.addView(reset,new LinearLayout.LayoutParams(-2,dp(46)));
        reset.setOnClickListener(v->{
            if(!foreground)return;
            if(!hasCamera()){askCamera();return;}
            if(!orientationAvailable)orientationAvailable=poseSource.start();
            surface.queueEvent(renderer::recenter);
            if(!camera.running()&&!recovery.restarting())restartCamera(true);
        });
        TextView strideLabel=label("Ton pas estimé : 0,70 m",13);bottom.addView(strideLabel);
        LinearLayout motionControls=new LinearLayout(this);motionControls.setGravity(Gravity.CENTER_VERTICAL);bottom.addView(motionControls);
        SeekBar stride=new SeekBar(this);stride.setMax(14);stride.setProgress(7);
        stride.setContentDescription("Longueur du pas en mètres");
        motionControls.addView(stride,new LinearLayout.LayoutParams(0,dp(42),1));
        stride.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar s,int progress,boolean user){
                double metres=.35+.05*progress;
                strideLabel.setText(String.format(Locale.FRANCE,"Longueur du pas estimée : %.2f m",metres));
                poseSource.stride(metres);
            }
            @Override public void onStartTrackingTouch(SeekBar s){}
            @Override public void onStopTrackingTouch(SeekBar s){}
        });
        Button steps=new Button(this);steps.setText("Capteur pas");steps.setAllCaps(false);
        motionControls.addView(steps,new LinearLayout.LayoutParams(-2,dp(44)));
        steps.setOnClickListener(v->{
            if(!poseSource.hardwareAvailable())show("Capteur de pas absent : accéléromètre utilisé.");
            else if(poseSource.hardwareAllowed()){poseSource.refreshStepSensor();show("Détecteur de pas activé si disponible.");}
            else if(stepPermissionAsked&&!shouldShowRequestPermissionRationale(Manifest.permission.ACTIVITY_RECOGNITION)){
                openSettings();
            }
            else{stepPermissionAsked=true;requestPermissions(new String[]{Manifest.permission.ACTIVITY_RECOGNITION},STEP_REQUEST);}
        });
        heightLabel.setVisibility(View.GONE);height.setVisibility(View.GONE);
        motionControls.setVisibility(View.GONE);strideLabel.setVisibility(View.GONE);
        Button settings=new Button(this);settings.setText("Réglages");settings.setAllCaps(false);
        controls.addView(settings,new LinearLayout.LayoutParams(0,dp(46),1));
        settings.setOnClickListener(v->{
            expanded=!expanded;int visibility=expanded?View.VISIBLE:View.GONE;
            settings.setText(expanded?"Réduire":"Réglages");
            height.setVisibility(visibility);heightLabel.setVisibility(visibility);
            motionControls.setVisibility(visibility);strideLabel.setVisibility(visibility);
        });
        LinearLayout testControls=new LinearLayout(this);
        testControls.setGravity(Gravity.CENTER_VERTICAL);bottom.addView(testControls);
        android.widget.Switch visualToggle=new android.widget.Switch(this);
        visualToggle.setText("Vision");visualToggle.setContentDescription("Correction visuelle de la position et estimation des obstacles");
        visualToggle.setTextColor(Color.WHITE);visualToggle.setChecked(true);
        testControls.addView(visualToggle,new LinearLayout.LayoutParams(0,dp(44),1));
        visualToggle.setOnCheckedChangeListener((button,checked)->surface.queueEvent(()->renderer.enableVisual(checked)));
        Button movement=new Button(this);movement.setText("Mode : libre");movement.setAllCaps(false);
        testControls.addView(movement,new LinearLayout.LayoutParams(0,dp(44),1));
        movement.setOnClickListener(v->{
            movementAllowed=!movementAllowed;
            movement.setText(movementAllowed?"Mode : libre":"Mode : fixe");
            boolean enabled=movementAllowed;
            surface.queueEvent(()->renderer.enableMovement(enabled));
        });
        root.addView(bottom,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        var indicator=new LiteDirectionView(top,bottom,plan);
        root.addView(indicator,1,new FrameLayout.LayoutParams(-1,-1));
        renderer.indicator=indicator;
        setContentView(root);root.requestApplyInsets();
    }
    private void selectLayer(Button[] buttons,TextView key){
        for(int i=0;i<buttons.length;i++){
            boolean active=i==guideMode.ordinal();
            buttons[i].setSelected(active);
            buttons[i].setBackgroundTintList(android.content.res.ColorStateList.valueOf(active?0xFF80D6C1:0xFF414B54));
            buttons[i].setTextColor(active?0xFF102826:Color.WHITE);
        }
        key.setText(android.text.Html.fromHtml(guideMode.legend(),android.text.Html.FROM_HTML_MODE_COMPACT));
    }
    private Button headerAction(LinearLayout row,String name){
        Button b=new Button(this);b.setAllCaps(false);b.setText(name);b.setTextSize(13);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(2),dp(4),dp(2),dp(4));
        b.setSingleLine(true);b.setAutoSizeTextTypeUniformWithConfiguration(9,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        row.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));return b;
    }
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private TextView label(String s,int size){TextView v=new TextView(this);v.setText(s);v.setTextColor(Color.WHITE);v.setTextSize(size);return v;}
    private void show(String s){if(status!=null)status.setText(s);}
    private boolean hasCamera(){return checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED;}
    private void openSettings(){
        startActivity(new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.fromParts("package",getPackageName(),null)));
    }
    private void askCamera(){
        if(permissionAsked&&!shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)){
            show("Caméra refusée · autorise-la dans les paramètres de l’application.");
            openSettings();
            return;
        }
        permissionAsked=true;requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA_REQUEST);
    }
    private void maybeAskSteps(){
        if(foreground&&hasCamera()&&Build.VERSION.SDK_INT>=29&&poseSource.hardwareAvailable()&&
            !poseSource.hardwareAllowed()&&!stepPermissionAsked){
            stepPermissionAsked=true;
            requestPermissions(new String[]{Manifest.permission.ACTIVITY_RECOGNITION},STEP_REQUEST);
        }
    }
    private void textureReady(SurfaceTexture next){
        if(destroyed){next.release();return;}
        if(texture!=next){
            camera.stop();renderer.optics(null);
            if(texture!=null)texture.release();texture=next;
        }
        if(foreground&&hasCamera())startCamera();
    }
    private void restartCamera(boolean manual){
        if(!foreground||destroyed||!hasCamera()||texture==null)return;
        SessionLog.event("lite.restart","manual",manual);
        if(manual){
            if(recovery.restarting())return;
            recovery.manual();
        }
        if(!manual)camera.preferPreviewOnly();
        camera.stop();renderer.optics(null);
        show("Redémarrage de la caméra…");
        ui.removeCallbacks(reopen);ui.postDelayed(reopen,400);
    }
    private void startCamera(){
        if(!foreground||texture==null||!hasCamera()||camera.running())return;
        recovery.opened(SystemClock.elapsedRealtimeNanos());
        surface.queueEvent(renderer::cameraStreamRestarted);
        renderer.active(true);
        if(!orientationAvailable)show("Aucun capteur d'orientation compatible ; aperçu seulement.");
        camera.start(texture,new LiteCamera.Listener(){
            @Override public void optics(LiteGeometry.Optics optics){renderer.optics(optics);}
            @Override public void error(String message){renderer.cameraError(message);recovery.failed(SystemClock.elapsedRealtimeNanos());show(message+" · touche le statut pour relancer");}
        });
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;ui.removeCallbacks(clock);clock.run();recovery.reset();ui.removeCallbacks(watchdog);ui.postDelayed(watchdog,800);
        orientationAvailable=poseSource.start();
        renderer.displayDegrees(getWindowManager().getDefaultDisplay().getRotation()*90);
        renderer.active(hasCamera());surface.onResume();
        if(!sessionCreated){sessionCreated=true;surface.queueEvent(renderer::resetSession);}
        if(hasCamera()){startCamera();maybeAskSteps();}
        else if(!permissionAsked)askCamera();
        else show("Autorise la caméra via Replacer pour tester.");
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        SessionLog.event("lite.permission","code",code,"result",results);
        if(code==CAMERA_REQUEST){
            if(hasCamera()){if(foreground){renderer.active(true);startCamera();maybeAskSteps();}}else show("Caméra refusée · touche Replacer pour réessayer");
        }else if(code==STEP_REQUEST&&foreground){
            poseSource.refreshStepSensor();
            if(!poseSource.hardwareAllowed())show("Pas refusés · accéléromètre de secours");
        }
    }
    @Override protected void onPause(){
        foreground=false;ui.removeCallbacks(clock);ui.removeCallbacks(watchdog);ui.removeCallbacks(reopen);recovery.reset();renderer.active(false);camera.stop();renderer.optics(null);poseSource.stop();surface.onPause();
        renderer.indicator.update(null);
        super.onPause();
    }
    @Override protected void onDestroy(){
        destroyed=true;ui.removeCallbacks(watchdog);ui.removeCallbacks(reopen);camera.stop();poseSource.stop();
        if(texture!=null){texture.release();texture=null;}
        super.onDestroy();
    }
}
