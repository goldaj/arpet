package fr.arpet.app.lite;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AtomicFile;
import android.widget.Toast;
import fr.arpet.app.SessionLog;
import java.io.File;
import java.io.IOException;

/** Access only from the foreground spatial worker except the read-only UI summaries. */
final class PlaceShelf {
    private final Context app;
    private final AtomicFile file;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private PlaceBook book=new PlaceBook();
    private boolean loaded;
    private volatile String[] names=new String[0];
    private String announced="";
    private long lastMessage;
    PlaceShelf(Context app){
        this.app=app;file=new AtomicFile(new File(app.getNoBackupFilesDir(),"places.v1"));
    }
    void note(String message){ui.post(()->Toast.makeText(app,message,Toast.LENGTH_SHORT).show());}
    String[] names(){return names.clone();}
    void open(){
        if(loaded)return;
        if(file.getBaseFile().exists()){
            try{
                if(file.getBaseFile().length()>65536)throw new IOException("size");
                book=PlaceBook.decode(file.readFully());
            }catch(IOException ex){
                note("Mémoire des lieux illisible · recrée tes lieux dans Réglages");
                SessionLog.event("lite.placeError","read",true);
            }
        }
        loaded=true;names=book.names();
    }
    void startVisit(){open();book.startVisit();announced="";}
    void interrupt(){book.interrupt();announced="";}
    void learn(String name){
        open();
        if(book.remember(name,SystemClock.elapsedRealtimeNanos()))note("Montre le lieu lentement sous plusieurs angles pendant 12 s");
        else note("Nom non valide ou mémoire pleine · oublie un lieu");
    }
    void forget(String name){
        open();
        if(name==null)book.clear();else book.forget(name);
        announced="";
        if(save())note(name==null?"Lieux oubliés":"Lieu oublié");
    }
    private boolean save(){
        try{
            if(book.size()==0){
                file.delete();
                if(file.getBaseFile().exists())throw new IOException("delete");
            }else{
                byte[] bytes=book.encode();
                var stream=file.startWrite();
                try{stream.write(bytes);file.finishWrite(stream);}
                catch(IOException ex){file.failWrite(stream);throw ex;}
            }
            names=book.names();
            return true;
        }catch(IOException ex){
            loaded=false;book.clear();names=new String[0];
            note("Écriture des lieux impossible · vérifie le stockage");
            SessionLog.event("lite.placeError","read",false);
            return false;
        }
    }
    PlaceBook.Reading observe(DepthSweep.View view){
        open();
        if(book.size()==0&&!book.learning())return null;
        var print=PlacePrint.extract(view.image(),view.mask());
        var result=book.observe(print,view.camera().time());
        if(result.timedOut())note("Lieu non ajouté · vise des détails fixes et distinctifs");
        if(result.changed()&&!save())return null;
        if(!result.known())announced="";
        else if(!result.name().equals(announced)&&view.camera().time()-lastMessage>4_000_000_000L){
            announced=result.name();lastMessage=view.camera().time();
            // The chosen name must never pass through the logged status line.
            note(result.learning()?"Lieu mémorisé · "+announced:"Moka reconnaît "+announced+" · visite "+result.visits());
        }
        return result;
    }
}
