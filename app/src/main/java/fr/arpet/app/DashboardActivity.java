package fr.arpet.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.ar.core.ArCoreApk;
import fr.arpet.app.lite.LiteActivity;
import fr.arpet.app.lite.ServerCheck;
import fr.arpet.app.simulation.SimulationActivity;
import fr.arpet.core.Bond;
import static fr.arpet.app.Ui.*;

/** The home page never starts a camera, GL renderer or motion sensor. */
public final class DashboardActivity extends Activity {
    private Button arButton,calibrate,garden;
    private final Runnable gardenTick=new Runnable(){
        @Override public void run(){
            if(!foreground)return;
            refreshGarden();
            garden.postDelayed(this,60_000);
        }
    };
    private TextView arStatus,nickname,level,score,tip,history;
    private LinearLayout calibration,remote;
    private View earned,remaining;
    private WelcomeScene meadow;
    private SceneSettings prefs;
    private final ServerCheck serverCheck=new ServerCheck();
    private boolean foreground,launching;
    private int checks,generation;
    private Runnable pendingCheck;
    private int dp(int n){return Ui.dp(this,n);}
    private static LinearLayout.LayoutParams fill(){return new LinearLayout.LayoutParams(-1,-2);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=new SceneSettings(this);
        var scroll=new ScrollView(this);
        scroll.setFillViewport(true);scroll.setBackgroundColor(PAPER);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
            i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        LinearLayout root=column(this);
        scroll.addView(root,new ScrollView.LayoutParams(-1,-2));
        int available=getResources().getConfiguration().screenHeightDp;
        int art=Math.max(152,Math.min(246,(int)(available*.305)));
        FrameLayout hero=new FrameLayout(this);
        meadow=new WelcomeScene(this);
        hero.addView(meadow,new FrameLayout.LayoutParams(-1,-1));
        meadow.setOnClickListener(v->meadow.greet());
        var header=row(this);
        header.setPadding(dp(20),dp(10),dp(16),0);
        var word=label(this,"AR Pet",24,INK);
        word.setTypeface(Typeface.create("sans-serif-black",Typeface.NORMAL));
        word.setLetterSpacing(-.04f);
        share(header,word,-2,1);
        ScreenRecording.attach(this,header);
        hero.addView(header,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        garden=button(this,"",INK,0xF5FAF8EF,18);
        fit(garden,11,14);pad(garden,14,3);
        garden.setOnClickListener(v->gardenDiary());
        var ribbon=new FrameLayout.LayoutParams(-2,dp(42),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        ribbon.setMargins(dp(12),0,dp(12),dp(6));
        hero.addView(garden,ribbon);
        root.addView(hero,new LinearLayout.LayoutParams(-1,dp(art)));

        LinearLayout content=column(this);
        content.setPadding(dp(21),0,dp(21),dp(24));root.addView(content,fill());
        var profile=row(this);content.addView(profile);
        nickname=label(this,"",31,INK);nickname.setTypeface(Typeface.DEFAULT_BOLD);
        nickname.setLetterSpacing(-.026f);fit(nickname,15,31);
        share(profile,nickname,47,1);
        var edit=button(this,"",INK,FAINT,15);
        Symbol.add(edit,Symbol.Shape.EDIT,18,FOREST,true);
        edit.setCompoundDrawablePadding(0);pad(edit,11,11);
        edit.setContentDescription("Renommer le compagnon");
        profile.addView(edit,new LinearLayout.LayoutParams(dp(42),dp(42)));
        edit.setTooltipText("Renommer");
        nickname.setOnClickListener(v->rename());edit.setOnClickListener(v->rename());
        gap(profile,12);
        level=label(this,"",13,FOREST);emphasis(level);pad(level,11,7);
        level.setBackground(round(this,0xFFDEF0DD,20));
        profile.addView(level);
        gap(content,6);
        var counts=row(this);content.addView(counts);
        history=label(this,"",14,MUTED);share(counts,history,-2,1);
        score=label(this,"",13,FOREST);emphasis(score);counts.addView(score);
        gap(content,8);
        var bar=row(this);bar.setBackground(round(this,0xFFE0E7D9,8));
        earned=new View(this);earned.setBackground(round(this,0xFF328875,8));
        remaining=new View(this);
        share(bar,earned,7,0);share(bar,remaining,7,1);
        content.addView(bar);
        gap(content,11);
        tip=label(this,"",14,MUTED);content.addView(tip);
        gap(content,16);
        var open=button(this,"Ouvrir AR Lite",LIGHT,FOREST,19);
        Symbol.add(open,Symbol.Shape.CAMERA,23,LIGHT,false);
        open.setTextSize(17);open.setPadding(dp(20),0,dp(20),0);
        open.setOnClickListener(v->open(LiteActivity.class));
        content.addView(open,new LinearLayout.LayoutParams(-1,dp(56)));
        gap(content,3);
        calibrate=button(this,"",INK,Color.TRANSPARENT,13);
        Symbol.add(calibrate,Symbol.Shape.SLIDERS,18,FOREST,false);fit(calibrate,11,14);
        content.addView(calibrate,new LinearLayout.LayoutParams(-1,dp(48)));
        calibration=column(this);calibration.setBackground(round(this,0xFFE9EFE3,20));
        pad(calibration,14,14);content.addView(calibration,fill());
        calibration.setVisibility(View.GONE);
        calibrate.setOnClickListener(v->{
            calibration.setVisibility(calibration.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);
            calibrationTitle();
        });
        if(SceneSettings.remote()){
            remote=column(this);content.addView(remote,fill());
        }
        gap(content,12);
        var alternatives=row(this);content.addView(alternatives);
        Button sim=button(this,"Simulation",INK,FAINT,17);
        fit(sim,12,15);Symbol.add(sim,Symbol.Shape.CUBE,18,FOREST,false);
        share(alternatives,sim,52,1);
        sim.setOnClickListener(v->open(SimulationActivity.class));
        gap(alternatives,10);
        arButton=button(this,"ARCore",INK,FAINT,17);arButton.setEnabled(false);
        Symbol.add(arButton,Symbol.Shape.LOCATION,18,FOREST,false);
        arButton.setOnClickListener(v->open(MainActivity.class));
        share(alternatives,arButton,52,1);
        gap(content,8);
        arStatus=label(this,"Vérification d’ARCore…",13,MUTED);arStatus.setGravity(Gravity.CENTER_HORIZONTAL);
        arStatus.setMinHeight(dp(38));arStatus.setOnClickListener(v->checkAgain());
        content.addView(arStatus,fill());
        gap(content,5);
        var rule=new View(this);rule.setBackgroundColor(0xFFDCE4D8);
        content.addView(rule,new LinearLayout.LayoutParams(-1,dp(1)));
        gap(content,7);
        line(content,"Vidéos, journaux et Drive",()->ScreenRecording.videoSettings(this));
        line(content,"Comprendre le suivi",this::help);
        if(android.os.Build.VERSION.SDK_INT>=29)line(content,"Partager le journal en cours",this::shareLog);
        gap(content,10);
        var info=label(this,"AR Pet  ·  "+SessionLog.installedVersion(),12,MUTED);
        info.setGravity(Gravity.CENTER);content.addView(info,fill());
        setContentView(scroll);scroll.requestApplyInsets();
    }
    private void line(LinearLayout parent,String name,Runnable action){
        Button b=button(this,name,FOREST,Color.TRANSPARENT,12);
        b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        Symbol.add(b,Symbol.Shape.NEXT,17,FOREST,false);
        fit(b,12,15);b.setOnClickListener(v->action.run());
        parent.addView(b,new LinearLayout.LayoutParams(-1,dp(49)));
    }
    private void calibrationTitle(){
        String mode=prefs.free()?"Libre":"Fixe";
        calibrate.setText(calibration.getVisibility()==View.VISIBLE?"Fermer les réglages":
            mode+"  ·  Hauteur "+SceneSettings.metric(prefs.height())+"  ·  Régler");
    }
    private void settings(){
        calibration.removeAllViews();
        calibrationTitle();
        SceneSettings.toggle(calibration,"Explorer en mode Libre",prefs.free(),true,v->{
            prefs.free(v);calibrationTitle();
        });
        var explain=label(this,"En Fixe, touche le sol pour le placer. En Libre, il se déplace seul et tu peux l’appeler.",13,MUTED);
        calibration.addView(explain);gap(calibration,16);
        prefs.distance(calibration,true,true,value->calibrationTitle());
        calibration.addView(label(this,"Au départ, mesure du sol à l’objectif. Garde cette valeur quand tu te baisses ou te relèves.",13,MUTED));
        gap(calibration,16);
        prefs.distance(calibration,false,true,value->{});
        calibration.addView(label(this,"La détection des pas est facultative.",13,MUTED));
        if(remote!=null){
            remote.removeAllViews();
            var actions=row(this);remote.addView(actions);
            var test=button(this,"Tester",FOREST,FAINT,14);
            test.setContentDescription("Vérifier la liaison au VPS avec une trajectoire de test");
            Runnable showState=()->test.setEnabled(prefs.assisted());
            var feedback=label(this,"",13,FOREST);
            feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            feedback.setVisibility(View.GONE);
            var toggle=prefs.assistControl(actions,true,value->{
                serverCheck.close();showState.run();feedback.setVisibility(View.GONE);
            });
            toggle.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            gap(actions,16);
            actions.addView(test,new LinearLayout.LayoutParams(dp(85),dp(42)));
            showState.run();
            test.setOnClickListener(v->{
                if(!foreground||!prefs.assisted())return;
                test.setEnabled(false);feedback.setText(R.string.pose_checking);
                feedback.setVisibility(View.VISIBLE);
                serverCheck.start(message->{feedback.setText(message);showState.run();});
            });
            gap(remote,4);
            remote.addView(feedback,fill());
            remote.addView(label(this,"AR Lite peut envoyer les mesures de mouvement au serveur privé via Tailscale. Les images restent ici. Le suivi local fonctionne hors ligne.",13,MUTED));
        }
    }
    private void refreshGarden(){
        var day=GardenStore.visit(this);
        var action=day.current(GardenStore.hour(),BondStore.load(this));
        meadow.activity(action,day.flowers(),GardenStore.hour());
        Symbol.Shape mark=switch(action){
            case REST,DREAM -> Symbol.Shape.MOON;
            case RUN,STRETCH -> Symbol.Shape.REPLAY;
            case FIREFLIES,GROW,OBSERVE -> Symbol.Shape.STAR;
        };
        Symbol.add(garden,mark,16,FOREST,false);
        garden.setText(action.now+"   ›");
        garden.setContentDescription(action.now+" · ouvrir le carnet du jardin");
    }
    private void gardenDiary(){
        var day=GardenStore.visit(this);
        String name=BondStore.load(this).name();
        var message=new StringBuilder(name+" a sa vie dans le jardin, même quand l’appli est fermée.\n\n");
        if(day.moments()>0){
            message.append("Ses derniers moments\n");
            for(int i=0;i<4&&day.latest(i)!=null;i++)
                message.append("• ").append(name).append(" ").append(day.latest(i).past).append(".\n");
            message.append("\nFleurs  ·  ").append(day.flowers()).append("     Balades  ·  ").append(day.walks())
                .append("     Siestes  ·  ").append(day.naps()).append("\n\n");
        }
        message.append("Un moment toutes les vingt minutes hors de la scène. Le temps écoulé est pris en compte au retour, sans caméra ni suivi en arrière-plan.\n\n")
            .append("Sur l’écran d’accueil du téléphone, ajoute le widget AR Pet pour avoir de ses nouvelles.");
        new AlertDialog.Builder(this).setTitle(day.label()).setMessage(message)
            .setPositiveButton("Fermer",null).show();
    }
    private void refreshProfile(){
        Bond pet=BondStore.load(this);
        nickname.setText(pet.name());
        nickname.setContentDescription(pet.name()+" · renommer");
        level.setText(pet.label());
        var resources=getResources();
        String cuddles=resources.getQuantityString(R.plurals.cuddles,pet.cuddles(),pet.cuddles());
        String games=resources.getQuantityString(R.plurals.games,pet.games(),pet.games());
        history.setText(getString(R.string.counters,cuddles,games));
        score.setText(pet.next()>0?getString(R.string.score,pet.points(),pet.next()):getString(R.string.score_max,pet.points()));
        ((LinearLayout.LayoutParams)earned.getLayoutParams()).weight=(float)pet.progress();
        ((LinearLayout.LayoutParams)remaining.getLayoutParams()).weight=1-(float)pet.progress();
        earned.requestLayout();
        tip.setText(prefs.first()&&pet.points()==0?"Vise une zone du sol bien éclairée, puis touche le pelage pour un premier câlin.":
            !pet.dance()?"Un câlin et une partie suffisent pour apprendre la danse.":
            pet.games()==1?"La danse est débloquée ! Retrouve-la dans AR Lite.":
            "Une caresse, trois étoiles ou une sieste ensemble ?");
    }
    private void rename(){
        EditText text=new EditText(this);
        text.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
            |android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        text.setSingleLine(true);text.setHint(Bond.DEFAULT_NAME);
        text.setText(BondStore.load(this).name());text.selectAll();
        text.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        text.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        var wrapper=column(this);pad(wrapper,24,7);wrapper.addView(text);
        var dialog=new AlertDialog.Builder(this).setTitle("Son petit nom")
            .setMessage("18 caractères maximum. Ce nom reste sur ton téléphone.")
            .setView(wrapper).setNegativeButton("Annuler",null)
            .setPositiveButton("Enregistrer",(d,i)->{
                BondStore.rename(this,text.getText().toString());refreshProfile();GardenWidget.refresh(this);meadow.greet();
            }).create();
        dialog.show();
        text.setOnEditorActionListener((v,id,event)->{
            if(id!=android.view.inputmethod.EditorInfo.IME_ACTION_DONE)return false;
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();return true;
        });
        text.requestFocus();
        if(dialog.getWindow()!=null)dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
    }
    private void help(){
        String storage=android.os.Build.VERSION.SDK_INT>=29?
            "Les journaux sont dans Téléchargements/ARPet. Les vidéos sont dans Films/ARPet.":
            "Les journaux se trouvent dans Android/data/fr.arpet.app/files/Documents. Les vidéos sont dans Films/ARPet.";
        new AlertDialog.Builder(this).setTitle("À la rencontre de ton compagnon")
            .setMessage("Règle la hauteur de l’objectif avant de commencer. Vise un sol avec des détails, à un ou deux mètres. Laisse la caméra voir le sol autour du compagnon, surtout quand tu t’approches.\n\n"+
                "En Fixe, touche le sol pour le déplacer. En Libre, il se promène tout seul. Replacer le ramène devant toi. Le suivi Lite reste une estimation et peut glisser si le sol est uni ou masqué.\n\n"+
                "Caresse son pelage, attrape les trois étoiles et débloque la danse à 10 points. Une absence ne fait perdre aucun point.\n\n"+
                "Simulation fonctionne sans caméra. ARCore demande un appareil compatible. La localisation y est facultative pour le diagnostic.\n\n"+
                "Mesures et Tracés montrent les calculs. "+storage+" Un journal sans image ni position GPS est créé à chaque lancement. Tu choisis si tu veux l’envoyer avec le film.")
            .setPositiveButton("Compris",null).show();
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
                arStatus.setText(R.string.ar_check);
                pendingCheck=()->check(token);
                arStatus.postDelayed(pendingCheck,300);
            }else if(a==ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE){
                arStatus.setText(R.string.ar_no_device);
            }else arStatus.setText(R.string.ar_unknown);
        }catch(RuntimeException|LinkageError e){arStatus.setText(R.string.ar_unavailable);}
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;launching=false;
        refreshProfile();gardenTick.run();settings();meadow.animatePage(true);checkAgain();
    }
    @Override protected void onPause(){foreground=false;garden.removeCallbacks(gardenTick);serverCheck.close();meadow.animatePage(false);cancelCheck();super.onPause();}
}
