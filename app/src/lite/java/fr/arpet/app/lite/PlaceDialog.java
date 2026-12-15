package fr.arpet.app.lite;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.util.function.Consumer;
import static fr.arpet.app.Ui.*;

/** Named places live on this device. The local map shows evidence, never
 * feature descriptors, camera images or paths. */
final class PlaceDialog {
    private static final int REMOVE=0xFF963C2A;
    private final Context context;
    private final Dialog dialog;
    private final LinearLayout body;

    private PlaceDialog(Context c,String title,String details){
        context=c;
        dialog=new Dialog(c);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        var scroll=new ScrollView(c);
        scroll.setBackground(round(c,PAPER,25));scroll.setClipToOutline(true);
        body=column(c);pad(body,20,19);
        var heading=label(c,title,22,INK);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        body.addView(heading,line());gap(body,8);
        body.addView(label(c,details,14,MUTED),line());
        scroll.addView(body);dialog.setContentView(scroll);
        var window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width=c.getResources().getDisplayMetrics().widthPixels;
            window.setLayout(Math.min(dp(c,410),width-dp(c,32)),-2);
        }
    }
    private static LinearLayout.LayoutParams line(){return new LinearLayout.LayoutParams(-1,-2);}
    private Button action(String title,int text,int bg,Runnable onClick){
        var b=button(context,title,text,bg,15);
        b.setMinHeight(dp(context,48));
        b.setOnClickListener(v->{dialog.dismiss();if(onClick!=null)onClick.run();});
        body.addView(b,line());
        return b;
    }

    static void choose(Context c,ScenePerception memory,boolean end,Consumer<String> select,Runnable resume){
        var state=memory.visit();
        boolean current=!state.selected().isEmpty();
        String suggestion=state.recent(android.os.SystemClock.elapsedRealtimeNanos())?state.recognized():end?state.suggestion():"";
        String intro=end?(state.views()==0&&state.metricDraft()==0?"Pas encore de vue nette. Choisis une pièce pour la suite ou ignore cette visite.":
            state.views()+" vue"+(state.views()>1?"s distinctes":" distincte")+" et "+state.metricDraft()+" vues avec pose en attente. Où étais-tu ?"):
            current?"Lieu actuel · "+state.selected()+". Un changement concerne la suite de la visite.":
            "Choisis une pièce pour lui ajouter les vues depuis ton arrivée et jusqu’à la sortie de Lite.";
        var pane=new PlaceDialog(c,end?"Garder les repères de cette visite ?":"Dans quelle pièce es-tu ?",intro);
        gap(pane.body,12);
        if(!suggestion.isEmpty()){
            String action=state.recent(android.os.SystemClock.elapsedRealtimeNanos())?"Confirmer · ":"Vu plus tôt · ";
            pane.action(action+suggestion,INK,GREEN,()->select.accept(suggestion));
            gap(pane.body,6);
        }
        for(var item:memory.places()){
            if(item.name().equals(suggestion))continue;
            pane.action(item.name()+"  ·  "+item.views()+" vues",LIGHT,FOREST,()->select.accept(item.name()));
            gap(pane.body,6);
        }
        pane.action("+ Nouveau lieu",FOREST,FAINT,()->learn(c,select,()->choose(c,memory,end,select,resume)));
        if(current)pane.action("Continuer sans lieu",FOREST,Color.TRANSPARENT,()->{memory.discard();resume.run();});
        if(end)pane.action("Ne pas enregistrer ces repères",REMOVE,Color.TRANSPARENT,()->{memory.discard();resume.run();});
        else pane.action("Fermer",FOREST,Color.TRANSPARENT,resume);
        pane.dialog.setOnCancelListener(d->resume.run());
        pane.dialog.show();
    }

    private static void learn(Context c,Consumer<String> save,Runnable back){
        var pane=new PlaceDialog(c,"Nom du lieu",
            "Un nom existant complète la même pièce. La visite entière est prise en compte, même avant le choix.");
        gap(pane.body,16);
        var field=new EditText(c);
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setSingleLine(true);field.setHint("Salon, coin lecture…");
        field.setContentDescription("Nom du lieu");field.setTextSize(17);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(28)});
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        field.setBackground(round(c,FAINT,14));field.setTextColor(INK);field.setHintTextColor(MUTED);
        field.setMinHeight(dp(c,48));pad(field,13,9);
        pane.body.addView(field,line());gap(pane.body,14);
        var launch=pane.action("Enregistrer",LIGHT,FOREST,null);
        launch.setOnClickListener(v->{
            String name=field.getText().toString().trim();
            if(name.isEmpty()){field.setError("Donne un nom à ce lieu");return;}
            pane.dialog.dismiss();save.accept(name);
        });
        field.setOnEditorActionListener((v,action,event)->{
            if(action!=EditorInfo.IME_ACTION_DONE)return false;
            return launch.performClick();
        });
        pane.action("Retour",FOREST,Color.TRANSPARENT,back);
        pane.dialog.setOnCancelListener(d->back.run());
        var window=pane.dialog.getWindow();
        if(window!=null)window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        field.requestFocus();pane.dialog.show();
    }

    private boolean reading;
    private interface Load {void maps(String name,Consumer<java.util.List<RoomArchive.Zone>> ready);}
    private void connect(Button button,String name,Load load){
        button.setOnClickListener(v->{
            if(reading)return;
            reading=true;
            var old=button.getText();button.setText("Lecture des vues…");button.setEnabled(false);
            load.maps(name,zones->{
                reading=false;
                if(!dialog.isShowing()||!button.isAttachedToWindow())return;
                button.setText(old);button.setEnabled(true);
                if(zones!=null)RoomViewer.open(context,name,zones);
            });
        });
    }
    static void library(android.app.Activity context){
        var shelf=new PlaceShelf(context.getApplicationContext());
        shelf.schedule(shelf::open);
        shelf.after(()->{
            if(context.isFinishing()||context.isDestroyed()){shelf.close();return;}
            var places=shelf.summary();
            var pane=new PlaceDialog(context,"Mes cartes 3D",places.length==0?
                "Dans Lite, choisis un lieu et observe-le sous différents angles. Tes cartes apparaîtront ici.":
                "Ouvre un plan pour le tourner, zoomer et repérer les zones à revoir. La caméra reste éteinte.");
            for(var item:places){
                gap(pane.body,10);
                var b=button(context,item.name()+"  ·  "+item.views()+" vues",LIGHT,FOREST,14);
                pane.connect(b,item.name(),shelf::maps);
                pane.body.addView(b,new LinearLayout.LayoutParams(-1,dp(context,50)));
            }
            gap(pane.body,12);pane.action("Fermer",INK,FAINT,null);
            pane.dialog.setOnDismissListener(d->shelf.close());
            pane.dialog.show();
        });
    }
    static void manage(Context c,ScenePerception memory,Consumer<String> add){
        var info=memory.places();
        var pane=new PlaceDialog(c,"Mes lieux",info.length==0?
            "Aucun lieu mémorisé sur ce téléphone. Choisis « Lieu » dans la scène.":
            "Chaque visite ajoute des angles à la même pièce. Les repères visuels et le relief restent sur ce téléphone.");
        for(var item:info){
            gap(pane.body,13);
            var box=column(c);
            box.setBackground(round(c,FAINT,16));pad(box,12,10);
            var title=label(c,item.name(),17,INK);
            emphasis(title);box.addView(title,line());
            gap(box,3);
            box.addView(label(c,item.views()+" vues  ·  "+item.visits()+
                (item.visits()>1?" visites":" visite"),13,MUTED),line());
            gap(box,6);
            var controls=row(c);
            var plus=button(c,"Je suis ici",LIGHT,FOREST,13);
            plus.setContentDescription("Ajouter une vue à "+item.name());fit(plus,11,15);
            plus.setOnClickListener(v->{pane.dialog.dismiss();add.accept(item.name());});
            share(controls,plus,46,1.3f);
            var remove=button(c,"Oublier",REMOVE,Color.TRANSPARENT,13);
            remove.setContentDescription("Oublier "+item.name());fit(remove,11,15);
            remove.setOnClickListener(v->{pane.dialog.dismiss();forget(c,memory,item.name());});
            share(controls,remove,46,1f);
            box.addView(controls,line());
            gap(box,5);
            var map=button(c,"Explorer la carte 3D",FOREST,FAINT,13);
            map.setContentDescription("Carte 3D de "+item.name());
            pane.connect(map,item.name(),memory::maps);
            box.addView(map,new LinearLayout.LayoutParams(-1,dp(c,44)));
            pane.body.addView(box,line());
        }
        gap(pane.body,14);
        if(memory.needsOriginal()&&c instanceof LiteActivity lite){
            pane.body.addView(label(c,"Pour retrouver les vues des anciennes prises, choisis un des MP4 originaux de la RC7.",14,MUTED),line());
            pane.action("Récupérer avec une vidéo RC7",LIGHT,FOREST,lite::chooseOriginal);
        }
        if(info.length>1)pane.action("Tout oublier",REMOVE,Color.TRANSPARENT,()->forget(c,memory,null));
        pane.action("Fermer",FOREST,Color.TRANSPARENT,null);
        pane.dialog.show();
    }
    private static void forget(Context c,ScenePerception memory,String name){
        var pane=new PlaceDialog(c,name==null?"Oublier tous les lieux ?":"Oublier « "+name+" » ?",
            name==null?"Les noms et tous les repères visuels enregistrés seront effacés de ce téléphone.":
                "Son nom et ses repères visuels et les cartes 3D seront effacés de ce téléphone.");
        gap(pane.body,18);
        pane.action("Oublier",LIGHT,REMOVE,()->memory.forget(name));
        pane.action("Annuler",FOREST,Color.TRANSPARENT,null);
        pane.dialog.show();
    }
}
