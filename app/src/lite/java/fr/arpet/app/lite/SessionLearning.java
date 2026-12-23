package fr.arpet.app.lite;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.CRC32;

/** Four independent online logistic residuals shared across Lite visits.
 * Predict now, score against a later observation BEFORE updating. No image,
 * position, clock, place, example or target is stored with the weights. */
final class SessionLearning {
    enum Task { TRACK, DETECT, PLACE, ROUTE }
    private static final int MAGIC=0x41504C31,WIDTH=8;
    private static final double DECAY=.993;
    record Trial(Task task,long epoch,double base,double proposal,double prior,double used,double[] features){}
    record Score(long examples,long yes,double baseline,double candidate,double blind,double influence,long applied){}
    // Per-session audit, deliberately excluded from the persisted weights.
    // Accumulate the forecasts as issued, before updating any coefficient.
    record Audit(long outcomes,long applied,long walks,long completed,double baseLoss,double usedLoss){}
    private static final class Head {
        long outcomes,adjustments,walks,completed;
        double baseLoss,usedLoss;
        void newSession(){outcomes=adjustments=walks=completed=0;baseLoss=usedLoss=0;}
        Audit audit(){return new Audit(outcomes,adjustments,walks,completed,baseLoss,usedLoss);}
        final double[] weights=new double[WIDTH+1];
        long count,yes,applied;
        double base,brier,mass,blind,rate;
        double influence(){
            if(count<24||yes<3||count-yes<3||mass<=0||Math.min(rate,mass-rate)<2.5)return 0;
            // Small wins can only make small adjustments. A deteriorating
            // model returns to shadow mode without forgetting the evidence.
            return Math.min(.82,Math.min(1,(count-23)/60.)*clip((Math.min(base,blind)-brier)/(.035*mass),0,1));
        }
        Score score(){
            return new Score(count,yes,base/Math.max(1,mass),brier/Math.max(1,mass),blind/Math.max(1,mass),influence(),applied);
        }
        void write(DataOutputStream out)throws IOException{
            out.writeLong(count);out.writeLong(yes);out.writeLong(applied);
            out.writeDouble(base);out.writeDouble(brier);out.writeDouble(mass);out.writeDouble(blind);out.writeDouble(rate);
            for(double w:weights)out.writeDouble(w);
        }
        void read(DataInputStream in)throws IOException{
            count=in.readLong();yes=in.readLong();applied=in.readLong();
            base=in.readDouble();brier=in.readDouble();mass=in.readDouble();blind=in.readDouble();rate=in.readDouble();
            if(count<0||yes<0||yes>count||applied<0||applied>count||
                !(mass>=0&&mass<=145&&base>=0&&base<=mass&&brier>=0&&brier<=mass&&blind>=0&&blind<=mass&&rate>=0&&rate<=mass))throw new IOException();
            for(int i=0;i<weights.length;i++){
                double w=in.readDouble();
                if(!(Math.abs(w)<=3))throw new IOException();
                weights[i]=w;
            }
        }
    }
    private Head[] heads=newHeads();
    private long epoch,revision,sessions;
    private volatile boolean enabled=true;
    private static Head[] newHeads(){
        var values=new Head[Task.values().length];Arrays.setAll(values,i->new Head());return values;
    }
    boolean enabled(){return enabled;}
    synchronized void enable(boolean on){
        if(enabled!=on){enabled=on;epoch++;}
    }
    synchronized void begin(){
        epoch++;
        for(var h:heads)h.newSession();
        if(enabled){sessions++;revision++;}
    }
    synchronized Audit audit(Task kind){return heads[kind.ordinal()].audit();}
    synchronized void reset(){heads=newHeads();sessions=0;epoch++;revision++;}
    synchronized long revision(){return revision;}
    synchronized long sessions(){return sessions;}
    synchronized Score score(Task kind){return heads[kind.ordinal()].score();}
    synchronized Trial predict(Task task,double base,double... features){
        if(!enabled||features.length!=WIDTH||!Double.isFinite(base))return null;
        var h=heads[task.ordinal()];
        double p=clip(base,.025,.975);
        double z=Math.log(p/(1-p))+h.weights[0];
        for(int i=0;i<WIDTH;i++){
            if(!Double.isFinite(features[i]))return null;
            features[i]=clip(features[i],-1,1);
            z+=features[i]*h.weights[i+1];
        }
        double proposal=1/(1+Math.exp(-clip(z,-12,12)));
        double used=p+clip(proposal-p,-.36,.36)*h.influence();
        return new Trial(task,epoch,p,proposal,(h.rate+1)/(2+h.mass),used,features);
    }
    synchronized boolean walk(Trial t,boolean good){
        if(t==null||t.task()!=Task.ROUTE||!observe(t,good))return false;
        var h=heads[t.task().ordinal()];h.walks++;if(good)h.completed++;
        return true;
    }
    synchronized boolean observe(Trial t,boolean good){
        if(t==null||!enabled||t.epoch()!=epoch)return false;
        var h=heads[t.task().ordinal()];
        double y=good?1:0,loss=t.proposal()-y,plain=t.base()-y;
        h.count++;if(good)h.yes++;
        h.mass=DECAY*h.mass+1;
        double prior=t.prior()-y;
        h.blind=DECAY*h.blind+prior*prior;
        h.rate=DECAY*h.rate+y;
        h.base=DECAY*h.base+plain*plain;
        h.brier=DECAY*h.brier+loss*loss;
        h.outcomes++;
        h.baseLoss+=plain*plain;
        h.usedLoss+=(t.used()-y)*(t.used()-y);
        if(t.used()!=t.base()){h.applied++;h.adjustments++;}
        // Use the current weights for the gradient if other outcomes arrived
        // during the delay. Never rescore a saved prediction with hindsight.
        double z=Math.log(t.base()/(1-t.base()))+h.weights[0];
        for(int i=0;i<WIDTH;i++)z+=t.features()[i]*h.weights[i+1];
        double gradient=y-1/(1+Math.exp(-clip(z,-12,12)));
        double rate=.014+.092/(1+Math.sqrt(h.count/450.));
        for(int i=0;i<=WIDTH;i++){
            double x=i==0?1:t.features()[i-1];
            h.weights[i]=clip(h.weights[i]*(1-.0017*rate)+rate*gradient*x,-3,3);
        }
        revision++;return true;
    }
    private static double clip(double x,double min,double max){return Math.max(min,Math.min(max,x));}
    synchronized byte[] encode(){
        try{
            var b=new ByteArrayOutputStream(560);
            var out=new DataOutputStream(b);
            out.writeInt(MAGIC);out.writeLong(sessions);
            for(var h:heads)h.write(out);
            var sum=new CRC32();sum.update(b.toByteArray());
            out.writeInt((int)sum.getValue());return b.toByteArray();
        }catch(IOException impossible){throw new AssertionError(impossible);}
    }
    synchronized boolean restore(byte[] data){
        if(data==null||data.length!=16+heads.length*(64+8*(WIDTH+1)))return false;
        try{
            var in=new DataInputStream(new ByteArrayInputStream(data));
            var sum=new CRC32();sum.update(data,0,data.length-4);
            if(in.readInt()!=MAGIC)return false;
            long visits=in.readLong();if(visits<0)return false;
            var recovered=newHeads();
            for(var h:recovered)h.read(in);
            if((int)sum.getValue()!=in.readInt())return false;
            heads=recovered;sessions=visits;epoch++;revision++;return true;
        }catch(IOException invalid){return false;}
    }
}
