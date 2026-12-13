package fr.arpet.app.lite;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.zip.CRC32;

/** A named place can have several independent views across visits. This
 * memory can inform attention, never the Lite pose solver or the fixed anchor. */
final class PlaceBook {
    static final int PLACES=10,VIEWS=6,MAX_BYTES=112*1024;
    private static final long MS=1_000_000L;
    private static final int MAGIC=0x41504c31;
    record Reading(int places,int views,int score,int next,int repeat,boolean known,boolean changed,
                   String name,int visits,boolean learning,boolean timedOut){}
    private static final class Place {
        final String name;
        final ArrayList<PlacePrint.Signature> views=new ArrayList<>();
        int visits=1;
        Place(String name){this.name=name;}
        int score(PlacePrint.Signature current){
            int best=0;
            for(var key:views)best=Math.max(best,PlacePrint.consensus(key,current));
            return best;
        }
        boolean addsView(PlacePrint.Signature current){
            for(var key:views){
                // A fixed threshold alone makes every view with fewer
                // than 23 points "new", even if it is an identical copy.
                int n=Math.min(current.size(),key.size());
                if(PlacePrint.consensus(key,current)>=Math.min(23,Math.max(8,(n*5+8)/9)))return false;
                int same=0;
                for(var a:key.points())for(var b:current.points()){
                    if(Math.abs(a.x()-b.x())>3||Math.abs(a.y()-b.y())>3||a.distance(b)>34)continue;
                    same++;break;
                }
                if(same>=Math.min(15,Math.max(7,(n+1)/2)))return false;
            }
            return true;
        }
    }
    private final ArrayList<Place> places=new ArrayList<>();
    private final HashSet<String> visited=new HashSet<>();
    private PlacePrint.Signature previous;
    private String learning="";
    private Place known,pending;
    private int repeat;
    private long last,confirmed,until;
    int size(){return places.size();}
    int views(){int n=0;for(var p:places)n+=p.views.size();return n;}
    record Info(String name,int views,int visits){}
    Info[] summary(){
        Info[] result=new Info[size()];
        for(int i=0;i<result.length;i++){
            Place place=places.get(i);
            result[i]=new Info(place.name,place.views.size(),place.visits);
        }
        return result;
    }
    private Place find(String name){
        for(var p:places)if(p.name.equalsIgnoreCase(name))return p;
        return null;
    }
    // A coordinate reset invalidates consecutive evidence, not the user's
    // request. Require a fresh pair inside the original learning window.
    void discontinuity(){previous=null;known=pending=null;last=confirmed=0;repeat=0;}
    void interrupt(){discontinuity();until=0;learning="";}
    void clear(){interrupt();places.clear();visited.clear();}
    void startVisit(){interrupt();visited.clear();}
    boolean remember(String name,long now){
        name=name.trim();
        if(name.isEmpty()||name.length()>28||size()>=PLACES&&find(name)==null)return false;
        learning=name;until=now+12_000*MS;discontinuity();
        return true;
    }
    void forget(String name){
        var p=find(name);
        if(p!=null){places.remove(p);visited.remove(p.name);}
        interrupt();
    }
    boolean learning(){return !learning.isEmpty();}
    long deadline(){return learning()?until:0;}
    int captured(){
        var target=learning()?find(learning):null;
        return target==null?0:target.views.size();
    }
    Reading observe(PlacePrint.Signature signature,long time){
        boolean changed=false,timeout=false;
        if(time<=last||time-last>2_200*MS){
            previous=null;pending=null;repeat=0;
        }
        if(time<=last||time-confirmed>3_800*MS)known=null;
        last=time;
        int first=0,second=0;
        Place best=null;
        if(signature.usable())for(var p:places){
            int n=p.score(signature);
            if(n>first){second=first;first=n;best=p;}
            else second=Math.max(second,n);
        }
        if(first>=7&&first-second>=3){
            if(known!=null&&best!=known)known=null;
            if(pending==best)repeat++;
            else{pending=best;repeat=1;}
            if(repeat>=2){
                known=best;confirmed=time;
                if(visited.add(best.name)){best.visits=Math.min(100000,best.visits+1);changed=true;}
            }
        }else{pending=null;repeat=0;}
        if(learning()&&time>=until){timeout=find(learning)==null;learning="";}
        if(learning()&&(!signature.usable()||time<until-12_000*MS))previous=null;
        else if(learning()){
            // Even a user-requested registration requires repeated evidence.
            if(previous!=null&&PlacePrint.consensus(previous,signature)>=7){
                var p=find(learning);
                if(p==null){p=new Place(learning);places.add(p);}
                // A previously recognised view of a different room must not
                // silently be folded into an existing room's collection.
                if(best!=null&&best!=p&&first>=9&&first-second>=3){
                    if(p.views.isEmpty())places.remove(p);
                    learning="";timeout=true;
                }else if(p.addsView(signature)){
                    if(p.views.size()>=VIEWS)p.views.remove(1);
                    p.views.add(signature);changed=true;
                    visited.add(p.name);confirmed=time;known=p;
                    if(p.views.size()>=VIEWS)learning="";
                }
            }
            previous=signature;
        }
        return new Reading(size(),views(),first,second,repeat,known!=null,changed,
            known==null?"":known.name,known==null?0:known.visits,learning(),timeout);
    }

    byte[] encode() throws IOException {
        var bytes=new ByteArrayOutputStream();
        try(var out=new DataOutputStream(bytes)){
            out.writeInt(MAGIC);out.writeInt(size());
            for(var p:places){
                out.writeUTF(p.name);out.writeInt(p.visits);out.writeInt(p.views.size());
                for(var s:p.views){
                    out.writeInt(s.size());
                    for(var f:s.points()){
                        out.writeByte(f.x());out.writeByte(f.y());
                        out.writeLong(f.first());out.writeLong(f.second());
                    }
                }
            }
            var crc=new CRC32();crc.update(bytes.toByteArray());out.writeLong(crc.getValue());
        }
        return bytes.toByteArray();
    }
    static PlaceBook decode(byte[] bytes) throws IOException {
        if(bytes.length<16||bytes.length>MAX_BYTES)throw new IOException("size");
        var book=new PlaceBook();
        try(var in=new DataInputStream(new ByteArrayInputStream(bytes))){
            if(in.readInt()!=MAGIC)throw new IOException("version");
            int count=in.readInt();
            if(count<0||count>PLACES)throw new IOException("count");
            for(int i=0;i<count;i++){
                var name=in.readUTF();
                if(name.isEmpty()||name.length()>28||book.find(name)!=null)throw new IOException("name");
                var place=new Place(name);place.visits=in.readInt();
                int views=in.readInt();
                if(views<1||views>VIEWS||place.visits<1||place.visits>100000)throw new IOException("views");
                for(int j=0;j<views;j++){
                    int n=in.readInt();
                    if(n<12||n>PlacePrint.CAP)throw new IOException("features");
                    PlacePrint.Feature[] f=new PlacePrint.Feature[n];
                    for(int k=0;k<n;k++){
                        int x=in.readUnsignedByte(),y=in.readUnsignedByte();
                        if(x>=128||y>=192)throw new IOException("bounds");
                        f[k]=new PlacePrint.Feature(x,y,in.readLong(),in.readLong());
                    }
                    place.views.add(new PlacePrint.Signature(f));
                }
                book.places.add(place);
            }
            var crc=new CRC32();crc.update(bytes,0,bytes.length-8);
            if(in.readLong()!=crc.getValue()||in.available()!=0)throw new IOException("damaged");
        }
        return book;
    }
}
