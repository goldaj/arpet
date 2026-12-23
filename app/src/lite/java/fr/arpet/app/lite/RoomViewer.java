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
import java.util.concurrent.Executors;
import static fr.arpet.app.Ui.*;

/** One foreground model per selected room. Camera origins stay private. */
final class RoomViewer {
    interface Source {void plan(String name,RoomAtlas.Edit edit,java.util.function.Consumer<RoomAtlas.Plan> ready);}
    private final Context c;
    private final String name;
    private final Source source;
    private boolean saving;
    private final Dialog dialog;
    private final RoomAtlas.Plan room;
    private final RoomPlanView view;
    private final Button target;
    private final Button[] layers=new Button[3];
    private final TextView summary,detail,legend;
    private final java.util.concurrent.ExecutorService worker=Executors.newSingleThreadExecutor();
    private RoomRelief.Model model;
    private Layer mode=Layer.RELIEF;
    private final boolean wide;

    static Dialog open(Context c,String name,RoomAtlas.Plan plan){
        return open(c,name,plan,null);
    }
    static Dialog open(Context c,String name,RoomAtlas.Plan plan,Source source){
        if(c instanceof android.app.Activity a&&(a.isFinishing()||a.isDestroyed()))return null;
        var reader=new RoomViewer(c,name,plan,source);
        reader.dialog.show();
        if(plan.hasShape())reader.rebuild();
        return reader.dialog;
    }
    private static String count(int n,String one,String many){return n+" "+(n==1?one:many);}
    private static void oneLine(TextView text){
        text.setSingleLine(true);text.setEllipsize(TextUtils.TruncateAt.END);
    }
    private RoomViewer(Context c,String name,RoomAtlas.Plan plan,Source source){
        this.c=c;room=plan;this.source=source;this.name=name;
        dialog=new Dialog(c,android.R.style.Theme_Material_Light_NoActionBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setOnDismissListener(d->worker.shutdownNow());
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
        summary=label(c,"",13,MUTED);oneLine(summary);fit(summary,10,14);summary.setGravity(Gravity.CENTER_VERTICAL);
        var header=wide?controls:stage;
        if(room.draft()!=null&&source!=null){
            var facts=row(c);share(facts,summary,44,2.1f);
            var locate=action(facts,"Situer",1,()->{
                if(!saving)RoomPlacement.open(c,room,t->update(room.draft().place(t)));
            });
            locate.setContentDescription("Situer des mesures en attente sur ce plan");
            tint(locate,FOREST,0xFFFFDB9D,12);
            header.addView(facts);gap(header,5);
        }else header.addView(summary,new LinearLayout.LayoutParams(-1,dp(c,26)));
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
        if(!room.hasShape()){
            int frames=room.frames();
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
    private void update(RoomAtlas.Pin pin){
        if(saving||source==null||!dialog.isShowing())return;
        saving=true;var prior=summary.getText();summary.setText("Mise à jour du plan…");
        source.plan(name,new RoomAtlas.Edit(room.latestEdit(),pin),next->{
            if(!dialog.isShowing())return;
            saving=false;
            if(next==null){summary.setText(prior);return;}
            dialog.dismiss();open(c,name,next,source);
        });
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
    private void rebuild(){
        target.setEnabled(false);summary.setText("Reconstruction de la pièce…");
        worker.execute(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            long start=System.nanoTime();var result=RoomRelief.build(room.map(),room.edges());
            if(Thread.currentThread().isInterrupted())return;
            if(SessionLog.enabled())SessionLog.event("lite.roomPlan","frames",room.frames(),"visits",room.visits(),
                "situatedShots",room.situated(),"waitingPoints",room.waitingPoints(),"waitingEdges",room.waitingEdges(),
                "points",result.points().size(),"faces",result.faces().size(),"edges3d",result.edges().size(),"holes",result.missing(),
                "weak",result.weak(),"targets",result.targets().size(),"captions",result.captions().size(),"elapsedNs",System.nanoTime()-start);
            view.post(()->{
                if(!dialog.isShowing())return;
                model=result;view.show(model);setMode(mode);
                String facts=count(room.visits(),"visite","visites")+"  ·  "+count(room.frames(),"vue","vues")+
                    "  ·  "+count(model.points().size(),"point","points")+(room.pending()&&room.draft()==null?"  ·  À compléter":"");
                summary.setText(facts);
                view.setContentDescription("Plan de la pièce. "+facts+". "+
                    count(model.missing(),"case","cases")+" sans mesure entre les observations.");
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
        var stats=room.map().stats();
        String text=count(room.visits(),"visite","visites")+" · "+count(room.frames(),"vue géométrique","vues géométriques")+
            " dans cette pièce. Chaque visite complète le même plan.";
        long last=0;int recovered=0,fine=0,later=0;
        for(var p:room.map().dots()){
            if(p.reconstructed()||p.replayed())recovered++;
            if(p.detail())fine++;
            if(p.later())later++;
            last=Math.max(last,p.seen());
        }
        if(room.hasShape()){
            text+="\n\n"+count(stats.cells(),"point situé","points situés")+" · "+
                count(stats.stable(),"point consolidé","points consolidés");
            if(last>0)text+="\nDernière mesure affichée "+DateUtils.getRelativeTimeSpanString(last,System.currentTimeMillis(),DateUtils.MINUTE_IN_MILLIS)+".";
            if(model!=null)text+="\n"+count(model.faces().size(),"triangle","triangles")+" entre points voisins.";
            if(model!=null&&!model.captions().isEmpty())text+="\nLes étiquettes indiquent la hauteur estimée des surfaces. Un nom suivi de ? est une hypothèse.";
            if(!room.edges().isEmpty())text+="\n"+count(room.edges().size(),"arête mesurée","arêtes mesurées")+" sous plusieurs angles. Touche un trait blanc pour sa longueur.";
            if(recovered>0)text+="\n"+count(recovered,"point retrouvé","points retrouvés")+" par recoupement de vues.";
            if(fine>0)text+="\n"+count(fine,"mesure fine","mesures fines")+" dans les observations conservées.";
            if(later>0)text+="\n"+count(later,"point vérifié","points vérifiés")+" après le passage de la caméra.";
            text+="\n\nEn visite, le débit en mes./s compte les mesures des trois dernières secondes. "+
                "Plusieurs mesures du même endroit peuvent former un seul point.";
            if(stats.disputed()>0)text+="\n"+count(stats.disputed(),"position à revérifier","positions à revérifier")+".";
            text+=RoomParts.summarize(room.map().dots()).description();
        }
        if(room.empty()>0)text+="\n\n"+count(room.empty(),"vue conservée","vues conservées")+" sans relief exploitable.";
        if(room.pending()){
            text+="\n\nMesures à situer dans la pièce\n"+count(room.waitingPoints(),"point","points")+
                (room.waitingEdges()>0?" · "+count(room.waitingEdges(),"arête","arêtes"):"")+
                ". Le plan les conserve en mémoire. Pour aider à les situer, repars d’un meuble déjà visible et balaie lentement la pièce en gardant un bord et du sol en commun.";
        }
        if(room.manual()>0)text+="\n\n"+count(room.manual(),"placement manuel","placements manuels")+
            " sur le dessin uniquement. Un raccord mesuré prend la priorité.";
        text+="\n\nFais glisser pour tourner. À deux doigts, zoome ou déplace le plan. Recentrer montre toute la pièce mesurée."+
            "\n\nLes surfaces sont estimées. Une case vide de 36 cm peut être une ouverture. Ce qui reste hors du scan est inconnu.";
        var info=new AlertDialog.Builder(c).setTitle("Plan de la pièce").setMessage(text).setPositiveButton("Fermer",null);
        if(room.latestEdit()>0&&source!=null)info.setNeutralButton("Annuler le dernier placement",(d,i)->update(null));
        info.show();
    }
}
