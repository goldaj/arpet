package fr.arpet.app;

import android.app.Activity;
import android.app.Dialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;
import fr.arpet.core.Garden;
import static fr.arpet.app.Ui.*;

/** Local journal of the last four completed moments. Only an explicit tap
 * on the widget action requests confirmation from the Android launcher. */
final class GardenDiary {
    private GardenDiary(){}
    private static Symbol.Shape icon(Garden.Activity action){
        return switch(action){
            case REST,DREAM -> Symbol.Shape.MOON;
            case FIREFLIES,GROW -> Symbol.Shape.STAR;
            case RUN,STRETCH -> Symbol.Shape.REPLAY;
            case OBSERVE -> Symbol.Shape.EYE;
        };
    }
    private static LinearLayout.LayoutParams line(){return new LinearLayout.LayoutParams(-1,-2);}
    private static void count(LinearLayout stats,String label,int value){
        var c=stats.getContext();
        var box=column(c);box.setGravity(Gravity.CENTER_HORIZONTAL);
        var number=label(c,String.valueOf(value),21,FOREST);
        number.setTypeface(Typeface.DEFAULT_BOLD);fit(number,13,21);
        number.setGravity(Gravity.CENTER);box.addView(number,line());
        var caption=label(c,label,12,MUTED);caption.setGravity(Gravity.CENTER);
        fit(caption,10,12);box.addView(caption,line());
        share(stats,box,-2,1);
    }
    static void open(Activity owner){
        var pet=BondStore.load(owner);
        var day=GardenStore.visit(owner);
        var action=day.current(GardenStore.hour(),pet);
        var dialog=new Dialog(owner);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        var scroll=new ScrollView(owner);
        scroll.setVerticalScrollBarEnabled(false);
        var body=column(owner);
        body.setPadding(dp(owner,20),dp(owner,20),dp(owner,20),dp(owner,13));
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        var heading=label(owner,"Le jardin de "+pet.name(),14,FOREST);
        emphasis(heading);body.addView(heading,line());gap(body,4);
        var title=label(owner,day.label(),24,INK);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        fit(title,16,24);body.addView(title,new LinearLayout.LayoutParams(-1,dp(owner,36)));
        gap(body,10);
        var present=label(owner,action.now,16,FOREST);
        emphasis(present);
        Symbol.add(present,icon(action),19,FOREST,false);
        body.addView(present,line());gap(body,15);
        var stats=row(owner);pad(stats,3,11);stats.setBackground(round(owner,FAINT,18));
        count(stats,"Fleurs",day.flowers());count(stats,"Balades",day.walks());count(stats,"Siestes",day.naps());
        body.addView(stats,line());gap(body,18);
        if(day.moments()>0){
            var latest=label(owner,"Ses derniers moments",15,INK);
            emphasis(latest);body.addView(latest,line());
            for(int i=0;i<4&&day.latest(i)!=null;i++){
                var past=day.latest(i);gap(body,9);
                var text=label(owner,pet.name()+" "+past.past+".",14,MUTED);
                Symbol.add(text,icon(past),16,FOREST,false);body.addView(text,line());
            }
        }else body.addView(label(owner,"Son premier souvenir apparaîtra après vingt minutes passées dans le jardin.",14,INK));
        gap(body,15);
        body.addView(label(owner,"Un souvenir toutes les vingt minutes hors de la scène. L’appli tient compte du temps écoulé à ton retour, sans caméra ni suivi en arrière-plan.",13,MUTED),line());
        gap(body,15);
        var manager=AppWidgetManager.getInstance(owner);
        boolean pin=false;
        try{pin=manager!=null&&manager.isRequestPinAppWidgetSupported();}
        catch(IllegalStateException|SecurityException ignored){}
        String manual="Sur ton écran d’accueil, ouvre les widgets et choisis AR Pet pour avoir de ses nouvelles.";
        if(pin){
            var add=button(owner,"Ajouter le widget",LIGHT,FOREST,17);
            add.setOnClickListener(v->{
                try{
                    if(manager.requestPinAppWidget(new ComponentName(owner,GardenWidget.class),null,null))return;
                }catch(IllegalStateException|SecurityException|IllegalArgumentException ignored){}
                Toast.makeText(owner,manual,Toast.LENGTH_LONG).show();
            });
            body.addView(add,new LinearLayout.LayoutParams(-1,dp(owner,48)));
        }else body.addView(label(owner,manual,13,FOREST),line());
        gap(body,5);
        var close=button(owner,"Fermer",FOREST,Color.TRANSPARENT,16);
        close.setOnClickListener(v->dialog.dismiss());
        body.addView(close,new LinearLayout.LayoutParams(-1,dp(owner,48)));
        dialog.setContentView(scroll);
        var window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            scroll.setBackground(round(owner,PAPER,25));
            scroll.setClipToOutline(true);
            int width=owner.getResources().getDisplayMetrics().widthPixels;
            window.setLayout(Math.min(dp(owner,410),width-dp(owner,32)),-2);
        }
        dialog.show();
    }
}
