package fr.arpet.app.lite;
import android.content.Context;
import android.app.AlertDialog;
import android.widget.EditText;
import android.text.InputFilter;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import fr.arpet.app.BondStore;
import fr.arpet.app.SceneSettings;
import fr.arpet.app.Symbol;
import fr.arpet.app.Ui;
import fr.arpet.core.Bond;
import java.util.function.Consumer;
import static fr.arpet.app.lite.LiteInteraction.Command;

/** Only the everyday scene controls stay on screen. Settings expand inside
 * the activity so the video and the camera never lose foreground focus. */
final class LitePanel implements LiteInteraction.Listener {
    private final Context context;
    private final LinearLayout toolbar,actions;
    private final ScrollView controls;
    private final SceneSettings prefs;
    private final LiteRenderer renderer;
    private final Consumer<Runnable> gl;
    private final Button fixed,free,settings,play,modeAction,dance,radius;
    private final LinearLayout roaming;
    private boolean playing,resting,changingPaper,aiming,vision=true;
    private android.widget.Switch paper;
    Runnable onExpansion=()->{};
    private volatile boolean unlocked;
    LitePanel(LinearLayout bottom,LiteRenderer renderer,StepPoseSource sensor,Consumer<Runnable> gl,
              Runnable recenter,Runnable steps,CompanionEffects layer){
        context=bottom.getContext();
        prefs=new SceneSettings(context);
        this.gl=gl;this.renderer=renderer;
        unlocked=BondStore.load(context).dance();
        renderer.interaction.attach(layer,this,unlocked);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackground(Ui.round(context,Ui.GLASS,24));
        bottom.setClickable(true);
        Ui.pad(bottom,8,6);
        toolbar=Ui.row(context);bottom.addView(toolbar,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout modes=Ui.row(context);modes.setBackground(Ui.round(context,0x33FFFFFF,18));
        Ui.share(toolbar,modes,46,2);
        fixed=Ui.chip(modes,"Fixe",46,14);free=Ui.chip(modes,"Libre",46,14);
        fixed.setOnClickListener(v->movement(false));free.setOnClickListener(v->movement(true));
        Button place=Ui.chip(toolbar,"Replacer",46,13);
        place.setOnClickListener(v->{
            if(aiming)gl.accept(renderer::cancelPaper);
            else recenter.run();
        });
        settings=Ui.chip(toolbar,"Réglages",46,13);
        settings.setOnClickListener(v->expand(!expanded()));
        actions=Ui.row(context);bottom.addView(actions);
        action("Câlin",Symbol.Shape.HEART,Command.CUDDLE);
        play=action("Jouer",Symbol.Shape.STAR,Command.GAME);
        modeAction=action("Sieste",Symbol.Shape.MOON,Command.NAP);
        dance=action("Danse",Symbol.Shape.DANCE,Command.DANCE);
        radius=Ui.chip(actions,"Rayon",56,13);
        Symbol.add(radius,Symbol.Shape.LOCATION,21,Ui.GREEN,true);
        radius.setOnClickListener(v->expand(true));
        controls=new ScrollView(context){
            @Override protected void onMeasure(int w,int h){
                int max=getResources().getDisplayMetrics().heightPixels*35/100;
                super.onMeasure(w,MeasureSpec.makeMeasureSpec(Math.min(MeasureSpec.getSize(h),max),MeasureSpec.AT_MOST));
            }
        };
        controls.setVisibility(View.GONE);
        controls.setVerticalScrollBarEnabled(true);controls.setScrollbarFadingEnabled(false);
        bottom.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout panel=Ui.column(context);controls.addView(panel);Ui.pad(panel,10,10);
        roaming=Ui.column(context);panel.addView(roaming);
        prefs.roaming(roaming,metres->{
            rangeLabel();
            gl.accept(()->renderer.radius(metres));
        });
        roaming.addView(Ui.label(context,"Autour de toi · 1,50 à 6 m. Si tu réduis le rayon, il revient quand le passage est libre.",13,0xFFE0EAE5));
        Ui.gap(roaming,14);
        gl.accept(()->renderer.radius(prefs.range().metres()));
        update();
        prefs.distance(panel,true,false,value->gl.accept(()->renderer.cameraHeight(value)));
        panel.addView(Ui.label(context,"Mesure la distance entre le sol et l’objectif au départ. Modifier la hauteur reconstruit la carte.",13,0xFFE0EAE5));
        paper=SceneSettings.toggle(panel,"Poser sur une feuille A4",false,false,enabled->{
            if(changingPaper)return;
            if(enabled)expand(false);
            gl.accept(()->renderer.paperMode(enabled));
        });
        paper.setEnabled(!prefs.free());
        renderer.paperAiming=on->toolbar.post(()->{
            aiming=on;
            place.setText(on?"Annuler":"Replacer");
            actions.setVisibility(on||expanded()?View.GONE:View.VISIBLE);
            onExpansion.run();
        });
        renderer.paperChanged=checked->toolbar.post(()->{
            changingPaper=true;paper.setChecked(checked);changingPaper=false;
        });
        panel.addView(Ui.label(context,"En Fixe, centre une feuille blanche A4 entière, à plat sur un sol contrasté. Garde-la en place. Touche un autre point pour quitter ce repère.",13,0xFFE0EAE5));
        Ui.gap(panel,15);
        prefs.distance(panel,false,false,sensor::stride);
        var quality=context.getSharedPreferences("scene",0);
        boolean automatic=quality.getBoolean("autoCoat",true);
        gl.accept(()->renderer.autoCoat(automatic));
        SceneSettings.toggle(panel,"Pelage adaptatif",automatic,false,value->{
            quality.edit().putBoolean("autoCoat",value).apply();
            gl.accept(()->renderer.autoCoat(value));
        });
        panel.addView(Ui.label(context,"Désactive ce réglage pour garder le pelage léger.",12,0xFFD8E8DE));
        SceneSettings.toggle(panel,"Suivi visuel",true,false,enabled->{
            vision=enabled;gl.accept(()->renderer.enableVisual(enabled));
        });
        SceneSettings.toggle(panel,"Objets, relief et occultations",quality.getBoolean("localObjects",true),false,value->{
            quality.edit().putBoolean("localObjects",value).apply();
            gl.accept(()->{renderer.spatial.perception.enable(value);renderer.spatial.reset();});
        });
        panel.addView(Ui.label(context,"Le relief se précise quand tu te décales. Les silhouettes reposent sur des estimations. Tu peux couper ces calculs si le téléphone ralentit.",13,0xFFE0EAE5));
        Ui.gap(panel,12);
        SceneSettings.toggle(panel,"Reconnaître mes lieux",quality.getBoolean("usePlaces",true),false,value->{
            quality.edit().putBoolean("usePlaces",value).apply();
            renderer.spatial.perception.places(value);
        });
        panel.addView(Ui.label(context,"Seuls les lieux que tu choisis sont enregistrés. Leurs repères visuels et leur nom restent sur le téléphone. Aucune photo ni position GPS.",13,0xFFE0EAE5));
        Ui.gap(panel,6);
        Button learn=Ui.button(context,"Mémoriser ce lieu",Ui.INK,Ui.GREEN,14);
        panel.addView(learn,new LinearLayout.LayoutParams(-1,Ui.dp(context,48)));
        learn.setOnClickListener(v->learn(renderer));
        Ui.gap(panel,6);
        Button manage=Ui.button(context,"Gérer mes lieux",Ui.LIGHT,0x24FFFFFF,14);
        panel.addView(manage,new LinearLayout.LayoutParams(-1,Ui.dp(context,48)));
        manage.setOnClickListener(v->manage(renderer.spatial.perception));
        Ui.gap(panel,10);
        if(SceneSettings.remote()){
            prefs.assistControl(panel,false,enabled->gl.accept(()->renderer.assist.enable(enabled)));
            panel.addView(Ui.label(context,"Via Tailscale, mesures de mouvement uniquement. Le suivi local continue hors ligne.",12,0xFFD8E8DE));
        }
        Ui.gap(panel,10);
        Button step=Ui.button(context,"Vérifier le capteur de pas",Ui.LIGHT,0x24FFFFFF,14);
        panel.addView(step,new LinearLayout.LayoutParams(-1,Ui.dp(context,48)));
        step.setOnClickListener(v->steps.run());
        Ui.gap(panel,10);
        panel.addView(Ui.label(context,"En Fixe, touche le sol pour le déplacer. En Libre, il explore et peut venir vers toi. Une caresse sur son pelage fonctionne dans les deux modes.",13,Ui.LIGHT));
        Ui.gap(panel,6);
    }
    private void learn(LiteRenderer renderer){
        if(!vision){
            android.widget.Toast.makeText(context,"Active le suivi visuel pour mémoriser le lieu",android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        if(!context.getSharedPreferences("scene",0).getBoolean("localObjects",true)||
                !context.getSharedPreferences("scene",0).getBoolean("usePlaces",true)){
            android.widget.Toast.makeText(context,"Active les objets et les lieux",android.widget.Toast.LENGTH_SHORT).show();return;
        }
        var edit=new EditText(context);
        edit.setSingleLine(true);edit.setHint("Salon, coin lecture…");
        edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(28)});
        new AlertDialog.Builder(context).setTitle("Comment s’appelle ce lieu ?")
            .setMessage("Cadre un décor fixe et détaillé. Décale-toi lentement pendant 12 s. Réutilise le même nom pour ajouter une autre vue.")
            .setView(edit).setNegativeButton("Annuler",null).setPositiveButton("Mémoriser",(d,i)->{
                String name=edit.getText().toString().trim();
                if(name.isEmpty())return;
                expand(false);renderer.spatial.perception.remember(name);
            }).show();
    }
    private void manage(ScenePerception perception){
        String[] names=perception.names();
        if(names.length==0){
            new AlertDialog.Builder(context).setTitle("Mes lieux").setMessage("Aucun lieu mémorisé sur ce téléphone.")
                .setPositiveButton("Fermer",null).show();return;
        }
        new AlertDialog.Builder(context).setTitle("Choisis un lieu à oublier").setItems(names,(d,i)->forget(perception,names[i]))
            .setNegativeButton("Fermer",null).setNeutralButton("Tout oublier",(d,i)->forget(perception,null)).show();
    }
    private void forget(ScenePerception perception,String name){
        new AlertDialog.Builder(context).setTitle(name==null?"Oublier tous les lieux ?":"Oublier "+name+" ?")
            .setMessage("Le nom et les repères visuels enregistrés seront effacés de ce téléphone.")
            .setNegativeButton("Annuler",null).setPositiveButton("Oublier",(d,i)->perception.forget(name)).show();
    }
    boolean expanded(){return controls.getVisibility()==View.VISIBLE;}
    void expand(boolean open){
        controls.setVisibility(open?View.VISIBLE:View.GONE);
        actions.setVisibility(open||aiming?View.GONE:View.VISIBLE);
        settings.setText(open?"Fermer":"Réglages");
        if(open)controls.scrollTo(0,0);
        onExpansion.run();
    }
    private void movement(boolean enabled){
        if(prefs.free()==enabled)return;
        prefs.free(enabled);playing=resting=false;update();
        gl.accept(()->renderer.enableMovement(enabled));
    }
    private Button action(String name,Symbol.Shape shape,Command command){
        var b=Ui.chip(actions,name,56,13);
        Symbol.add(b,shape,21,Ui.GREEN,true);
        b.setOnClickListener(v->gl.accept(()->renderer.command(command)));return b;
    }
    private void rangeLabel(){
        radius.setContentDescription("Rayon de promenade · "+SceneSettings.metric(prefs.range().metres()));
    }
    private void update(){
        boolean walk=prefs.free();
        radius.setVisibility(walk?View.VISIBLE:View.GONE);
        roaming.setVisibility(walk?View.VISIBLE:View.GONE);
        rangeLabel();
        if(paper!=null)paper.setEnabled(!walk);
        Ui.tint(fixed,walk?Ui.LIGHT:Ui.INK,walk?0:Ui.GREEN,18);
        Ui.tint(free,walk?Ui.INK:Ui.LIGHT,walk?Ui.GREEN:0,18);
        fixed.setSelected(!walk);free.setSelected(walk);
        play.setText(playing?"Arrêter":"Jouer");
        Symbol.add(play,Symbol.Shape.STAR,21,Ui.AMBER,true);
        modeAction.setText(walk?"Viens":resting?"Réveil":"Sieste");
        Symbol.add(modeAction,walk?Symbol.Shape.CALL:Symbol.Shape.MOON,21,Ui.GREEN,true);
        modeAction.setOnClickListener(v->gl.accept(()->renderer.command(walk?Command.CALL:Command.NAP)));
        dance.setText(unlocked||walk?"Danse":"Danse · 10");
        dance.setContentDescription(unlocked?"Danser":"Danse à débloquer à 10 points");
        Symbol.add(dance,Symbol.Shape.DANCE,21,unlocked?Ui.GREEN:0xFFBDCBC6,true);
    }
    @Override public void met(){if(prefs.first())prefs.met();}
    @Override public void reward(Bond.Reward award){
        // Keep the award even when the owner leaves the activity immediately.
        var app=context.getApplicationContext();
        var profile=BondStore.add(app,award);
        if(profile.dance()&&!unlocked){
            renderer.interaction.unlock();
            toolbar.post(()->{unlocked=true;update();});
        }
    }
    @Override public void mode(boolean play,boolean rest){
        toolbar.post(()->{playing=play;resting=rest;update();});
    }
}
