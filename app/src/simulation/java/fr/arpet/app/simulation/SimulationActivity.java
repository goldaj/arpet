package fr.arpet.app.simulation;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowInsets;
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

/** Test harness only; the AR flavor does not include this activity or its controls. */
public final class SimulationActivity extends Activity {
    private GLSurfaceView surface;
    private SimulationRenderer renderer;
    private ForegroundLocation location;
    private TextView metrics,gps;
    private Button walkButton,floorButton,viewButton;
    private Spinner animations;
    private SeekBar zoom;
    private boolean walking,floor=true,overview,foreground,gpsRequested;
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
        TextView title=label("AR Pet · simulation",19);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Button menu=new Button(this);menu.setText("Menu");menu.setAllCaps(false);header.addView(menu);
        menu.setOnClickListener(v->finish());
        TextView hint=label("Test sans ARCore · glissez sur la scène pour tourner",12);
        hint.setPadding(dp(12),0,dp(12),dp(5));root.addView(hint);
        metrics=label("Initialisation…",14);metrics.setPadding(dp(12),dp(3),dp(12),dp(5));root.addView(metrics);
        location=new ForegroundLocation(this);
        surface=new GLSurfaceView(this);surface.setEGLContextClientVersion(2);
        surface.setEGLConfigChooser(8,8,8,8,16,0);surface.setPreserveEGLContextOnPause(true);
        renderer=new SimulationRenderer(s->runOnUiThread(()->{
            if(foreground){metrics.setText(s);refreshGps();}
        }));
        surface.setRenderer(renderer);surface.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        surface.setOnTouchListener((v,event)->{
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN){lastX=event.getX();return true;}
            if(event.getActionMasked()==MotionEvent.ACTION_MOVE){
                float dx=event.getX()-lastX;lastX=event.getX();surface.queueEvent(()->renderer.orbit(dx));return true;
            }
            if(event.getActionMasked()==MotionEvent.ACTION_UP){v.performClick();return true;}
            return true;
        });
        root.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout row1=row(root);
        walkButton=button(row1,"Marcher");walkButton.setOnClickListener(v->{
            walking=!walking;boolean value=walking;walkButton.setText(value?"Arrêter":"Marcher");surface.queueEvent(()->renderer.walking(value));
        });
        button(row1,"+3,5 m").setOnClickListener(v->surface.queueEvent(renderer::advance));
        viewButton=button(row1,"Vue large");viewButton.setOnClickListener(v->{
            overview=!overview;boolean value=overview;viewButton.setText(value?"Gros plan":"Vue large");surface.queueEvent(()->renderer.overview(value));
        });
        LinearLayout row2=row(root);
        floorButton=button(row2,"Perdre sol");floorButton.setOnClickListener(v->{
            floor=!floor;boolean value=floor;floorButton.setText(value?"Perdre sol":"Rétablir sol");surface.queueEvent(()->renderer.floor(value));
        });
        button(row2,"Réinitialiser").setOnClickListener(v->{
            walking=false;floor=true;overview=false;walkButton.setText("Marcher");floorButton.setText("Perdre sol");viewButton.setText("Vue large");
            animations.setSelection(0);zoom.setProgress(20);surface.queueEvent(renderer::reset);
        });
        button(row2,"GPS réel").setOnClickListener(v->askGps());
        LinearLayout row3=row(root);
        animations=new Spinner(this);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,
            new String[]{"Autonome","Respiration","Clignement","Rebond normal","Rebond rapide","Tassement","Aplatissement"});
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        animations.setAdapter(adapter);
        row3.addView(animations,new LinearLayout.LayoutParams(0,dp(45),1));
        animations.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,android.view.View view,int pos,long id){
                SimulationWorld.Preview p=SimulationWorld.Preview.values()[pos];surface.queueEvent(()->renderer.preview(p));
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
        gps=label("GPS : optionnel, aucune coordonnée enregistrée",11);
        gps.setPadding(dp(12),dp(2),dp(12),dp(6));root.addView(gps);
        setContentView(root);root.requestApplyInsets();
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
        if(hasGps()){location.start();refreshGps();}
        else requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION},GPS_PERMISSION);
    }
    private void refreshGps(){
        if(!gpsRequested||!hasGps()){gps.setText("GPS : optionnel, bouton pour activer");return;}
        GeoFix fix=location.latest();
        gps.setText(fix==null?"GPS : recherche…":String.format(Locale.FRANCE,"GPS : précision %.0f m · %s",fix.accuracyMetres(),
            fix.usable(SystemClock.elapsedRealtime(),15000,100)?"contexte disponible":"signal ancien/imprécis"));
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==GPS_PERMISSION&&foreground&&hasGps()){location.start();refreshGps();}
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;surface.onResume();surface.queueEvent(renderer::resumeClock);
        if(gpsRequested&&hasGps())location.start();
    }
    @Override protected void onPause(){
        foreground=false;location.stop();surface.onPause();super.onPause();
    }
}
