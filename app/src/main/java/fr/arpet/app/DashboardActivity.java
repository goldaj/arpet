package fr.arpet.app;

import android.app.Activity;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.ar.core.ArCoreApk;
import fr.arpet.app.lite.LiteActivity;
import fr.arpet.app.simulation.SimulationActivity;

/** Single launcher. No camera, location, motion sensor or GL session before mode selection. */
public final class DashboardActivity extends Activity {
    private static final int BG=0xFF171D22, PANEL=0xFF252E35, ACCENT=0xFF85D5BD;
    private Button arButton;
    private TextView arStatus;
    private boolean foreground,launching;
    private int checks,generation;
    private Runnable pendingCheck;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
            i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(26),dp(20),dp(20));scroll.addView(root,new ScrollView.LayoutParams(-1,-2));
        LinearLayout header=new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);root.addView(header);
        ImageView emblem=new ImageView(this);
        emblem.setImageResource(R.mipmap.ic_launcher);
        emblem.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        header.addView(emblem,new LinearLayout.LayoutParams(dp(58),dp(58)));
        LinearLayout names=new LinearLayout(this);names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(13),0,0,0);
        header.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        TextView tag=label("TEST  ·  "+SessionLog.installedVersion(),12,ACCENT);names.addView(tag);
        TextView title=label("AR Pet",34,Color.WHITE);title.setTypeface(null,Typeface.BOLD);
        names.addView(title);gap(root,8);root.addView(label("Choisis un mode avant de lancer le compagnon.",16,0xFFC1CED2));
        ScreenRecording.attach(this, root);
        gap(root,12);
        LinearLayout lite=panel(root);
        heading(lite,"AR Lite","Caméra réelle · compatible sans ARCore");
        lite.addView(label("Caméra requise · autorisation des pas facultative. Placement tactile en mode fixe. Le suivi du sol reste estimé.",14,0xFFD4DCDD));
        action(lite,"Ouvrir AR Lite",()->open(LiteActivity.class),true);
        gap(root,12);
        LinearLayout sim=panel(root);
        heading(sim,"Simulation","Scène 3D · sans caméra");
        sim.addView(label("Animations, pelage et promenade. Localisation uniquement sur demande.",14,0xFFD4DCDD));
        action(sim,"Ouvrir la simulation",()->open(SimulationActivity.class),false);
        gap(root,12);
        LinearLayout ar=panel(root);
        heading(ar,"ARCore","Réalité augmentée native");
        ar.addView(label("Caméra requise · localisation facultative pour le diagnostic. Le placement repose sur le sol détecté.",14,0xFFD4DCDD));
        arStatus=label("Vérification de la compatibilité…",14,0xFFC1CED2);ar.addView(arStatus);
        arButton=action(ar,"Ouvrir ARCore",()->open(MainActivity.class),false);
        arButton.setEnabled(false);
        action(ar,"Revérifier la compatibilité",()->checkAgain(),false);
        gap(root,12);
        LinearLayout diagnostics=panel(root);
        heading(diagnostics,"Journaux de session","Mesures automatiques · conservées sur ce téléphone");
        diagnostics.addView(label(android.os.Build.VERSION.SDK_INT>=29?
            "Un fichier .jsonl.gz par lancement dans Téléchargements/ARPet. Les vidéos sont dans Films/ARPet. Le nom contient le même identifiant de session.":
            "Journaux dans Android/data/fr.arpet.app/files/Documents. Vidéos dans Films/ARPet.",14,0xFFD4DCDD));
        diagnostics.addView(label("Après une prise, tu peux envoyer la vidéo et son journal de mesures ensemble. Le journal ne contient ni images ni coordonnées GPS.",13,0xFFC1CED2));
        action(diagnostics,"Vidéos, journaux et Drive",()->ScreenRecording.videoSettings(this),false);
        if(android.os.Build.VERSION.SDK_INT>=29)
            action(diagnostics,"Partager le journal en cours",this::shareLog,false);
        gap(root,20);root.addView(label("Build de développement · un seul compagnon, trois modes.\nRetour Android pour changer de mode.",12,0xFF9BACB3));
        setContentView(scroll);scroll.requestApplyInsets();
    }
    private void shareLog(){
        android.net.Uri uri=SessionLog.file();
        if(uri!=null&&SessionLog.enabled()){
            Intent send=new Intent(Intent.ACTION_SEND).setType("application/gzip")
                .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try{startActivity(Intent.createChooser(send,"Partager le journal AR Pet"));return;}
            catch(ActivityNotFoundException ignored){}
        }
        android.widget.Toast.makeText(this,"Journal indisponible pour le moment.",android.widget.Toast.LENGTH_SHORT).show();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(String t,int size,int color){
        TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);return v;
    }
    private void gap(LinearLayout root,int n){root.addView(new android.view.View(this),new LinearLayout.LayoutParams(1,dp(n)));}
    private LinearLayout panel(LinearLayout root){
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),dp(15),dp(16),dp(12));
        GradientDrawable background=new GradientDrawable();background.setColor(PANEL);background.setCornerRadius(dp(14));
        box.setBackground(background);root.addView(box,new LinearLayout.LayoutParams(-1,-2));return box;
    }
    private void heading(LinearLayout root,String title,String subtitle){
        TextView v=label(title,21,Color.WHITE);v.setTypeface(null,Typeface.BOLD);root.addView(v);
        root.addView(label(subtitle,13,ACCENT));gap(root,8);
    }
    private Button action(LinearLayout root,String text,Runnable run,boolean primary){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setGravity(Gravity.CENTER);
        if(primary){b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));b.setTextColor(BG);}
        b.setMinHeight(dp(48));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);root.addView(b,p);
        b.setOnClickListener(v->run.run());return b;
    }
    private void open(Class<? extends Activity> mode){
        if(!foreground||launching)return;
        launching=true;
        try {
            startActivity(new Intent(this,mode));
        } catch(ActivityNotFoundException|SecurityException ex){
            launching=false;
            android.widget.Toast.makeText(this,"Mode indisponible sur cet appareil.",android.widget.Toast.LENGTH_SHORT).show();
        }
    }
    private void cancelCheck(){
        if(pendingCheck!=null)arStatus.removeCallbacks(pendingCheck);
        pendingCheck=null;
        generation++;
    }
    private void checkAgain(){cancelCheck();checks=0;check(generation);}
    private void check(int token){
        if(!foreground||token!=generation)return;
        arButton.setEnabled(false);
        try{
            ArCoreApk.Availability a=ArCoreApk.getInstance().checkAvailability(this);
            SessionLog.event("menu.arcore","availability",a);
            if(a.isSupported()){
                arStatus.setText(a==ArCoreApk.Availability.SUPPORTED_INSTALLED?
                    "Compatible · service ARCore installé":"Compatible · installation ou mise à jour si nécessaire");
                arButton.setEnabled(true);
            }else if(a.isTransient()&&checks++<20){
                arStatus.setText("Vérification de la compatibilité…");
                pendingCheck=()->check(token);
                arStatus.postDelayed(pendingCheck,300);
            }else if(a==ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE){
                arStatus.setText("Non compatible sur cet appareil. Lite et Simulation restent disponibles.");
            }else arStatus.setText("Compatibilité non confirmée. Réessaie si nécessaire.");
        }catch(RuntimeException|LinkageError e){arStatus.setText("ARCore indisponible. Lite et Simulation restent disponibles.");}
    }
    @Override protected void onResume(){super.onResume();foreground=true;launching=false;checkAgain();}
    @Override protected void onPause(){foreground=false;cancelCheck();super.onPause();}
}
