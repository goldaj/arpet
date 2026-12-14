package fr.arpet.app.lite;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.nio.file.Files;
import java.nio.file.Path;
import fr.arpet.app.lite.RoomRegistration.Rigid;

/** Two disjoint interleaved streams, independent stereo histories. Known
 * camera poses isolate descriptor and geometry errors. No reference depth.
 * Interpolation benchmark, not equivalent to changing real rooms. */
public final class RegistrationReplay {
    private static final boolean SECOND=Boolean.getBoolean("arpet.second");
    private static final int CANDIDATES=Math.max(2,Math.min(64,Integer.getInteger("arpet.candidates",8)));
    private record Entry(long[] bits,MetricView frame,int sequence){}
    private static Entry[] shortlist(List<Entry> keys,MetricView q){
        var top=new Entry[CANDIDATES];int[] scores=new int[CANDIDATES];long[] bits=PlaceBook.sketch(q.features());
        for(var item:keys){
            int common=0,total=0;
            for(int j=0;j<16;j++){
                common+=Long.bitCount(bits[j]&item.bits[j]);total+=Long.bitCount(bits[j]|item.bits[j]);
            }
            int v=4096*common/Math.max(1,total);
            if(v<=scores[top.length-1])continue;
            int k=top.length-1;
            while(k>0&&scores[k-1]<v){top[k]=top[k-1];scores[k]=scores[k-1];k--;}
            top[k]=item;scores[k]=v;
        }
        return top;
    }
    // Stress the descriptor fallback with missing stereo on half the
    // exposures and nine millimetres of per-axis pose error. Same
    // deterministic sequence on both runs, independent by capture.
    private static MetricView sparse(MetricView m,int i){
        var c=m.camera();double e=.009;
        var p=c.centre().plus(new SceneTriangulation.V(e*Math.sin(i*1.7),e*Math.sin(i*2.5),e*Math.sin(i*.68)));
        var eye=new SceneTriangulation.Camera(c.time(),p,c.right(),c.up(),c.forward(),c.cx(),c.cy(),c.fx(),c.fy());
        boolean lost=i%4<2;
        return new MetricView(m.generation(),eye,m.crop(),lost?.082:m.error(),m.features(),
            lost?new double[m.depth().length]:m.depth(),lost?new MetricView.Sample[0]:m.samples());
    }
    public static void main(String[] args)throws Exception{
        List<Entry> all=new ArrayList<>(),tests=new ArrayList<>();
        int id=0,extra=0,checked=0,miss=0,empty=0,rescued=0;
        var depthErrors=new ArrayList<Double>();var report=new ArrayList<String>();
        for(var path:args){
            var sequence=RgbdReplay.read(Files.newInputStream(Path.of(path)));
            for(int pass=0;pass<2;pass++){
                var stereo=new DepthSweep();var recent=new MetricWindow();
                for(int i=pass;i<sequence.size();i+=2){
                    var item=sequence.get(i);var view=item.view();
                    var f=MetricView.capture(pass+1,view,stereo.measure(view),item.print());
                    if(f==null)continue;
                    if(Boolean.getBoolean("arpet.sparse"))f=sparse(f,i);
                    f=recent.add(f);if(f==null)continue;
                    if(f.samples().length==f.triangulated()){
                        empty++;
                        if(f.triangulated()>0)rescued++;
                    }
                    extra+=f.triangulated();
                    for(int j=f.samples().length-f.triangulated();j<f.samples().length;j++){
                        var c=f.camera();
                        var d=f.samples()[j].p().minus(c.centre());
                        double z=d.dot(c.forward());
                        int x=(int)Math.round(c.cx()+c.fx()*d.dot(c.right())/z);
                        int y=(int)Math.round(c.cy()+c.fy()*d.dot(c.up())/z);
                        double expected=item.depth(x,y);
                        if(expected<=0)continue;
                        double error=Math.abs(expected-z);
                        if(error>.16)miss++;
                        checked++;depthErrors.add(error);
                    }
                    if(!f.features().usable())continue;
                    (pass==0?all:tests).add(new Entry(PlaceBook.sketch(f.features()),f,id));
                }
            }
            id++;
        }
        for(int s=0;s<id;s++){
            var lookup=new RoomRegistration.Lookup();
            var gate=new RoomRegistration();var negative=new ArrayList<Entry>();
            for(var key:all)if(key.sequence!=s)negative.add(key);
            int tested=0,pairs=0,accepted=0,wrong=0,falseMatches=0,depths=0;
            var errors=new ArrayList<Double>();var times=new ArrayList<Double>();
            for(var query:tests)if(query.sequence==s){
                var f=query.frame;tested++;depths+=f.localized();
                var start=System.nanoTime();
                var search=new RoomRegistration.Search(f);
                boolean primary=false;int count=0;
                for(var saved:shortlist(all,f)){
                    if(saved==null)break;
                    if(SECOND&&count++==8){primary=true;if(!lookup.start(search))break;}
                    search.consider(saved.sequence,saved.frame.time(),saved.frame,Rigid.ID);
                }
                var best=search.best();
                if(SECOND){if(!primary)lookup.start(search);else lookup.more(search);}
                times.add((System.nanoTime()-start)*1e-6);
                if(best!=null)pairs++;
                var confirmed=SECOND?lookup.result():gate.confirm(f,best);
                if(confirmed!=null){
                    best=confirmed;
                    accepted++;var tr=best.fit().transform();
                    var eye=f.camera().centre();double d=tr.apply(eye).minus(eye).norm();
                    if(best.root()!=s||!tr.near(Rigid.ID,eye,.16,.09))wrong++;
                    errors.add(d);
                    report.add(String.format(java.util.Locale.ROOT,"%d %d %d %.5f %.6f %.6f",s,tested,f.time(),times.get(times.size()-1),d,tr.angle(Rigid.ID)));
                }
                var groups=new java.util.HashMap<Integer,RoomRegistration.Pool>();
                for(var saved:shortlist(negative,f)){
                    if(saved==null)break;
                    groups.computeIfAbsent(saved.sequence,k->new RoomRegistration.Pool(f)).add(saved.frame,Rigid.ID,null,MetricView.links(f.features(),saved.frame.features()));
                    if(RoomRegistration.fit(f,saved.frame)!=null)falseMatches++;
                }
                for(var p:groups.values())if(p.fit()!=null)falseMatches++;
            }
            Collections.sort(errors);Collections.sort(times);
            System.out.printf("Scène %d · %d tests · %d repères · %d accords · %d confirmés · %d erreurs · %d autres · p95 %.1f cm / %.2f ms%n",
                s+1,tested,depths,pairs,accepted,wrong,falseMatches,errors.isEmpty()?0:100*errors.get((int)(.95*(errors.size()-1))),
                times.isEmpty()?0:times.get((int)(.95*(times.size()-1))));
        }
        Collections.sort(depthErrors);
        System.out.printf("Rayons ajoutés %d, sans mesure initiale %d/%d, référence %d, écart > 16 cm %d, médiane %.1f cm%n",
            extra,rescued,empty,checked,miss,checked==0?0:100*depthErrors.get(checked/2));
        var save=System.getProperty("arpet.results");
        if(save!=null)Files.write(Path.of(save),report);
    }
}
