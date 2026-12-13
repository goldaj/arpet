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
    private volatile PlaceBook.Info[] summary=new PlaceBook.Info[0];
    private String announced="";
    private long lastMessage;
    private volatile long until;
    private volatile int captured;
    PlaceShelf(Context app){
        this.app=app;file=new AtomicFile(new File(app.getNoBackupFilesDir(),"places.v1"));
    }
    void note(String message){ui.post(()->Toast.makeText(app,message,Toast.LENGTH_SHORT).show());}
    PlaceBook.Info[] summary(){return summary.clone();}
    String progress(){
        long left=until-SystemClock.elapsedRealtimeNanos();
        if(left<=0)return "";
        long seconds=(left+999_999_999L)/1_000_000_000L;
        return "Lieu · "+captured+"/"+PlaceBook.VIEWS+" vues · encore "+seconds+" s";
    }
    private byte[] read() throws IOException {
        // Open first to allow AtomicFile to recover a legacy .bak file.
        try(var in=file.openRead()){
            var bytes=new ByteArrayOutputStream();
            byte[] data=new byte[4096];
            for(int n;(n=in.read(data))>0;){
                if(bytes.size()+n>PlaceBook.MAX_BYTES)throw new IOException("size");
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
        loaded=true;summary=book.summary();
    }
    void startVisit(){open();book.startVisit();announced="";lastMessage=until=0;}
    void discontinuity(){book.discontinuity();}
    void interrupt(){book.interrupt();announced="";until=0;}
    void learn(String name){
        open();
        if(book.remember(name,SystemClock.elapsedRealtimeNanos())){
            captured=book.captured();until=book.deadline();
            note("Montre le lieu lentement sous plusieurs angles pendant 12 s");
        }else note("Nom non valide ou mémoire pleine · oublie un lieu");
    }
    void forget(String name){
        open();
        if(name==null)book.clear();else book.forget(name);
        announced="";until=0;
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
            summary=book.summary();
            return true;
        }catch(IOException ex){
            loaded=false;book.clear();summary=new PlaceBook.Info[0];until=0;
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
        captured=book.captured();until=book.deadline();
        if(result.timedOut())note("Vue non ajoutée · vise des détails fixes et distinctifs");
        if(result.changed()&&!save())return null;
        // A brief loss, a pose reset or a long inference does not start
        // another visit. Only announce a change to another confirmed place.
        if(result.known()&&!result.name().equals(announced)&&
                (lastMessage==0||view.camera().time()-lastMessage>4_000_000_000L)){
            announced=result.name();lastMessage=view.camera().time();
            // The chosen name must never pass through the logged status line.
            note(result.learning()?"Lieu mémorisé · "+announced:"Lieu reconnu · "+announced+" · visite "+result.visits());
        }
        return result;
    }
}
