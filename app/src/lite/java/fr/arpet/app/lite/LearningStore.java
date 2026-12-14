package fr.arpet.app.lite;

import android.content.Context;
import android.util.AtomicFile;
import fr.arpet.app.SessionLog;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** One instance for the foreground application. Persist the aggregate on a
 * single low-priority thread, never the training examples in RAM. */
final class LearningStore {
    private static LearningStore instance;
    static synchronized LearningStore get(Context c){
        if(instance==null)instance=new LearningStore(c.getApplicationContext());
        return instance;
    }
    final SessionLearning model=new SessionLearning();
    private final AtomicFile file;
    private final android.content.SharedPreferences prefs;
    private final AtomicBoolean pending=new AtomicBoolean();
    private final java.util.concurrent.ExecutorService writer=Executors.newSingleThreadExecutor(r->{
        var thread=new Thread(()->{android.os.Process.setThreadPriority(10);r.run();},"ARPet-apprentissage");
        thread.setDaemon(true);return thread;
    });
    private volatile long saved=-1;
    volatile boolean fault;
    private boolean counted;
    LearningStore(Context c){
        file=new AtomicFile(new File(c.getNoBackupFilesDir(),"learning.v1"));
        prefs=c.getSharedPreferences("scene",0);
        model.enable(prefs.getBoolean("learning",true));
        try(var in=file.openRead()){
            if(in.available()>1024)throw new IOException();
            byte[] data=new byte[in.available()];
            new java.io.DataInputStream(in).readFully(data);
            if(!model.restore(data))error("invalid");
            else saved=model.revision();
        }catch(java.io.FileNotFoundException empty){
            // The private upgrade may contain an aggregate of the earlier
            // launches. Reset persists an empty state and never repeats this.
            try(var source=c.getAssets().open("initial.learn")){
                if(source.available()>1024)throw new IOException();
                byte[] data=new byte[source.available()];
                new java.io.DataInputStream(source).readFully(data);
                if(!model.restore(data))error("seed");
            }catch(java.io.FileNotFoundException noSeed){/* public builds */}
            catch(IOException|RuntimeException invalid){error("seed");}
        }
        catch(IOException|RuntimeException failure){error("read");}
    }
    synchronized void startSession(){
        counted=model.enabled();
        if(counted){model.begin();checkpoint(false);}
    }
    boolean persisted(){return !fault&&saved==model.revision();}
    synchronized void enable(boolean on){
        model.enable(on);prefs.edit().putBoolean("learning",on).apply();
        if(on&&!counted){model.begin();counted=true;}
        checkpoint(true);
    }
    void forget(){
        model.reset();
        // Replace atomically. Deleting first could replay the bundled
        // seed if the process died before the new file was committed.
        checkpoint(true);
        log();
    }
    private void error(String kind){fault=true;SessionLog.event("lite.learningError","reason",kind);}
    void checkpoint(boolean force){
        if(!force&&!pending.compareAndSet(false,true))return;
        writer.execute(()->{
            try{if(saved!=model.revision())save();}
            finally{if(!force)pending.set(false);}
        });
    }
    private void save(){
        long version;byte[] bytes;
        synchronized(model){version=model.revision();bytes=model.encode();}
        FileOutputStream out=null;
        try{
            out=file.startWrite();out.write(bytes);file.finishWrite(out);
            saved=version;fault=false;
            if(SessionLog.enabled())SessionLog.event("lite.learningSaved","revision",version,
                "sessions",model.sessions(),"bytes",bytes.length,"current",persisted());
        }catch(IOException|RuntimeException invalid){
            if(out!=null)file.failWrite(out);
            error("write");
        }
    }
    private long clipSession=-1;
    private final SessionLearning.Audit[] first=new SessionLearning.Audit[SessionLearning.Task.values().length];
    void mark(boolean begin,java.util.function.BiConsumer<String,Object[]> write){
        synchronized(model){
            if(begin)clipSession=model.sessions();
            for(var k:SessionLearning.Task.values()){
                var now=model.audit(k);var score=model.score(k);
                if(begin)first[k.ordinal()]=now;
                var start=first[k.ordinal()];
                boolean valid=clipSession==model.sessions()&&start!=null&&now.outcomes()>=start.outcomes();
                long n=valid?now.outcomes()-start.outcomes():0;
                write.accept("lite.learningClip",new Object[]{
                    "boundary",begin?"begin":"end","task",k.name(),"sessions",model.sessions(),"enabled",model.enabled(),
                    "valid",valid,"total",score.examples(),"outcomes",n,"adjusted",valid?now.applied()-start.applied():0,
                    "walks",valid?now.walks()-start.walks():0,"completed",valid?now.completed()-start.completed():0,
                    "baseBrier",n==0?null:(now.baseLoss()-start.baseLoss())/n,
                    "usedBrier",n==0?null:(now.usedLoss()-start.usedLoss())/n,"influence",score.influence()
                });
            }
            if(!begin)clipSession=-1;
        }
        if(!begin)checkpoint(true);
    }
    void log(){
        if(!SessionLog.enabled())return;
        for(var kind:SessionLearning.Task.values()){
            var s=model.score(kind);var audit=model.audit(kind);
            SessionLog.event("lite.learning","task",kind.name(),"enabled",model.enabled(),
                "sessions",model.sessions(),"examples",s.examples(),"positive",s.yes(),
                "baseBrier",s.baseline(),"rateBrier",s.blind(),"onlineBrier",s.candidate(),"influence",s.influence(),
                "sessionOutcomes",audit.outcomes(),"sessionAdjusted",audit.applied(),
                "sessionWalks",audit.walks(),"sessionCompleted",audit.completed(),
                "sessionBaseBrier",audit.outcomes()==0?null:audit.baseLoss()/audit.outcomes(),
                "sessionUsedBrier",audit.outcomes()==0?null:audit.usedLoss()/audit.outcomes(),
                "adjusted",s.applied(),"persisted",persisted(),"fault",fault);
        }
    }
    String report(){
        long visits=model.sessions();
        StringBuilder text=new StringBuilder("Apprentissage sur ").append(visits).append(visits>1?" sessions Lite":" session Lite").append("\n");
        String[] names={"Suivi de la caméra","Fiabilité du relief","Appui au sol","Choix du trajet"};
        for(var task:SessionLearning.Task.values()){
            var s=model.score(task);var audit=model.audit(task);
            text.append("\n").append(names[task.ordinal()]).append(" · ").append(s.examples())
                .append(s.examples()>1?" résultats":" résultat");
            if(audit.outcomes()>0)text.append(" (+").append(audit.outcomes()).append(" ici)");
            text.append(!model.enabled()?" · en pause":s.influence()>0?" · actif":" · en observation");
        }
        var route=model.audit(SessionLearning.Task.ROUTE);
        text.append("\n\nSur cette session, ").append(route.walks()).append(" trajets vérifiés en marchant et ")
            .append(route.outcomes()-route.walks()).append(" passages évalués par la caméra.");
        if(fault)text.append("\n\nStockage indisponible. Les progrès risquent d’être perdus.");
        return text.append("\n\nMoka apprend dans toutes les pièces, même sans lieu choisi ni vidéo. Il compare ses prédictions aux observations suivantes. Un modèle agit quand il fait mieux que le calcul initial et la moyenne récente. Effacer l’apprentissage conserve tes lieux.").toString();
    }
}
