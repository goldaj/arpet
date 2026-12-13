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

/** Named places live on this device. The UI only receives counts and
 * the chosen names. No keypoints, thumbnails or paths are exposed. */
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

    static void learn(Context c,Consumer<String> save){
        var pane=new PlaceDialog(c,"Mémoriser ce lieu",
            "Cadre des détails fixes puis déplace-toi lentement pendant 12 s. Tu pourras ajouter d’autres angles dans « Gérer mes lieux ».");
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
        var launch=pane.action("Commencer",LIGHT,FOREST,null);
        launch.setOnClickListener(v->{
            String name=field.getText().toString().trim();
            if(name.isEmpty()){field.setError("Donne un nom à ce lieu");return;}
            pane.dialog.dismiss();save.accept(name);
        });
        field.setOnEditorActionListener((v,action,event)->{
            if(action!=EditorInfo.IME_ACTION_DONE)return false;
            return launch.performClick();
        });
        pane.action("Annuler",FOREST,Color.TRANSPARENT,null);
        var window=pane.dialog.getWindow();
        if(window!=null)window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        field.requestFocus();pane.dialog.show();
    }

    static void manage(Context c,ScenePerception memory,Consumer<String> add){
        var info=memory.places();
        var pane=new PlaceDialog(c,"Mes lieux",info.length==0?
            "Aucun lieu mémorisé sur ce téléphone. Choisis « Mémoriser ce lieu » pour ajouter le premier.":
            "Jusqu’à six angles par lieu. Pour compléter un lieu, place-toi sur place avant de commencer.");
        for(var item:info){
            gap(pane.body,13);
            var box=column(c);
            box.setBackground(round(c,FAINT,16));pad(box,12,10);
            var title=label(c,item.name(),17,INK);
            emphasis(title);box.addView(title,line());
            gap(box,3);
            box.addView(label(c,item.views()+" / "+PlaceBook.VIEWS+" vues  ·  "+item.visits()+
                (item.visits()>1?" visites":" visite"),13,MUTED),line());
            gap(box,6);
            var controls=row(c);
            var plus=button(c,"Compléter",LIGHT,FOREST,13);
            plus.setContentDescription("Ajouter une vue à "+item.name());fit(plus,11,15);
            plus.setOnClickListener(v->{pane.dialog.dismiss();add.accept(item.name());});
            share(controls,plus,46,1.3f);
            var remove=button(c,"Oublier",REMOVE,Color.TRANSPARENT,13);
            remove.setContentDescription("Oublier "+item.name());fit(remove,11,15);
            remove.setOnClickListener(v->{pane.dialog.dismiss();forget(c,memory,item.name());});
            share(controls,remove,46,1f);
            box.addView(controls,line());
            pane.body.addView(box,line());
        }
        gap(pane.body,14);
        if(info.length>1)pane.action("Tout oublier",REMOVE,Color.TRANSPARENT,()->forget(c,memory,null));
        pane.action("Fermer",FOREST,Color.TRANSPARENT,null);
        pane.dialog.show();
    }
    private static void forget(Context c,ScenePerception memory,String name){
        var pane=new PlaceDialog(c,name==null?"Oublier tous les lieux ?":"Oublier « "+name+" » ?",
            name==null?"Les noms et tous les repères visuels enregistrés seront effacés de ce téléphone.":
                "Son nom et ses repères visuels seront effacés de ce téléphone.");
        gap(pane.body,18);
        pane.action("Oublier",LIGHT,REMOVE,()->memory.forget(name));
        pane.action("Annuler",FOREST,Color.TRANSPARENT,null);
        pane.dialog.show();
    }
}
