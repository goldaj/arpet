package fr.arpet.app.simulation;

import android.Manifest;
import fr.arpet.app.R;
import fr.arpet.app.SceneSurface;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import fr.arpet.app.location.ForegroundLocation;
import fr.arpet.app.render.FurQuality;
import fr.arpet.core.GeoFix;
import java.util.Locale;

/** Standalone test scene in the unified app. */
public final class SimulationActivity extends Activity {
    private GLSurfaceView surface;
    private SimulationRenderer renderer;
    private ForegroundLocation location;
    private TextView metrics,gps;
    private Button walkButton,floorButton,viewButton,advanceButton;
    private Spinner animations;
    private SeekBar zoom;
    private boolean walking,floor=true,overview,foreground,gpsRequested,locationBlocked;
    private float lastX;
    private static final int GPS_PERMISSION=41;
    @Override public void onCreate(Bundle bundle){
        super.onCreate(bundle);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF20252B);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        LinearLayout header=row(root);
        TextView title=label("AR Pet · simulation",16);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        android.widget.ToggleButton traces=new android.widget.ToggleButton(this);
        traces.setTextOff(getString(R.string.guides));traces.setTextOn(getString(R.string.guides_on));traces.setText(R.string.guides);
        traces.setAllCaps(false);traces.setTextSize(13);traces.setMinWidth(dp(68));header.addView(traces);
        traces.setOnCheckedChangeListener((button,checked)->surface.queueEvent(()->renderer.guides(checked)));
        Button menu=new Button(this);menu.setText(R.string.menu);menu.setAllCaps(false);menu.setMinWidth(dp(52));header.addView(menu);
        fr.arpet.app.ScreenRecording.attach(this, header);
        menu.setOnClickListener(v->finish());
        TextView hint=label("Test sans ARCore · glissez sur la scène pour tourner",12);
        hint.setPadding(dp(12),0,dp(12),dp(5));root.addView(hint);
        metrics=label("Initialisation…",14);metrics.setPadding(dp(12),dp(3),dp(12),dp(5));root.addView(metrics);
        location=new ForegroundLocation(this);
        surface=new SceneSurface(this,event->{
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN)lastX=event.getX();
            if(event.getActionMasked()==MotionEvent.ACTION_MOVE){
                float dx=event.getX()-lastX;lastX=event.getX();
                surface.queueEvent(()->renderer.orbit(dx));
            }
        },()->surface.queueEvent(()->renderer.orbit(22)));
        surface.setContentDescription("Scène simulée. Activer pour tourner autour du compagnon.");
        surface.setEGLContextClientVersion(2);
        surface.setEGLConfigChooser(8,8,8,8,16,0);surface.setPreserveEGLContextOnPause(true);
        renderer=new SimulationRenderer(s->runOnUiThread(()->{
            if(foreground){metrics.setText(s);refreshGps();}
        }));
        surface.setRenderer(renderer);surface.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        root.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout row1=row(root);
        walkButton=button(row1,"Marcher");walkButton.setOnClickListener(v->{
            walking=!walking;boolean value=walking;walkButton.setText(value?"Arrêter":"Marcher");surface.queueEvent(()->renderer.walking(value));
        });
        advanceButton=button(row1,"+3,5 m");
        advanceButton.setOnClickListener(v->surface.queueEvent(renderer::advance));
        viewButton=button(row1,"Vue large");viewButton.setOnClickListener(v->{
            overview=!overview;boolean value=overview;viewButton.setText(value?"Gros plan":"Vue large");surface.queueEvent(()->renderer.overview(value));
        });
        LinearLayout row2=row(root);
        floorButton=button(row2,"Perdre sol");floorButton.setOnClickListener(v->{
            floor=!floor;boolean value=floor;floorButton.setText(value?"Perdre sol":"Rétablir sol");surface.queueEvent(()->renderer.floor(value));
            controls(true);
        });
        button(row2,"Réinitialiser").setOnClickListener(v->{
            walking=false;floor=true;overview=false;walkButton.setText(R.string.walk);floorButton.setText(R.string.floor_lost);viewButton.setText(R.string.wide_view);
            controls(true);animations.setSelection(0);zoom.setProgress(20);surface.queueEvent(renderer::reset);
        });
        button(row2,"Localisation").setOnClickListener(v->askGps());
        LinearLayout row3=row(root);
        animations=new Spinner(this);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,
            new String[]{"Autonome","Respiration","Clignement","Rebond normal","Rebond rapide","Tassement","Aplatissement"});
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        animations.setAdapter(adapter);
        row3.addView(animations,new LinearLayout.LayoutParams(0,dp(45),1));
        animations.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,android.view.View view,int pos,long id){
                SimulationWorld.Preview p=SimulationWorld.Preview.values()[pos];
                controls(p==SimulationWorld.Preview.AUTO);surface.queueEvent(()->renderer.preview(p));
            }
            @Override public void onNothingSelected(AdapterView<?> parent){}
        });
        TextView zoomLabel=label("Zoom",12);row3.addView(zoomLabel);
        zoom=new SeekBar(this);zoom.setMax(100);zoom.setProgress(20);row3.addView(zoom,new LinearLayout.LayoutParams(0,dp(42),1));
        zoom.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar s,int progress,boolean user){double z=.65+progress*.0175;surface.queueEvent(()->renderer.zoom(z));}
            @Override public void onStartTrackingTouch(SeekBar s){}
            @Override public void onStopTrackingTouch(SeekBar s){}
        });
        LinearLayout row4=row(root);
        TextView furLabel=label("Pelage",12);furLabel.setPadding(dp(8),0,dp(8),0);row4.addView(furLabel);
        Spinner quality=new Spinner(this);
        FurQuality[] levels=FurQuality.values();
        String[] names=new String[levels.length];
        for(int i=0;i<levels.length;i++)names[i]=levels[i].label;
        ArrayAdapter<String> qualityAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);
        qualityAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        quality.setAdapter(qualityAdapter);quality.setSelection(FurQuality.DEFAULT.ordinal());
        row4.addView(quality,new LinearLayout.LayoutParams(0,dp(43),1));
        quality.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,android.view.View view,int pos,long id){
                FurQuality level=levels[pos];surface.queueEvent(()->renderer.quality(level));
            }
            @Override public void onNothingSelected(AdapterView<?> parent){}
        });
        gps=label("Localisation facultative · aucune coordonnée enregistrée",11);
        gps.setPadding(dp(12),dp(2),dp(12),dp(6));root.addView(gps);
        setContentView(root);root.requestApplyInsets();
    }
    private void controls(boolean auto){
        walkButton.setEnabled(auto&&floor);advanceButton.setEnabled(auto&&floor);
        floorButton.setEnabled(auto);viewButton.setEnabled(auto);
    }
    private int dp(int value){return (int)(value*getResources().getDisplayMetrics().density+.5f);}
    private TextView label(String text,int sp){
        TextView v=new TextView(this);v.setText(text);v.setTextSize(sp);v.setTextColor(Color.WHITE);return v;
    }
    private LinearLayout row(LinearLayout root){
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(dp(4),0,dp(4),0);
        root.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;
    }
    private Button button(LinearLayout row,String text){
        Button b=new Button(this);b.setText(text);b.setTextSize(12);b.setAllCaps(false);
        row.addView(b,new LinearLayout.LayoutParams(0,dp(46),1));return b;
    }
    private boolean hasGps(){
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    private void askGps(){
        gpsRequested=true;
        if(hasGps()&&location.state()==ForegroundLocation.State.DISABLED)
            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        else if(hasGps()){location.start();refreshGps();}
        else if(locationBlocked)startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package",getPackageName(),null)));
        else requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION},GPS_PERMISSION);
    }
    private void refreshGps(){
        if(!gpsRequested)return;
        if(!hasGps()){
            gps.setText(locationBlocked ? "Accès refusé · Localisation ouvre les réglages de l’application."
                    : "Accès refusé · la simulation fonctionne sans localisation.");
            return;
        }
        GeoFix fix=location.latest();
        if(fix==null){
            gps.setText(switch(location.state()){
                case DISABLED -> "Localisation désactivée · touchez Localisation pour ouvrir les réglages.";
                case UNAVAILABLE -> "Source de localisation indisponible · touchez Localisation pour réessayer.";
                case DENIED -> "Accès à la localisation refusé.";
                default -> "Localisation en attente…";
            });
            return;
        }
        String source=fix.source()==GeoFix.Source.GPS?"GPS":"Réseau";
        long age=SystemClock.elapsedRealtime()-fix.elapsedMillis();
        String quality=age<0||age>15000?"ancienne":fix.accuracyMetres()>100?"imprécise":"récente";
        gps.setText(String.format(Locale.FRANCE,"%s · mesure %s · ±%.0f m · %d s",
                source,quality,fix.accuracyMetres(),Math.max(0,age)/1000));
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==GPS_PERMISSION){
            locationBlocked=results.length>0&&!hasGps()&&!shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION);
            if(foreground){location.start();refreshGps();}
        }
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;surface.onResume();surface.queueEvent(renderer::resumeClock);
        if(gpsRequested&&hasGps())location.start();
    }
    @Override protected void onPause(){
        foreground=false;location.stop();surface.onPause();super.onPause();
    }
}
