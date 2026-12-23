package fr.arpet.app.lite;

import java.io.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.zip.CRC32;

/** The visit belongs to the Lite scene, not to an inference, recording or camera epoch.
 * Until explicitly assigned, its signatures stay in RAM. Only visual recognition needs
 * consecutive evidence. A choice of room never changes the pose of the phone. */
final class PlaceBook {
    static final int MAX_BYTES=112*1024; // RC6/7 import only
    private static final long MS=1_000_000L;
    private static final int MAGIC=0x41504c31;
    record Reading(int places,int views,int score,int next,int repeat,boolean known,boolean changed,
                   String name,int visits,boolean learning,boolean timedOut){}
    record Info(String name,int views,int visits){}
    // Fast shortlist: four projections of each binary feature. Neither the number of
    // stored angles nor the duration is limited by the number of fine comparisons.
    static long[] sketch(PlacePrint.Signature s){
        long[] bits=new long[16];
        for(var f:s.points()){
            long a=f.first(),b=f.second();
            int h=(int)((a^(a>>>13))&255);
            bits[h>>6]|=1L<<h;
            h=(int)((b^(b>>>13))&255);
            bits[4+(h>>6)]|=1L<<h;
            h=(int)((a>>>26)&255);
            bits[8+(h>>6)]|=1L<<h;
            h=(int)((b>>>26)&255);
            bits[12+(h>>6)]|=1L<<h;
        }
        return bits;
    }
    static final class View {
        private byte[] bytes;
        private java.util.function.Supplier<byte[]> lookup;
        // Only the compact index stays resident once an angle has been
        // committed. The private vault owns a small LRU of the full payloads.
        void release(java.util.function.Supplier<byte[]> loader){lookup=loader;bytes=null;}
        byte[] bytes(){return bytes==null?lookup.get():bytes;}
        final long[] index;
        View(PlacePrint.Signature key){
            index=sketch(key);
            var buffer=java.nio.ByteBuffer.allocate(key.size()*18);
            for(var p:key.points())buffer.put((byte)p.x()).put((byte)p.y()).putLong(p.first()).putLong(p.second());
            bytes=buffer.array();
        }
        View(byte[] data)throws IOException{
            bytes=data;
            if(data.length%18!=0||data.length<216||data.length>18*PlacePrint.CAP)throw new IOException("size");
            for(int i=0;i<data.length;i+=18)
                if((data[i]&255)>=128||(data[i+1]&255)>=192)throw new IOException("bounds");
            index=sketch(print());
        }
        PlacePrint.Signature print(){
            var bytes=bytes();
            var buf=java.nio.ByteBuffer.wrap(bytes);
            var pts=new PlacePrint.Feature[bytes.length/18];
            for(int i=0;i<pts.length;i++)pts[i]=new PlacePrint.Feature(buf.get()&255,buf.get()&255,buf.getLong(),buf.getLong());
            return new PlacePrint.Signature(pts);
        }
        int similarity(View other){
            int common=0,total=0;
            for(int i=0;i<index.length;i++){
                common+=Long.bitCount(index[i]&other.index[i]);
                total+=Long.bitCount(index[i]|other.index[i]);
            }
            return 4096*common/Math.max(1,total);
        }
    }
    static final class Place {
        final String name;
        final ArrayList<View> views=new ArrayList<>();
        int visits=1,saved,savedVisits,prior;
        Place(String name){this.name=name;}
        // One recent key plus best matches across the entire history.
        int compare(View query,PlacePrint.Signature s,boolean dedup){
            return compare(query,s,dedup,views.size());
        }
        int compare(View query,PlacePrint.Signature s,boolean dedup,int limit){
            if(limit<=0)return 0;
            int n=Math.min(limit,8);
            int[] scores=new int[n],ids=new int[n];
            Arrays.fill(scores,-1);
            ids[0]=limit-1;
            for(int i=0;i<limit-1;i++){
                int score=views.get(i).similarity(query);
                if(score<=scores[n-1])continue;
                int j=n-1;
                while(j>1&&score>scores[j-1]){scores[j]=scores[j-1];ids[j]=ids[j-1];j--;}
                scores[j]=score;ids[j]=i;
            }
            int best=0;
            for(int i:ids){
                var key=views.get(i);
                if(Arrays.equals(key.bytes(),query.bytes()))return dedup?-1:s.size();
                var a=key.print();
                int count=PlacePrint.consensus(a,s);
                best=Math.max(best,count);
                if(dedup){
                    int common=Math.min(a.size(),s.size());
                    if(count>=Math.max(9,(common*2+2)/3))return -1;
                    int same=0;
                    for(var p:a.points())for(var q:s.points()){
                        if(Math.abs(p.x()-q.x())>3||Math.abs(p.y()-q.y())>3||p.distance(q)>34)continue;
                        same++;break;
                    }
                    if(same>=Math.max(7,(common+1)/2))return -1;
                }
            }
            return best;
        }
        boolean add(View key,PlacePrint.Signature s){
            if(compare(key,s,true)<0)return false;
            views.add(key);return true;
        }
    }
    final ArrayList<Place> places=new ArrayList<>();
    private final HashSet<String> visited=new HashSet<>();
    private final Place draft=new Place("");
    private Place selected,known,pending,suggestion;
    private int repeat;
    private long last,confirmed;
    int size(){return places.size();}
    int views(){int n=0;for(var p:places)n+=p.views.size();return n;}
    Info[] summary(){
        Info[] result=new Info[size()];
        for(int i=0;i<result.length;i++){
            Place p=places.get(i);
            result[i]=new Info(p.name,p.views.size(),p.visits);
        }
        return result;
    }
    static String clean(String name){
        return java.text.Normalizer.normalize(name,java.text.Normalizer.Form.NFC)
            .replaceAll("[\\s\\p{Z}]+"," ").trim();
    }
    Place find(String name){
        for(var p:places)if(p.name.equalsIgnoreCase(name))return p;
        return null;
    }
    Place getOrCreate(String name){
        var p=find(name);
        if(p==null){p=new Place(name);places.add(p);visited.add(name);}
        return p;
    }
    void discontinuity(){known=pending=null;last=confirmed=0;repeat=0;}
    void interrupt(){discontinuity();draft.views.clear();selected=suggestion=null;}
    void clear(){interrupt();places.clear();visited.clear();}
    void startVisit(){interrupt();visited.clear();for(var p:places)p.prior=p.views.size();}
    boolean remember(String name,long now){
        name=clean(name);
        if(name.isEmpty()||name.length()>28)return false;
        selected=getOrCreate(name);
        visit(selected);
        for(var key:draft.views)selected.add(key,key.print());
        draft.views.clear();suggestion=null;discontinuity();
        return true;
    }
    void forget(String name){
        var p=find(name);
        if(p==null)return;
        places.remove(p);visited.remove(p.name);
        if(p==selected)selected=null;
        if(p==suggestion)suggestion=null;
        discontinuity();
    }
    private boolean visit(Place p){
        if(!visited.add(p.name))return false;
        p.visits=Math.min(100000,p.visits+1);return true;
    }
    boolean learning(){return selected!=null;}
    int captured(){return (learning()?selected:draft).views.size();}
    String selection(){return selected==null?"":selected.name;}
    String suggested(){return suggestion==null?"":suggestion.name;}
    String recognized(){return known==null?"":known.name;}
    long confirmedAt(){return confirmed;}
    Reading observe(PlacePrint.Signature signature,long time){
        boolean changed=false;
        if(time<=last||time-last>2600*MS){pending=null;repeat=0;}
        if(time<=last||time-confirmed>3800*MS)known=null;
        last=time;
        int first=0,second=0;
        Place best=null;
        if(signature.usable()){
            var key=new View(signature);
            // A manual selection is a destination for writes, never evidence
            // of recognition. Disallow the current visit voting for itself.
            for(var p:places){
                int n=p.compare(key,signature,false,p.prior);
                if(n>first){second=first;first=n;best=p;}
                else second=Math.max(second,n);
            }
            if(selected!=null)changed=selected.add(key,signature);
            else draft.add(key,signature);
        }
        if(first>=7&&first-second>=3){
            if(known!=null&&best!=known)known=null;
            if(pending==best)repeat++;
            else{pending=best;repeat=1;}
            if(repeat>=2){
                known=best;confirmed=time;
                if(selected==null){suggestion=best;changed|=visit(best);}
            }
        }else{pending=null;repeat=0;}
        return new Reading(size(),views(),first,second,repeat,known!=null,changed,
            known==null?"":known.name,known==null?0:known.visits,learning(),false);
    }
    // Compact interchange for legacy migration, encrypted recovery and offline tests.
    byte[] encode() throws IOException {
        var bytes=new ByteArrayOutputStream();
        try(var out=new DataOutputStream(bytes)){
            out.writeInt(MAGIC);out.writeInt(size());
            for(var p:places){
                out.writeUTF(p.name);out.writeInt(p.visits);out.writeInt(p.views.size());
                for(var s:p.views){byte[] data=s.bytes();out.writeInt(data.length/18);out.write(data);}
            }
            var crc=new CRC32();crc.update(bytes.toByteArray());out.writeLong(crc.getValue());
        }
        return bytes.toByteArray();
    }
    static PlaceBook decode(byte[] bytes) throws IOException {
        if(bytes.length<16)throw new IOException("size");
        var book=new PlaceBook();
        try(var in=new DataInputStream(new ByteArrayInputStream(bytes))){
            if(in.readInt()!=MAGIC)throw new IOException("version");
            int count=in.readInt();
            if(count<0||count>bytes.length/10)throw new IOException("count");
            for(int i=0;i<count;i++){
                var name=clean(in.readUTF());
                if(name.isEmpty()||name.length()>28)throw new IOException("name");
                var place=book.getOrCreate(name);
                int visits=in.readInt(),views=in.readInt();
                if(views<0||views>in.available()/220||visits<1||visits>100000)throw new IOException("views");
                place.visits=Math.max(place.visits,visits);
                for(int j=0;j<views;j++){
                    int n=in.readInt();
                    if(n<12||n>PlacePrint.CAP)throw new IOException("features");
                    byte[] data=new byte[n*18];in.readFully(data);place.views.add(new View(data));
                }
            }
            var crc=new CRC32();crc.update(bytes,0,bytes.length-8);
            if(in.readLong()!=crc.getValue()||in.available()!=0)throw new IOException("damaged");
        }
        book.startVisit();return book;
    }
}
