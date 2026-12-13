package fr.arpet.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.widget.CheckBox;
import android.widget.Toast;
import java.util.ArrayDeque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Only completed recordings enter here. Share the exact journal prefix or explicitly offer the MP4 alone.
 * The selected provider owns synchronization after a successful close. */
final class VideoDelivery {
    private static final int FOLDER=51, SINGLE=52;
    private static final int ACCESS=Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ArrayDeque<CapturePacket> queue=new ArrayDeque<>();
    private static boolean copying;
    private final ScreenRecording host;
    private AlertDialog dialog;
    private CapturePacket selected,checked;
    private boolean assigning;
    private int picking;
    private boolean closed;

    VideoDelivery(ScreenRecording host){this.host=host;}
    private Activity activity(){return host.getActivity();}
    private static SharedPreferences prefs(Context app){
        return app.getSharedPreferences("video_delivery",Context.MODE_PRIVATE);
    }
    private SharedPreferences prefs(){return prefs(activity());}
    private static void notice(Context app,String text){
        Toast.makeText(app,text,Toast.LENGTH_LONG).show();
    }
    static void saved(Context app,Uri uri,String name,long bytes,Uri log,long logBytes){
        var clip=new CapturePacket(uri,name,bytes,log,logBytes);
        prefs(app).edit().putString("last",uri.toString()).putString("name",name).putLong("size",bytes)
            .putString("log",clip.paired()?log.toString():null).putLong("logBytes",clip.logBytes).apply();
        queue.addLast(clip);
        ScreenRecording.presentVideo();
    }
    boolean selecting(){return !closed&&picking!=0;}
    void save(Bundle state){
        state.putInt("picker",picking);
        if(picking!=0&&selected!=null){
            state.putString("clip",selected.source.toString());
            state.putString("name",selected.name);
            state.putLong("bytes",selected.bytes);
            if(selected.paired()){
                state.putString("log",selected.log.toString());
                state.putLong("logBytes",selected.logBytes);
            }
        }
    }
    void restore(Bundle state){
        picking=state.getInt("picker");
        if(state.containsKey("clip"))
            selected=new CapturePacket(Uri.parse(state.getString("clip")),state.getString("name"),state.getLong("bytes"),
                state.containsKey("log")?Uri.parse(state.getString("log")):null,state.getLong("logBytes"));
    }
    void close(){
        closed=true;
        if(dialog!=null)dialog.dismiss();
    }
    private void show(AlertDialog.Builder builder){
        dialog=builder.create();
        dialog.show();
    }
    void present(){
        if(closed||picking!=0||copying||queue.isEmpty()||(dialog!=null&&dialog.isShowing()))return;
        if(assigning)return;
        if(checked!=queue.peekFirst()&&activity() instanceof ScreenRecording.VisitHost visit){
            checked=queue.peekFirst();
            assigning=true;
            if(visit.beforeVideoDelivery(()->{
                assigning=false;
                if(!closed)ScreenRecording.presentVideo();
            }))return;
            assigning=false;
        }
        CapturePacket clip=queue.removeFirst();
        checked=null;
        // A 0.9.6 grant for video alone never enables sharing the journal.
        if(clip.paired()&&prefs().getBoolean("autoPair",false)&&prefs().contains("tree"))
            copy(clip,Uri.parse(prefs().getString("tree","")),true,true);
        else offer(clip);
    }
    void settings(){
        if(copying){notice(activity(),"Copie en cours. L’original reste dans Films/ARPet.");return;}
        SharedPreferences p=prefs();
        boolean linked=p.contains("tree");
        String status=linked?p.getString("label","Dossier choisi")+(p.getBoolean("autoPair",false)
            ?" · copie automatique":" · sur demande"):"Aucun dossier mémorisé";
        String[] items={linked?"Changer de dossier":"Choisir le dossier AR Pet",
            linked?"Oublier le dossier et désactiver la copie":"Comment envoyer sur Drive ?",
            "Reprendre la dernière prise"};
        var settings=new AlertDialog.Builder(activity()).setTitle(status).setItems(items,(d,i)->{
            if(i==0)pick(null,true);
            else if(i==1){
                if(linked){
                    String old=p.getString("tree","");
                    p.edit().remove("tree").remove("label").remove("auto").remove("autoPair").remove("previous").apply();
                    release(activity().getApplicationContext(),old);
                    notice(activity(),"Dossier oublié. Aucune vidéo supprimée.");
                }else help();
            }else if(p.contains("last"))
                offer(new CapturePacket(Uri.parse(p.getString("last","")),p.getString("name",""),p.getLong("size",0),
                    p.contains("log")?Uri.parse(p.getString("log","")):null,p.getLong("logBytes",0)));
            else notice(activity(),"Aucune prise enregistrée avec cette version.");
        }).setNegativeButton("Fermer",null);
        if(linked)settings.setNeutralButton("Copie auto…",(d,i)->
            confirm(null,Uri.parse(p.getString("tree","")),p.getString("label","Dossier"),false));
        show(settings);
    }
    private void help(){
        show(new AlertDialog.Builder(activity()).setTitle("Dossier de test")
            .setMessage("Dans le sélecteur Android, ouvre Drive et choisis le dossier AR Pet. "
                +"Si Drive n’y figure pas, utilise « Ouvrir Drive » après la prise et confirme la destination. "
                +"Un dossier du téléphone seul ne synchronise rien.")
            .setPositiveButton("Choisir", (d,i)->pick(null,true)).setNegativeButton("Fermer",null));
    }
    private void offer(CapturePacket clip){
        boolean linked=prefs().contains("tree");
        String first=linked?"Copier vers "+prefs().getString("label","le dossier choisi"):"Choisir le dossier de copie…";
        String[] items={clip.paired()?"Ouvrir Drive avec les 2 fichiers":"Ouvrir Drive avec le MP4 seul",first,
            clip.paired()?"Enregistrer les deux dans un ZIP…":"Enregistrer une copie ailleurs…"};
        show(new AlertDialog.Builder(activity())
            .setTitle(clip.paired()?"Vidéo et journal prêts":"Vidéo seule · journal indisponible")
            .setItems(items,(d,i)->{
                if(i==0)share(clip);
                else if(i==1&&linked)confirm(clip,Uri.parse(prefs().getString("tree","")),prefs().getString("label","Dossier"),false);
                else pick(clip,i==1);
            }).setNegativeButton("Garder ici",null));
    }
    private void share(CapturePacket clip){
        try{
            host.startActivity(clip.forDrive(activity().getApplicationContext()));
            SessionLog.event("video.delivery","stage","drive_opened","file",clip.name,
                "bytes",clip.bytes,"journalBytes",clip.logBytes);
        }catch(RuntimeException unavailable){
            notice(activity(),clip.paired()?"Drive indisponible. Choisis où enregistrer le ZIP des deux fichiers.":
                "Drive indisponible. Choisis une destination dans Fichiers.");
            pick(clip,false);
        }
    }
    private void pick(CapturePacket clip,boolean tree){
        Intent intent=new Intent(tree?Intent.ACTION_OPEN_DOCUMENT_TREE:Intent.ACTION_CREATE_DOCUMENT);
        if(tree)intent.addFlags(ACCESS|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        else intent.addCategory(Intent.CATEGORY_OPENABLE).setType(clip.paired()?CapturePacket.ARCHIVE:CapturePacket.VIDEO)
            .putExtra(Intent.EXTRA_TITLE,clip.paired()?clip.zipName:clip.name);
        String previous=prefs().getString(tree?"tree":"previous",null);
        if(previous!=null)intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI,Uri.parse(previous));
        selected=clip;
        picking=tree?FOLDER:SINGLE;
        try{
            host.startActivityForResult(intent,picking);
            SessionLog.event("video.delivery","stage",tree?"folder_picker":"file_picker",
                "paired",clip!=null&&clip.paired());
        }
        catch(RuntimeException missing){
            picking=0;selected=null;
            notice(activity(),"Sélecteur indisponible. La vidéo reste sur le téléphone.");
            if(clip!=null)offer(clip);
        }
    }
    void result(int request,int result,Intent data){
        if(picking==0||request!=picking)return;
        picking=0;
        CapturePacket clip=selected;
        selected=null;
        Uri uri=data==null?null:data.getData();
        if(result!=Activity.RESULT_OK||uri==null||!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())){
            if(clip!=null)offer(clip);
            return;
        }
        if(request==SINGLE){
            if(clip!=null)copy(clip,uri,false,false);
            return;
        }
        if(!DocumentsContract.isTreeUri(uri)||(data.getFlags()&ACCESS)!=ACCESS){
            unavailable(clip);return;
        }
        Context app=activity().getApplicationContext();
        IO.execute(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            String label=folderName(app,uri);
            MAIN.post(()->{
                if(closed||activity()==null||activity().isFinishing())return;
                if(label==null)unavailable(clip);
                else confirm(clip,uri,label,true);
            });
        });
    }
    private void unavailable(CapturePacket clip){
        notice(activity(),"Ce dossier ne permet pas la copie. Tu peux ouvrir directement Drive après la prise.");
        if(clip!=null)offer(clip);
    }
    private static Uri folder(Uri tree){
        return DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
    }
    private static String folderName(Context app,Uri tree){
        String[] fields={DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_FLAGS};
        try(var cursor=app.getContentResolver().query(folder(tree),fields,null,null,null)){
            if(cursor==null||!cursor.moveToFirst()||cursor.isNull(0)
                ||(cursor.getInt(1)&DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE)==0)return null;
            var pm=app.getPackageManager();
            var provider=pm.resolveContentProvider(tree.getAuthority(),0);
            String source=provider==null?tree.getAuthority():provider.applicationInfo.loadLabel(pm).toString();
            return source+" · "+cursor.getString(0);
        }catch(RuntimeException error){return null;}
    }
    private void confirm(CapturePacket clip,Uri tree,String label,boolean fresh){
        CheckBox automatic=new CheckBox(activity());
        automatic.setText(R.string.video_auto);
        automatic.setChecked(!fresh&&prefs().getBoolean("autoPair",false));
        int pad=Math.round(20*activity().getResources().getDisplayMetrics().density);
        var panel=new android.widget.FrameLayout(activity());
        panel.setPadding(pad,0,pad,0);
        panel.addView(automatic);
        show(new AlertDialog.Builder(activity()).setTitle("Confirmer le dossier")
            .setMessage(label+"\n\nVérifie le compte et le dossier AR Pet. Seul un dossier synchronisé "
                +"envoie sur Drive. Les originaux restent sur le téléphone. "+
                (clip==null||clip.paired()?"Chaque copie inclut la vidéo et son journal de mesures.":"Journal indisponible pour cette vidéo."))
            .setView(panel)
            .setPositiveButton(clip==null?"Mémoriser":"Copier",(d,i)->{
                if(fresh){
                    try{activity().getContentResolver().takePersistableUriPermission(tree,ACCESS);}
                    catch(RuntimeException denied){unavailable(clip);return;}
                    String old=prefs().getString("tree",null);
                    if(old!=null&&!old.equals(tree.toString()))release(activity().getApplicationContext(),old);
                }
                prefs().edit().putString("tree",tree.toString()).putString("label",label)
                    .putBoolean("autoPair",automatic.isChecked()).apply();
                if(clip!=null)copy(clip,tree,true,false);
                else notice(activity(),"Dossier mémorisé.");
            }).setNegativeButton("Annuler",null));
    }
    private static void release(Context app,String old){
        IO.execute(()->{
            try{app.getContentResolver().releasePersistableUriPermission(Uri.parse(old),ACCESS);}
            catch(RuntimeException ignored){/* Already revoked. */}
        });
    }
    private void copy(CapturePacket clip,Uri destination,boolean tree,boolean auto){
        if(copying){notice(activity(),"Une copie est déjà en cours.");return;}
        Context app=activity().getApplicationContext();
        copying=true;
        notice(app,clip.paired()?"Copie vidéo + journal en cours. Garde AR Pet ouvert.":"Copie du MP4 en cours.");
        SessionLog.event("video.delivery","stage","begin","file",clip.name,"bytes",clip.bytes,"journalBytes",clip.logBytes,"tree",tree,"auto",auto);
        IO.execute(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            String error=clip.copy(app.getContentResolver(),destination,tree);
            MAIN.post(()->{
                copying=false;
                SessionLog.event("video.delivery","stage",error==null?"provider_closed":"failed",
                    "file",clip.name,"bytes",clip.bytes,"journalBytes",clip.logBytes,"tree",tree,"auto",auto,"error",error);
                if(error==null){
                    if(!tree)prefs(app).edit().putString("previous",destination.toString()).apply();
                    if(!clip.paired())notice(app,"Vidéo seule copiée.");
                    else if(tree)notice(app,"Vidéo et journal copiés dans le dossier choisi.");
                    else notice(app,"ZIP enregistré avec la vidéo et le journal.");
                }else{
                    if(tree)prefs(app).edit().putBoolean("autoPair",false).apply();
                    notice(app,"Échec de copie. Originaux conservés. Réessaie dans Vidéos, journaux et Drive.");
                }
                ScreenRecording.presentVideo();
            });
        });
    }
}
