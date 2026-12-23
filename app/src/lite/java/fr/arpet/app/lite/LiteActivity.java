package fr.arpet.app.lite;

import android.Manifest;
import fr.arpet.app.R;
import fr.arpet.app.SceneSurface;
import fr.arpet.app.SessionLog;
import fr.arpet.app.SceneSettings;
import fr.arpet.app.Ui;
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
import android.widget.ImageButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Lite camera experience. UI commands are serialized on the GL thread. */
public final class LiteActivity extends Activity implements fr.arpet.app.ScreenRecording.VisitHost {
    private static final int CAMERA_REQUEST=63, STEP_REQUEST=64;
    private GLSurfaceView surface;
    private LiteRenderer renderer;
    private LiteMapView plan;
    private StepPoseSource poseSource;
    private LiteCamera camera;
    private SurfaceTexture texture;
    private TextView status,title,smallClock,key;
    private ImageButton clearView;
    private LinearLayout visitBar;
    private Button currentPlace,changePlace;
    private String quickPlace="";
    private boolean readingPlan;
    private final Runnable updatePlace=new Runnable(){
        @Override public void run(){
            if(!foreground||destroyed)return;
            var memory=renderer.spatial.perception;
            var state=memory.visit();
            boolean show=!clear&&panel.placeAvailable()&&!panel.expanded()&&state.ready();
            visitBar.setVisibility(show?View.VISIBLE:View.GONE);
            if(show){
                var info=memory.places();
                long now=SystemClock.elapsedRealtimeNanos();
                var archive=memory.geometry();
                boolean proven=state.recent(now);
                boolean aligned=archive.aligned()&&now>=archive.stamp()&&now-archive.stamp()<=1300_000_000L;
                quickPlace=proven?state.recognized():"";
                if(quickPlace.isEmpty()&&info.length==1)quickPlace=info[0].name();
                boolean assigned=!state.selected().isEmpty();
                String label=aligned?"Recalé":proven&&state.recognized().equals(state.selected())?"Reconnu":"Choisi";
                boolean fresh=archive.stamp()>0&&now>=archive.stamp()&&now-archive.stamp()<=2300_000_000L;
                boolean relief=fresh&&archive.lastDepth()>0&&now-archive.lastDepth()<=3200_000_000L;
                String rate=assigned?memory.rate(now):"";
                String cue=readingPlan?"Lecture…":!rate.isEmpty()?"3D · "+rate:
                    !fresh?"Cadre le sol":!relief?"Décale-toi":"Plan 3D";
                String text=assigned?label+" · "+state.selected()+" · "+cue:
                    quickPlace.isEmpty()?"Lieu · Choisir":(proven?"Reconnu · ":"Choisir · ")+quickPlace;
                if(!text.contentEquals(currentPlace.getText())){
                    currentPlace.setText(text);
                    currentPlace.setContentDescription(assigned?"Ouvrir le plan 3D de "+state.selected()+
                        (rate.isEmpty()?". "+cue:". "+rate.replace("mes./s","mesures par seconde sur les trois dernières secondes")):text);
                }
                String change=assigned?"Changer":quickPlace.isEmpty()?"+ Nouveau":"Autre lieu";
                if(!change.contentEquals(changePlace.getText()))changePlace.setText(change);
            }
            ui.postDelayed(this,650);
        }
    };
    /** Read-only entry point. No Activity launch, camera or sensor here. */
    public static void maps(android.app.Activity activity){PlaceDialog.library(activity);}
    private static final int ORIGINAL=65;
    void chooseOriginal(){
        var pick=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("video/mp4");
        try{startActivityForResult(pick,ORIGINAL);}
        catch(android.content.ActivityNotFoundException e){show("Aucun sélecteur de fichiers disponible");}
    }
    @Override protected void onActivityResult(int request,int result,android.content.Intent data){
        super.onActivityResult(request,result,data);
        if(request==ORIGINAL&&result==RESULT_OK&&data!=null&&data.getData()!=null&&
                "content".equals(data.getData().getScheme()))renderer.spatial.perception.restore(data.getData());
    }
    private void pickPlace(boolean end,Runnable resume){
        var memory=renderer.spatial.perception;
        PlaceDialog.choose(this,memory,end,name->{
            memory.remember(name);
            memory.visitComplete(()->{if(!destroyed)resume.run();});
        },resume);
    }
    private boolean unassigned(){
        var s=renderer.spatial.perception.visit();
        return panel.placeAvailable()&&s.ready()&&s.selected().isEmpty()&&(s.views()>0||s.metricDraft()>0);
    }
    @Override public boolean beforeVideoDelivery(Runnable resume){
        if(!panel.placeAvailable()||!renderer.spatial.perception.visit().selected().isEmpty())return false;
        pickPlace(true,resume);return true;
    }
    private void exitScene(){
        if(unassigned())pickPlace(true,this::finish);
        else finish();
    }
    private boolean clear,mapAtEnd;
    private void labelView(){
        String action=clear?"Rétablir les commandes":"Dégager la vue";
        clearView.setContentDescription(action);clearView.setTooltipText(action);
        clearView.setImageResource(clear?R.drawable.ic_show_tools:R.drawable.ic_clear_view);
        Ui.surface(clearView,clear?Ui.GLASS:0x11FFFFFF,24);
    }
    private void updateLegend(){
        if(key!=null)key.setVisibility(!clear&&showGuides&&details&&(panel==null||!panel.expanded())?View.VISIBLE:View.GONE);
        if(status!=null)status.requestLayout();
    }
    private LitePanel panel;
    private SceneSettings prefs;
    private final Runnable clock=new Runnable(){
        @Override public void run(){
            if(!showGuides||!foreground||destroyed)return;
            long tenths=SessionLog.elapsedMs()/100;
            if(guideMode.map)plan.update(renderer.plan);
            (clear?smallClock:title).setText(getString(R.string.elapsed,tenths/10,tenths%10));
            ui.postDelayed(this,100);
        }
    };
    private TraceMode guideMode=TraceMode.ALL;
    private boolean foreground,destroyed,permissionAsked,orientationAvailable,stepPermissionAsked;
    private boolean sessionCreated,details,showGuides;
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
    private PetTouch pressed;
    @Override public void onCreate(Bundle bundle){
        super.onCreate(bundle);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout top=new LinearLayout(this),bottom=new LinearLayout(this);
        FrameLayout root=new FrameLayout(this){
            @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
                super.onLayout(changed,l,t,r,b);
                if(renderer==null||surface==null)return;
                boolean map=plan.getVisibility()==VISIBLE;
                int lower=bottom.getVisibility()==GONE?surface.getBottom():bottom.getTop();
                if(map){
                    var dial=TraceMode.dial(top.getBottom(),lower,plan.getMeasuredWidth(),dp(6));
                    boolean right=mapAtEnd!=(getLayoutDirection()==LAYOUT_DIRECTION_RTL);
                    int left=right?surface.getRight()-dp(10)-dial.size():surface.getLeft()+dp(10);
                    plan.layout(left,dial.top(),left+dial.size(),dial.top()+dial.size());
                }
                int x=surface.getLeft(),y=surface.getTop();
                renderer.safeRegion(surface.getWidth(),top.getBottom()-y,lower-y,
                    map?plan.getLeft()-x:0,map?plan.getTop()-y:0,map?plan.getRight()-x:0,map?plan.getBottom()-y:0);
            }
        };
        root.setBackgroundColor(Color.BLACK);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;
        });
        poseSource=new StepPoseSource(this);camera=new LiteCamera(this);
        CompanionEffects effects=new CompanionEffects(this);
        surface=new SceneSurface(this,event->{
            switch(event.getActionMasked()){
                case MotionEvent.ACTION_DOWN -> {
                    touchStartX=event.getX();touchStartY=event.getY();pressed=effects.drawn();
                }
                case MotionEvent.ACTION_UP -> {
                    surface.queueEvent(renderer.gesture(pressed,touchStartX,touchStartY,event.getX(),event.getY(),
                        surface.getWidth(),surface.getHeight(),dp(18),dp(26)));
                    pressed=null;
                }
                case MotionEvent.ACTION_CANCEL -> pressed=null;
            }
        },()->{
            var star=effects.drawn();
            if(star!=null&&star.playing()){
                if(star.ready())surface.queueEvent(renderer.gesture(star,star.starX(),star.starY(),star.starX(),star.starY(),
                    surface.getWidth(),surface.getHeight(),dp(18),dp(26)));
            }else surface.queueEvent(()->renderer.command(LiteInteraction.Command.CUDDLE));
        });
        surface.setEGLContextClientVersion(2);surface.setEGLConfigChooser(8,8,8,8,16,0);
        surface.setPreserveEGLContextOnPause(true);
        renderer=new LiteRenderer(this,poseSource,camera.exposures,camera.luma,t->runOnUiThread(()->textureReady(t)),
            text->runOnUiThread(()->{if(foreground&&!destroyed)show(text);}));
        prefs=new SceneSettings(this);
        poseSource.stride(prefs.stride());
        renderer.assist.enable(prefs.assisted());
        surface.setRenderer(renderer);surface.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        root.addView(surface,new FrameLayout.LayoutParams(-1,-1));
        plan=new LiteMapView(this);
        plan.setTooltipText("Changer la carte de côté");
        plan.setOnClickListener(v->{
            mapAtEnd=!mapAtEnd;root.requestLayout();
            SessionLog.event("lite.mapSide","end",mapAtEnd,"clear",clear);
        });
        int diameter=Math.min(dp(132),getResources().getDisplayMetrics().widthPixels/3);
        var mapLayout=new FrameLayout.LayoutParams(diameter,diameter,Gravity.START|Gravity.CENTER_VERTICAL);
        mapLayout.setMarginStart(dp(10));root.addView(plan,mapLayout);
        root.addView(effects,new FrameLayout.LayoutParams(-1,-1));
        surface.setContentDescription("Compagnon. Activer pour le caresser ou attraper une étoile pendant le jeu.");
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(dp(9),dp(3),dp(5),dp(8));top.setBackground(Ui.round(this,Ui.GLASS,22));top.setClickable(true);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);top.addView(header);
        clearView=new ImageButton(this);
        clearView.setPadding(0,0,0,0);labelView();
        header.addView(clearView,new LinearLayout.LayoutParams(dp(48),dp(48)));
        var leftSpace=Ui.share(header,new View(this),1,1);leftSpace.setVisibility(View.GONE);
        smallClock=label("",13);smallClock.setTextColor(Ui.LIGHT);
        smallClock.setBackground(Ui.round(this,Ui.GLASS,18));Ui.pad(smallClock,10,5);
        smallClock.setGravity(Gravity.CENTER);smallClock.setVisibility(View.GONE);Ui.fit(smallClock,10,13);
        header.addView(smallClock,new LinearLayout.LayoutParams(dp(90),dp(32)));
        var rightSpace=Ui.share(header,new View(this),1,1);rightSpace.setVisibility(View.GONE);
        Button stats=headerAction(header,"Mesures");
        stats.setOnClickListener(v->{
            details=!details;boolean open=details;
            stats.setText(open?"Réduire":"Mesures");
            updateLegend();
            surface.queueEvent(()->renderer.diagnostics(open));
        });
        Button traces=headerAction(header,"Tracés");
        Button menu=headerAction(header,"Menu");
        fr.arpet.app.ScreenRecording.attach(this, header);
        menu.setOnClickListener(v->exitScene());
        LinearLayout filters=Ui.row(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(filters);
        TraceMode[] modes=TraceMode.values();
        Button[] layers=new Button[modes.length];
        for(var mode:modes)layers[mode.ordinal()]=headerAction(filters,mode.label);
        title=label("",13);title.setGravity(Gravity.CENTER);Ui.fit(title,9,13);
        Ui.share(filters,title,44,.90f);
        filters.setVisibility(View.GONE);
        key=label("",11);
        key.setVisibility(View.GONE);top.addView(key);
        for(int i=0;i<layers.length;i++){
            TraceMode choice=modes[i];
            var button=layers[i];
            button.getLayoutParams().height=dp(44);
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
            if(enabled)clock.run();
            traces.setText(enabled?"Masquer":"Tracés");
            updateLegend();
            status.requestLayout();
            filters.setVisibility(enabled?View.VISIBLE:View.GONE);
            TraceMode choice=guideMode;
            surface.queueEvent(()->renderer.guides(enabled,choice));
        });
        ScrollView messages=new ScrollView(this){
            @Override protected void onMeasure(int w,int h){
                int max=getResources().getDisplayMetrics().heightPixels/(panel!=null&&panel.expanded()?12:showGuides?6:3);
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
        messages.setPadding(dp(5),dp(1),dp(8),dp(2));
        top.addView(messages,new LinearLayout.LayoutParams(-1,-2));
        status.setOnClickListener(v->{
            if(!foreground)return;
            if(!hasCamera()){askCamera();return;}
            long last=renderer.lastCameraImage();
            if(last<0||SystemClock.elapsedRealtimeNanos()-last>1_500_000_000L||!camera.running()||status.getText().toString().startsWith("Aperçu interrompu"))
                restartCamera(true);
        });
        visitBar=Ui.row(this);visitBar.setVisibility(View.GONE);top.addView(visitBar);
        currentPlace=Ui.chip(visitBar,"Lieu · Choisir",39,14);
        changePlace=Ui.chip(visitBar,"Autre lieu",39,13);
        ((LinearLayout.LayoutParams)currentPlace.getLayoutParams()).weight=2.1f;
        Ui.tint(currentPlace,Ui.INK,Ui.GREEN,15);Ui.fit(currentPlace,10,14);
        currentPlace.setOnClickListener(v->{
            var memory=renderer.spatial.perception;
            var name=memory.visit().selected();
            if(!name.isEmpty()){
                if(readingPlan)return;
                readingPlan=true;
                memory.plan(name,null,room->{
                    readingPlan=false;
                    if(!destroyed&&foreground&&room!=null&&memory.visit().selected().equals(name))
                        RoomViewer.open(this,name,room,memory::plan);
                });
            }else if(!quickPlace.isEmpty())memory.remember(quickPlace);
            else pickPlace(false,()->{});
        });
        changePlace.setOnClickListener(v->pickPlace(false,()->{}));
        var topFrame=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);
        topFrame.setMargins(dp(10),dp(8),dp(10),0);root.addView(top,topFrame);
        panel=new LitePanel(bottom,renderer,poseSource,surface::queueEvent,this::recenter,this::steps,effects);
        panel.onExpansion=this::updateLegend;
        var bottomFrame=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        bottomFrame.setMargins(dp(10),0,dp(10),dp(9));root.addView(bottom,bottomFrame);
        var indicator=new LiteDirectionView(top,bottom,plan);
        root.addView(indicator,1,new FrameLayout.LayoutParams(-1,-1));
        renderer.indicator=indicator;
        clearView.setOnClickListener(v->{
            clear=!clear;
            labelView();
            if(clear)visitBar.setVisibility(View.GONE);
            int normal=clear?View.GONE:View.VISIBLE;
            stats.setVisibility(normal);traces.setVisibility(normal);menu.setVisibility(normal);
            messages.setVisibility(normal);bottom.setVisibility(normal);
            filters.setVisibility(!clear&&showGuides?View.VISIBLE:View.GONE);
            top.setBackground(clear?null:Ui.round(this,Ui.GLASS,22));
            top.setClickable(!clear);
            leftSpace.setVisibility(clear?View.VISIBLE:View.GONE);
            rightSpace.setVisibility(clear?View.VISIBLE:View.GONE);
            smallClock.setVisibility(clear&&showGuides?View.VISIBLE:View.GONE);
            updateLegend();
            ui.removeCallbacks(clock);clock.run();indicator.invalidate();
            // The camera surface, recording button and existing draw state
            // stay mounted. Do not pause or change tracking for a UI toggle.
            SessionLog.event("lite.clearView","enabled",clear,"traces",showGuides,"mode",guideMode.code,
                "measurements",details,"settings",panel.expanded());
        });
        setContentView(root);root.requestApplyInsets();
    }
    private void recenter(){
        if(!foreground)return;
        if(!hasCamera()){askCamera();return;}
        if(!orientationAvailable)orientationAvailable=poseSource.start();
        surface.queueEvent(renderer.recenterAction());
        if(!camera.running()&&!recovery.restarting())restartCamera(true);
    }
    private void steps(){
        if(!poseSource.hardwareAvailable())show("Pas estimés par l’accéléromètre");
        else if(poseSource.hardwareAllowed()){poseSource.refreshStepSensor();show("Capteur de pas autorisé");}
        else if(stepPermissionAsked&&!shouldShowRequestPermissionRationale(Manifest.permission.ACTIVITY_RECOGNITION)){
            openSettings();
        }else{
            stepPermissionAsked=true;
            requestPermissions(new String[]{Manifest.permission.ACTIVITY_RECOGNITION},STEP_REQUEST);
        }
    }
    @Override public void onBackPressed(){
        if(clear){clearView.performClick();return;}
        if(panel!=null&&panel.expanded()){panel.expand(false);return;}
        if(renderer.seekingPaper){surface.queueEvent(renderer::cancelPaper);return;}
        if(showGuides||details){
            showGuides=details=false;
            surface.queueEvent(()->{renderer.guides(false,guideMode);renderer.diagnostics(false);});
        }
        exitScene();
    }
    private void selectLayer(Button[] buttons,TextView key){
        for(int i=0;i<buttons.length;i++){
            boolean active=i==guideMode.ordinal();
            buttons[i].setSelected(active);
            Ui.tint(buttons[i],active?Ui.INK:Ui.LIGHT,active?Ui.GREEN:0x10000000,14);
        }
        key.setText(android.text.Html.fromHtml(guideMode.legend(),android.text.Html.FROM_HTML_MODE_COMPACT));
    }
    private Button headerAction(LinearLayout row,String name){
        return Ui.chip(row,name,48,13);
    }
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private TextView label(String s,int size){TextView v=new TextView(this);v.setText(s);v.setTextColor(Color.WHITE);v.setTextSize(size);return v;}
    private void show(String s){
        if(clear&&(!hasCamera()||!camera.running()||s.startsWith("Aperçu interrompu")))clearView.performClick();
        if(status!=null)status.setText(s);
    }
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
        if(!orientationAvailable)show("Orientation indisponible · aperçu caméra uniquement.");
        camera.start(texture,new LiteCamera.Listener(){
            @Override public void optics(LiteGeometry.Optics optics){renderer.optics(optics);}
            @Override public void error(String message){renderer.cameraError(message);recovery.failed(SystemClock.elapsedRealtimeNanos());show(message+" · touche le statut pour relancer");}
        });
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;ui.removeCallbacks(clock);clock.run();recovery.reset();ui.removeCallbacks(watchdog);ui.postDelayed(watchdog,800);
        ui.removeCallbacks(updatePlace);updatePlace.run();
        orientationAvailable=poseSource.start();
        renderer.displayDegrees(getWindowManager().getDefaultDisplay().getRotation()*90);
        renderer.active(hasCamera());surface.onResume();
        if(!sessionCreated){
            sessionCreated=true;
            double initial=prefs.height();
            boolean walk=prefs.free();
            surface.queueEvent(()->{
                renderer.cameraHeight(initial);
                renderer.enableMovement(walk);
                renderer.resetSession();
            });
        }
        if(hasCamera()){startCamera();maybeAskSteps();}
        else if(!permissionAsked)askCamera();
        else show("Autorise la caméra avec Replacer.");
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
        foreground=false;ui.removeCallbacks(updatePlace);ui.removeCallbacks(clock);ui.removeCallbacks(watchdog);ui.removeCallbacks(reopen);recovery.reset();renderer.active(false);camera.stop();renderer.optics(null);poseSource.stop();surface.onPause();
        renderer.spatial.reset();
        renderer.indicator.update(null,0);
        super.onPause();
    }
    @Override protected void onDestroy(){
        destroyed=true;ui.removeCallbacks(watchdog);ui.removeCallbacks(reopen);camera.stop();poseSource.stop();
        if(renderer!=null)renderer.spatial.perception.close();
        if(texture!=null){texture.release();texture=null;}
        super.onDestroy();
    }
}
