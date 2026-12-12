package fr.arpet.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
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
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Only completed recordings enter here. No cloud credentials, live frames or log uploads.
 * The selected provider owns synchronization after a successful close. */
final class VideoDelivery {
    private static final String DRIVE="com.google.android.apps.docs", MIME="video/mp4";
    private static final int FOLDER=51, SINGLE=52;
    private static final int ACCESS=Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private record Clip(Uri source,String name,long bytes){}
    private static final ArrayDeque<Clip> queue=new ArrayDeque<>();
    private static boolean copying;
    private final ScreenRecording host;
    private AlertDialog dialog;
    private Clip selected;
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
    static void saved(Context app,Uri uri,String name,long bytes){
        prefs(app).edit().putString("last",uri.toString()).putString("name",name).putLong("size",bytes).apply();
        queue.addLast(new Clip(uri,name,bytes));
        ScreenRecording.presentVideo();
    }
    void save(Bundle state){
        state.putInt("picker",picking);
        if(picking!=0&&selected!=null){
            state.putString("clip",selected.source.toString());
            state.putString("name",selected.name);
            state.putLong("bytes",selected.bytes);
        }
    }
    void restore(Bundle state){
        picking=state.getInt("picker");
        if(state.containsKey("clip"))
            selected=new Clip(Uri.parse(state.getString("clip")),state.getString("name"),state.getLong("bytes"));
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
        Clip clip=queue.removeFirst();
        if(prefs().getBoolean("auto",false)&&prefs().contains("tree"))
            copy(clip,Uri.parse(prefs().getString("tree","")),true,true);
        else offer(clip);
    }
    void settings(){
        if(copying){notice(activity(),"Copie en cours. L’original reste dans Films/ARPet.");return;}
        SharedPreferences p=prefs();
        boolean linked=p.contains("tree");
        String status=linked?p.getString("label","Dossier choisi")+(p.getBoolean("auto",false)
            ?" · copie automatique":" · sur demande"):"Aucun dossier mémorisé";
        String[] items={linked?"Changer de dossier":"Choisir le dossier AR Pet",
            linked?"Oublier le dossier et désactiver la copie":"Comment envoyer sur Drive ?",
            "Reprendre la dernière vidéo"};
        var settings=new AlertDialog.Builder(activity()).setTitle(status).setItems(items,(d,i)->{
            if(i==0)pick(null,true);
            else if(i==1){
                if(linked){
                    String old=p.getString("tree","");
                    p.edit().remove("tree").remove("label").remove("auto").remove("previous").apply();
                    release(activity().getApplicationContext(),old);
                    notice(activity(),"Dossier oublié. Aucune vidéo supprimée.");
                }else help();
            }else if(p.contains("last"))
                offer(new Clip(Uri.parse(p.getString("last","")),p.getString("name",""),p.getLong("size",0)));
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
    private void offer(Clip clip){
        boolean linked=prefs().contains("tree");
        String first=linked?"Copier vers "+prefs().getString("label","le dossier choisi"):"Choisir un dossier pour les vidéos";
        String[] items={first,"Ouvrir Drive avec le MP4","Enregistrer une copie ailleurs…"};
        show(new AlertDialog.Builder(activity()).setTitle("Vidéo enregistrée · Films/ARPet")
            .setItems(items,(d,i)->{
                if(i==0&&linked)confirm(clip,Uri.parse(prefs().getString("tree","")),prefs().getString("label","Dossier"),false);
                else if(i==0)pick(clip,true);
                else if(i==1)share(clip);
                else pick(clip,false);
            }).setNegativeButton("Garder ici",null));
    }
    private void share(Clip clip){
        if(ContentResolver.SCHEME_CONTENT.equals(clip.source.getScheme())){
            Intent send=new Intent(Intent.ACTION_SEND).setPackage(DRIVE).setType(MIME)
                .putExtra(Intent.EXTRA_STREAM,clip.source).putExtra(Intent.EXTRA_TITLE,clip.name)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(ClipData.newRawUri("Vidéo AR Pet",clip.source));
            try{
                host.startActivity(send);
                SessionLog.event("video.delivery","stage","drive_opened","file",clip.name);
                return;
            }catch(RuntimeException unavailable){
                notice(activity(),"Envoi direct indisponible. Choisis la destination dans Fichiers.");
            }
        }
        // Never expose a legacy file:// URI to another application.
        pick(clip,false);
    }
    private void pick(Clip clip,boolean tree){
        Intent intent=new Intent(tree?Intent.ACTION_OPEN_DOCUMENT_TREE:Intent.ACTION_CREATE_DOCUMENT);
        if(tree)intent.addFlags(ACCESS|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        else intent.addCategory(Intent.CATEGORY_OPENABLE).setType(MIME).putExtra(Intent.EXTRA_TITLE,clip.name);
        String previous=prefs().getString(tree?"tree":"previous",null);
        if(previous!=null)intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI,Uri.parse(previous));
        selected=clip;
        picking=tree?FOLDER:SINGLE;
        try{host.startActivityForResult(intent,picking);}
        catch(RuntimeException missing){
            picking=0;
            notice(activity(),"Sélecteur indisponible. La vidéo reste sur le téléphone.");
            if(clip!=null)offer(clip);
        }
    }
    void result(int request,int result,Intent data){
        if(picking==0||request!=picking)return;
        picking=0;
        Clip clip=selected;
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
    private void unavailable(Clip clip){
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
    private void confirm(Clip clip,Uri tree,String label,boolean fresh){
        CheckBox automatic=new CheckBox(activity());
        automatic.setText(R.string.video_auto);
        automatic.setChecked(!fresh&&prefs().getBoolean("auto",false));
        int pad=Math.round(20*activity().getResources().getDisplayMetrics().density);
        var panel=new android.widget.FrameLayout(activity());
        panel.setPadding(pad,0,pad,0);
        panel.addView(automatic);
        show(new AlertDialog.Builder(activity()).setTitle("Confirmer le dossier")
            .setMessage(label+"\n\nVérifie le compte et le dossier AR Pet. Seul un dossier synchronisé "
                +"envoie sur Drive. L’original reste dans Films/ARPet. Les journaux restent privés.")
            .setView(panel)
            .setPositiveButton(clip==null?"Mémoriser":"Copier",(d,i)->{
                if(fresh){
                    try{activity().getContentResolver().takePersistableUriPermission(tree,ACCESS);}
                    catch(RuntimeException denied){unavailable(clip);return;}
                    String old=prefs().getString("tree",null);
                    if(old!=null&&!old.equals(tree.toString()))release(activity().getApplicationContext(),old);
                }
                prefs().edit().putString("tree",tree.toString()).putString("label",label)
                    .putBoolean("auto",automatic.isChecked()).apply();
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
    private void copy(Clip clip,Uri destination,boolean tree,boolean auto){
        if(copying){notice(activity(),"Une copie est déjà en cours.");return;}
        Context app=activity().getApplicationContext();
        copying=true;
        notice(app,"Copie du MP4 en cours. Garde AR Pet ouvert.");
        SessionLog.event("video.delivery","stage","begin","file",clip.name,"bytes",clip.bytes,"tree",tree,"auto",auto);
        IO.execute(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            String error=write(app.getContentResolver(),clip,destination,tree);
            MAIN.post(()->{
                copying=false;
                SessionLog.event("video.delivery","stage",error==null?"provider_closed":"failed",
                    "file",clip.name,"bytes",clip.bytes,"tree",tree,"auto",auto,"error",error);
                if(error==null){
                    if(!tree)prefs(app).edit().putString("previous",destination.toString()).apply();
                    notice(app,"Copie terminée. Vérifie la synchronisation dans Drive.");
                }else{
                    if(tree)prefs(app).edit().putBoolean("auto",false).apply();
                    notice(app,"Échec de copie. Original conservé. Réessaie dans Vidéos et Drive.");
                }
                ScreenRecording.presentVideo();
            });
        });
    }

    private static String write(ContentResolver resolver,Clip clip,Uri target,boolean tree){
        Uri created=null;
        try(var in=resolver.openInputStream(clip.source)){
            if(in==null)throw new IOException();
            if(tree){
                Uri child=DocumentsContract.createDocument(resolver,folder(target),MIME,clip.name);
                if(child==null||child.equals(clip.source)||child.equals(folder(target)))throw new IOException();
                created=child;
                target=child;
            }
            if(target.equals(clip.source))throw new IOException();
            if(!tree){
                // The picker may return a document aliasing our own recording.
                // Never truncate an existing video even under a different URI.
                try(var cursor=resolver.query(target,new String[]{DocumentsContract.Document.COLUMN_SIZE},null,null,null)){
                    if(cursor!=null&&cursor.moveToFirst()&&!cursor.isNull(0)&&cursor.getLong(0)>0)
                        throw new IOException("Destination occupied");
                }
            }
            try(var out=resolver.openOutputStream(target,"w")){
                ClipCopy.transfer(in,out,clip.bytes);
            }
            return null;
        }catch(IOException|RuntimeException failure){
            // A one-shot picker can return an existing document. Only discard
            // a partial child we created ourselves in the granted tree.
            if(created!=null)try{DocumentsContract.deleteDocument(resolver,created);}
            catch(IOException|RuntimeException ignored){/* Provider unavailable. */}
            return failure.getClass().getSimpleName();
        }
    }
}
