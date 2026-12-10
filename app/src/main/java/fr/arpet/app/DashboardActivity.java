package fr.arpet.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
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
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
            i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(26),dp(20),dp(20));scroll.addView(root,new ScrollView.LayoutParams(-1,-2));
        TextView tag=label("ENVIRONNEMENT DE TEST",12,ACCENT);root.addView(tag);
        TextView title=label("AR Pet",34,Color.WHITE);title.setTypeface(null,Typeface.BOLD);
        root.addView(title);root.addView(label("Choisis un mode avant de lancer le compagnon.",16,0xFFC1CED2));
        gap(root,24);
        LinearLayout lite=panel(root);
        heading(lite,"AR Lite","Caméra réelle · compatible sans ARCore");
        lite.addView(label("Suivi par capteurs, Vision facultative, mode fixe et placement tactile.",14,0xFFD4DCDD));
        action(lite,"Ouvrir AR Lite",()->open(LiteActivity.class),true);
        gap(root,12);
        LinearLayout sim=panel(root);
        heading(sim,"Simulation","Scène 3D · sans caméra");
        sim.addView(label("Animations, comportement, pelage, promenade et tests de perte du sol.",14,0xFFD4DCDD));
        action(sim,"Ouvrir la simulation",()->open(SimulationActivity.class),false);
        gap(root,12);
        LinearLayout ar=panel(root);
        heading(ar,"ARCore","Réalité augmentée native");
        arStatus=label("Vérification de la compatibilité…",14,0xFFC1CED2);ar.addView(arStatus);
        arButton=action(ar,"Ouvrir ARCore",()->open(MainActivity.class),false);
        arButton.setEnabled(false);
        action(ar,"Revérifier la compatibilité",()->checkAgain(),false);
        gap(root,20);root.addView(label("Build de développement · un seul compagnon, trois modes.\nRetour Android pour changer de mode.",12,0xFF9BACB3));
        setContentView(scroll);scroll.requestApplyInsets();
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
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(48));p.topMargin=dp(8);root.addView(b,p);
        b.setOnClickListener(v->run.run());return b;
    }
    private void open(Class<? extends Activity> mode){
        if(!foreground||launching)return;
        launching=true;startActivity(new Intent(this,mode));
    }
    private void checkAgain(){checks=0;generation++;check(generation);}
    private void check(int token){
        if(!foreground||token!=generation)return;
        arButton.setEnabled(false);
        try{
            ArCoreApk.Availability a=ArCoreApk.getInstance().checkAvailability(this);
            if(a.isSupported()){
                arStatus.setText(a==ArCoreApk.Availability.SUPPORTED_INSTALLED?
                    "Compatible · service ARCore installé":"Compatible · installation ou mise à jour si nécessaire");
                arButton.setEnabled(true);
            }else if(a.isTransient()&&checks++<20){
                arStatus.setText("Vérification de la compatibilité…");
                arStatus.postDelayed(()->check(token),300);
            }else if(a==ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE){
                arStatus.setText("Non compatible sur cet appareil. Lite et Simulation restent disponibles.");
            }else arStatus.setText("Compatibilité non confirmée. Réessaie si nécessaire.");
        }catch(RuntimeException|LinkageError e){arStatus.setText("ARCore indisponible. Lite et Simulation restent disponibles.");}
    }
    @Override protected void onResume(){super.onResume();foreground=true;launching=false;checkAgain();}
    @Override protected void onPause(){foreground=false;generation++;super.onPause();}
}
