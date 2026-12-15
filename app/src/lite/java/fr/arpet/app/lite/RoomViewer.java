package fr.arpet.app.lite;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import fr.arpet.app.SessionLog;
import fr.arpet.app.lite.RoomPlanView.Layer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import static fr.arpet.app.Ui.*;

/** Foreground-only viewer. Geometry is derived on demand for the selected
 * zone, never on a camera thread and never saved into the source archive. */
final class RoomViewer {
    private final Context c;
    private final Dialog dialog;
    private final List<RoomArchive.Zone> zones=new ArrayList<>();
    private final RoomPlanView view;
    private final Button selector,target;
    private final Button[] layers=new Button[3];
    private final TextView summary,detail,legend;
    private final java.util.concurrent.ExecutorService worker=Executors.newSingleThreadExecutor();
    private Future<?> job;
    private RoomRelief.Model model;
    private int index,request;
    private int frames,stable,empty;
    private Layer mode=Layer.RELIEF;
    private final boolean wide;

    static Dialog open(Context c,String name,List<RoomArchive.Zone> archived){
        if(c instanceof android.app.Activity a&&(a.isFinishing()||a.isDestroyed()))return null;
        var reader=new RoomViewer(c,name,archived);
        reader.dialog.show();
        if(!reader.zones.isEmpty())reader.choose(0);
        return reader.dialog;
    }
    private static String count(int n,String one,String many){return n+" "+(n==1?one:many);}
    private static void oneLine(TextView text){
        text.setSingleLine(true);text.setEllipsize(TextUtils.TruncateAt.END);
    }
    private RoomViewer(Context c,String name,List<RoomArchive.Zone> archived){
        this.c=c;
        for(var z:archived){
            frames+=z.frames();stable+=z.map().stats().stable();
            if(z.empty())empty+=z.frames();else zones.add(z);
        }
        // Prefer useful relief over a long recording with few measured rays.
        zones.sort(Comparator.comparingLong((RoomArchive.Zone z)->z.map().dots().size()+z.edges().size()+4L*z.map().stats().stable()).reversed());
        dialog=new Dialog(c,android.R.style.Theme_Material_Light_NoActionBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setOnDismissListener(d->{request++;worker.shutdownNow();});
        var screen=c.getResources().getDisplayMetrics();
        wide=screen.widthPixels>screen.heightPixels&&screen.widthPixels>dp(c,550);
        var page=column(c);page.setFitsSystemWindows(true);page.setBackgroundColor(PAPER);
        var root=column(c);pad(root,12,8);page.addView(root,new LinearLayout.LayoutParams(-1,-1));
        var heading=row(c);root.addView(heading);
        var title=label(c,name,22,INK);emphasis(title);oneLine(title);
        share(heading,title,44,1f);title.setGravity(Gravity.CENTER_VERTICAL);
        var info=action(heading,"Détails",.49f,this::info);
        info.setContentDescription("Détails de la carte");
        action(heading,"Fermer",.49f,dialog::dismiss);gap(root,5);
        var stage=wide?row(c):column(c);root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        var controls=column(c);
        var canvas=new FrameLayout(c);
        detail=label(c,"",13,MUTED);detail.setMinLines(2);detail.setGravity(Gravity.CENTER_VERTICAL);
        detail.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        view=new RoomPlanView(c,detail::setText);
        canvas.addView(view,new FrameLayout.LayoutParams(-1,-1));
        var zoom=column(c);
        zoomButton(zoom,"+","Agrandir",1.4);gap(zoom,4);zoomButton(zoom,"−","Réduire",1/1.4);
        var at=new FrameLayout.LayoutParams(dp(c,44),-2,Gravity.BOTTOM|Gravity.END);
        at.setMargins(0,0,dp(c,8),dp(c,9));canvas.addView(zoom,at);
        selector=button(c,"Choisir une zone",FOREST,FAINT,12);fit(selector,11,15);
        selector.setOnClickListener(v->{if(zones.size()>1)select();else info();});
        summary=label(c,"",13,MUTED);oneLine(summary);summary.setGravity(Gravity.CENTER_VERTICAL);
        var header=wide?controls:stage;
        header.addView(selector,new LinearLayout.LayoutParams(-1,dp(c,44)));
        header.addView(summary,new LinearLayout.LayoutParams(-1,dp(c,26)));
        if(wide){
            stage.addView(canvas,new LinearLayout.LayoutParams(0,-1,1));
            gap(stage,10);var scroll=new ScrollView(c);scroll.addView(controls);
            stage.addView(scroll,new LinearLayout.LayoutParams(dp(c,265),-1));
        }else{
            stage.addView(canvas,new LinearLayout.LayoutParams(-1,0,1));
            stage.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        }
        gap(controls,7);
        var modes=row(c);controls.addView(modes);
        layers[0]=action(modes,"Relief",1,()->setMode(Layer.RELIEF));
        layers[1]=action(modes,"Points",1,()->setMode(Layer.POINTS));
        layers[2]=action(modes,"À revoir",1.2f,()->setMode(Layer.COVERAGE));
        gap(controls,4);
        legend=label(c,"",12,FOREST);legend.setGravity(Gravity.CENTER_VERTICAL);
        controls.addView(legend,new LinearLayout.LayoutParams(-1,-2));
        controls.addView(detail,new LinearLayout.LayoutParams(-1,-2));
        gap(controls,6);
        var actions=row(c);controls.addView(actions);
        action(actions,"Dessus",1,()->{view.reset(true);message();});
        action(actions,"Recentrer",1.15f,()->{view.reset(false);message();});
        target=action(actions,"À scanner",1.22f,()->{
            if(mode!=Layer.COVERAGE)setMode(Layer.COVERAGE);
            view.next();
        });
        tint(target,LIGHT,FOREST,12);
        if(zones.isEmpty()){
            stage.removeAllViews();
            var intro=label(c,"Aucun relief mesuré pour le moment",21,INK);emphasis(intro);
            var help=label(c,frames==0?"Les anciennes vues servent à reconnaître ce lieu.":
                count(frames,"vue conservée","vues conservées")+". Aucune profondeur suffisante pour construire le plan.",16,MUTED);
            var text=column(c);pad(text,8,14);text.addView(intro);gap(text,8);text.addView(help);gap(text,12);
            text.addView(label(c,"Dans Lite, sélectionne ce lieu puis décale-toi lentement en gardant un bord de meuble et le sol dans le cadre.",16,FOREST));
            var scroll=new ScrollView(c);scroll.addView(text);stage.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
        }
        dialog.setContentView(page);var window=dialog.getWindow();
        if(window!=null)window.setLayout(-1,-1);
    }
    private void zoomButton(LinearLayout box,String title,String description,double factor){
        var b=button(c,title,LIGHT,GLASS,12);b.setTextSize(21);b.setContentDescription(description);
        b.setOnClickListener(v->view.zoom(factor));box.addView(b,new LinearLayout.LayoutParams(-1,dp(c,44)));
    }
    private Button action(LinearLayout row,String text,float weight,Runnable run){
        if(row.getChildCount()>0)gap(row,5);
        var b=button(c,text,FOREST,FAINT,12);fit(b,11,15);b.setOnClickListener(v->run.run());
        share(row,b,44,weight);return b;
    }
    private void select(){
        String[] names=new String[zones.size()];
        for(int i=0;i<names.length;i++){
            var z=zones.get(i);var stats=z.map().stats();
            names[i]="Zone "+(i+1)+"  ·  "+count(stats.cells(),"pt","pts")+"  ·  "+count(stats.stable(),"consolidé","consolidés")+
                (z.edges().isEmpty()?"":"  ·  "+count(z.edges().size(),"arête","arêtes"));
        }
        new AlertDialog.Builder(c).setTitle("Zones positionnées séparément")
            .setSingleChoiceItems(names,index,(d,i)->{d.dismiss();if(i!=index)choose(i);})
            .setNegativeButton("Retour",null).show();
    }
    private void choose(int i){
        index=i;int generation=++request;
        if(job!=null)job.cancel(true);
        var z=zones.get(i);
        model=null;view.show(null);
        selector.setText("Zone "+(i+1)+" / "+zones.size()+"   ·   "+count(z.frames(),"vue","vues")+
            (zones.size()>1?"    ▾":""));
        target.setEnabled(false);summary.setText("Reconstruction de la zone…");
        detail.setText("");legend.setText("");
        job=worker.submit(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            long start=System.nanoTime();var result=RoomRelief.build(z.map(),z.edges());
            if(Thread.currentThread().isInterrupted())return;
            if(SessionLog.enabled())SessionLog.event("lite.roomPlan","frames",z.frames(),"sources",z.sources(),
                "points",result.points().size(),"faces",result.faces().size(),"edges3d",result.edges().size(),"holes",result.missing(),
                "weak",result.weak(),"targets",result.targets().size(),"elapsedNs",System.nanoTime()-start);
            view.post(()->{
                if(request!=generation||!dialog.isShowing())return;
                model=result;view.show(model);setMode(mode);
                var stats=z.map().stats();
                summary.setText(count(stats.cells(),"point","points")+"  ·  "+count(stats.stable(),"consolidé","consolidés")+"  ·  "+count(model.faces().size(),"triangle","triangles"));
                view.setContentDescription("Plan 3D. "+selector.getText()+". "+summary.getText()+". "+
                    count(model.missing(),"zone","zones")+" sans mesure entre les observations.");
            });
        });
    }
    private void setMode(Layer next){
        mode=next;view.mode(next);
        for(int i=0;i<layers.length;i++){
            boolean active=i==next.ordinal();
            tint(layers[i],active?LIGHT:FOREST,active?FOREST:FAINT,12);
            layers[i].setSelected(active);
        }
        legend.setText(switch(next){
            case RELIEF->"Vert · sol     Or · relief     Bleu · paroi     Gris · fragile";
            case POINTS->"Vert · sol     Or · relief     Gris · fragile     × · modifié";
            case COVERAGE->"Vert · étayé     Or · peu vu     □ · non mesuré     × · modifié";
        });
        message();
    }
    private void message(){
        boolean suggestions=model!=null&&!model.targets().isEmpty();
        target.setEnabled(suggestions);
        target.setText(mode==Layer.COVERAGE?"Suivant":"À scanner");
        if(model==null)return;
        detail.setText(switch(mode){
            case COVERAGE->suggestions?count(model.missing(),"case","cases")+" sans mesure · "+
                count(model.weak(),"fragile","fragiles")+". Touche un numéro ou une case pour le détail.":"Aucun manque local repéré. Les parties hors du scan restent inconnues.";
            case RELIEF->!model.edges().isEmpty()?"Glisse pour tourner. Pince pour zoomer. Touche une arête blanche pour sa longueur ou un point pour sa hauteur.":model.faces().isEmpty()?"Points trop espacés pour relier les surfaces. Consulte « À revoir ».":
                "Glisse pour tourner. À deux doigts, zoome ou déplace le plan. Touche un point pour sa hauteur.";
            case POINTS->"Touche un point pour lire sa hauteur et ses angles. Deux appuis rapides agrandissent la vue.";
        });
    }
    private void info(){
        String text=count(frames,"vue géométrique archivée","vues géométriques archivées")+" · "+count(stable,"repère consolidé","repères consolidés")+".";
        if(empty>0)text+="\n"+count(empty,"vue conservée","vues conservées")+" sans relief dans leur zone.";
        if(!zones.isEmpty()){
            var z=zones.get(index);var stats=z.map().stats();long last=0;int recovered=0;
            for(var p:z.map().dots()){
                if(p.reconstructed())recovered++;
                last=Math.max(last,p.seen());
            }
            text+="\n\nZone "+(index+1)+" · "+count(z.frames(),"vue","vues");
            if(last>0)text+=" · "+DateUtils.getRelativeTimeSpanString(last,System.currentTimeMillis(),DateUtils.MINUTE_IN_MILLIS);
            if(!z.edges().isEmpty())text+="\n"+count(z.edges().size(),"arête mesurée","arêtes mesurées")+" sous plusieurs angles. Touche un trait blanc pour sa longueur.";
            if(recovered>0)text+="\n"+count(recovered,"point reconstitué","points reconstitués")+" à partir des vues archivées, pour le plan uniquement.";
            if(z.sources()>1)text+="\n"+z.sources()+" zones superposées après vérification.";
            text+="\n"+count(stats.sectors(),"direction","directions")+" sur 16 · "+count(stats.disputed(),"point contesté","points contestés")+z.parts().description();
            text+="\n\nChaque zone possède son propre repère. Les triangles clairs reposent sur plusieurs appuis. Les plus pâles restent incertains."+
                "\n\n« À revoir » indique des groupes de 36 cm. Une case vide entre des points peut être un passage. Les limites de la pièce restent inconnues au-delà du scan."+
                "\n\nPour compléter la carte, reviens dans Lite et choisis le même lieu. Montre les mêmes objets depuis deux côtés en laissant un peu de sol visible.";
        }
        new AlertDialog.Builder(c).setTitle("Lecture du plan").setMessage(text).setPositiveButton("Fermer",null).show();
    }
}
