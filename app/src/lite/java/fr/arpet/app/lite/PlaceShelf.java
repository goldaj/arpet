package fr.arpet.app.lite;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AtomicFile;
import android.widget.Toast;
import fr.arpet.app.SessionLog;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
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
    private byte[] read() throws IOException {
        // Open first to allow AtomicFile to recover a legacy .bak file.
        try(var in=file.openRead()){
            var bytes=new ByteArrayOutputStream();
            byte[] data=new byte[4096];
            for(int n;(n=in.read(data))>0;){
                if(bytes.size()+n>65536)throw new IOException("size");
                bytes.write(data,0,n);
            }
            return bytes.toByteArray();
        }
    }
    void open(){
        if(loaded)return;
        try{
            book=PlaceBook.decode(read());
        }catch(FileNotFoundException empty){
            book=new PlaceBook();
        }catch(IOException ex){
            note("Mémoire des lieux illisible · recrée tes lieux dans Réglages");
            SessionLog.event("lite.placeError","read",true);
        }
        loaded=true;names=book.names();
    }
    void startVisit(){open();book.startVisit();announced="";}
    void discontinuity(){book.discontinuity();}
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
                if(!java.util.Arrays.equals(bytes,read()))throw new IOException("verification");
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
        else if(!result.name().equals(announced)&&(lastMessage==0||view.camera().time()-lastMessage>4_000_000_000L)){
            announced=result.name();lastMessage=view.camera().time();
            // The chosen name must never pass through the logged status line.
            note(result.learning()?"Lieu mémorisé · "+announced:"Lieu reconnu · "+announced+" · visite "+result.visits());
        }
        return result;
    }
}
