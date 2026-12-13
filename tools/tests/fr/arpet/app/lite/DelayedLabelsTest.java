package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.List;

/** A static reconstruction may finish before a walking person's labels. */
public final class DelayedLabelsTest {
    private static final int W=128,H=192,BODY=96*W+59,DESK=96*W+18;
    private static void require(boolean value,String what){if(!value)throw new AssertionError(what);}
    private static DepthSweep.View plain(DepthSweep.View v){
        return new DepthSweep.View(v.image(),v.camera(),null);
    }
    private static DepthSweep.View source(int step){
        return DepthSweepTest.view(step,4,0,0,0,.5);
    }
    private static byte[] geometry(){
        byte[] field=new byte[W*H];
        for(int x=12;x<85;x++)for(int y=84;y<107;y++)field[y*W+x]=58;
        return field;
    }
    private static void screen(){
        var v=source(1);
        require(v.mask().label(59,96)==SceneObjects.PERSON&&v.mask().label(18,96)==0,"test regions");
        byte[] original=geometry();
        var result=new DepthSweep.Result(List.of(),0,0,0,-1,original);
        var before=DepthMatte.build(plain(v),result,List.of());
        var after=DepthMatte.build(v,result,List.of());
        require(before.distances()[BODY]!=0&&after.distances()[BODY]==0,"no ghost without a human range");
        require(after.distances()[DESK]==58&&original[BODY]==58,"no mutation of published arrays");
    }

    private static void history(){
        var v=source(1);
        var later=source(3);
        System.arraycopy(v.image().grey(),0,later.image().grey(),0,W*H);
        var sweep=new DepthSweep();
        sweep.measure(plain(v));
        require(!sweep.label(source(1)),"time alone cannot associate a replacement frame");
        require(sweep.label(v)&&!sweep.label(v),"only the original key, once");
        var history=new ReliefHistory();
        var original=geometry();
        history.merge(plain(v),original);
        var uncorrected=history.snapshot();
        require(history.exclude(source(1))==0,"same clock, different bytes");
        require(history.exclude(v)>100&&history.exclude(v)==0,"only removed once");
        var corrected=history.snapshot();
        byte[] a=uncorrected.held(plain(later)),b=corrected.held(plain(later));
        require(a[BODY]!=0&&original[BODY]!=0,"previous snapshots remain intact");
        require(b[BODY]==0&&b[DESK]!=0,"stationary recheck omits labelled people");
        var early=new ReliefHistory();
        byte[] c=early.merge(v,original);
        require(c[DESK]!=0&&c[BODY]==0&&original[BODY]!=0,"identical result for an early label");
        require(early.held(plain(later))[BODY]==0,"original cannot restore a person");
    }

    private static DepthSweep.Point point(int x,double worldX,double y){
        return new DepthSweep.Point(x,96,new V(worldX,y,-1.7),1.85,.99,0,true);
    }
    private static void atlas(){
        var map=new SurfaceAtlas();
        var views=new DepthSweep.View[5];
        for(int i=1;i<=4;i++)views[i]=DepthSweepTest.view(i,4);
        var stable=point(57,-.3,.24);
        var candidate=point(62,.12,.32);
        var ground=point(71,.04,.01);
        var outside=point(20,.44,.25);
        var old=new DepthSweep.Result(List.of(stable),1,1,.20,0);
        var seen=new DepthSweep.Result(List.of(stable,candidate,ground,outside),4,4,.20,0);
        map.update(views[1].camera(),old,List.of());
        map.update(views[2].camera(),seen,List.of());
        var current=map.update(views[3].camera(),seen,List.of());
        require(current.cloud().size()==4,"four confirmed cells");
        require(map.exclude(views[2],seen)==0,"newer observation wins");
        require(map.exclude(views[3],seen)==1,"only the tentative mobile cell");
        var amended=map.snapshot();
        require(amended.time()==current.time()&&amended.cloud().size()==3,"no time advance");
        require(amended.floor().size()==1&&amended.cloud().stream().noneMatch(
            p->p.point().minus(candidate.world()).norm()<.02),"preserve floor, stable and other objects");
        map.clear();
        require(map.exclude(views[3],seen)==0&&map.snapshot().cloud().isEmpty(),"no resurrection");
    }
    public static void main(String[] args){screen();history();atlas();}
}
