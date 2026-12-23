package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.V;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;

public final class SurfaceAtlasTest {
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    static SurfaceAtlas.Model table(SurfaceAtlas atlas,int index,double top,boolean clear,boolean leg){
        var c=DepthSweepTest.view(index,0).camera();
        var points=new ArrayList<DepthSweep.Point>();
        for(int i=-4;i<=4;i++)for(int j=-3;j<=3;j++){
            points.add(new DepthSweep.Point(0,0,new V(i*.122,top,-1.47+j*.122),1.85,.99,SceneObjects.TABLE,true));
            if(clear)points.add(new DepthSweep.Point(0,0,new V(i*.122,0,-1.47+j*.122),1.9,.97,0,true));
        }
        if(leg)for(int i=1;i<=7;i++)points.add(new DepthSweep.Point(0,0,new V(.04,.11*i,-1.47),1.88,.97,9,true));
        return atlas.update(c,new DepthSweep.Result(points,points.size(),points.size(),.24,0),List.of());
    }
    public static void main(String[] args){
        var atlas=new SurfaceAtlas();var stereo=new DepthSweep();
        SurfaceAtlas.Model model=null;
        for(int i=0;i<9;i++){
            var frame=DepthSweepTest.view(i,0);
            model=atlas.update(frame.camera(),stereo.measure(frame),List.of());
        }
        System.out.printf("Atlas %d points, %d on ground, %d obstacles, %d patches%n",
            model.cloud().size(),model.floor().size(),model.blocks().size(),model.shelves().size());
        check(model.cloud().size()<=SurfaceAtlas.CAP&&model.floor().size()>12,"support");
        check(!model.blocks().isEmpty(),"wall");
        check(model.shelves().stream().anyMatch(a->Math.abs(a.height()-.68)<.04),"table");
        check(model.blocks().stream().noneMatch(a->a.at().z()>-1.10),"phantom wall in front");
        for(int mode=0;mode<4;mode++){
            atlas.clear();
            for(int i=0;i<4;i++){
                model=table(atlas,i,mode==1?.59:.81,mode!=2,mode==3);
                if(i==0)check(model.cloud().isEmpty(),"single view");
            }
            check(model.shelves().size()==1,"coherent table");
            var p=model.shelves().get(0);
            check(p.centre().distance(new Vec2(0,-1.47))<.035,"centre");
            check(model.shelter(p)==(mode==0),"shelter "+mode);
        }
        atlas.clear();
        for(int i=0;i<4;i++)model=table(atlas,i,.162,true,false);
        check(model.shelves().isEmpty()&&!model.layout().occupied().isEmpty(),"low base remains an obstacle");
        atlas.clear();
        for(int i=0;i<4;i++){
            var samples=new ArrayList<DepthSweep.Point>();
            for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
                if(Math.abs(x)<2&&Math.abs(z)<2)continue;
                samples.add(new DepthSweep.Point(0,0,new V(.12*x,.82,.12*z-1.6),2,.95,SceneObjects.TABLE,true));
            }
            model=atlas.update(DepthSweepTest.view(i,0).camera(),new DepthSweep.Result(samples,72,72,.25,0),List.of());
        }
        var open=model.shelves().get(0);
        check(!open.includes(open.centre(),0)&&open.rim().length>16,"hole in top seen from several angles");
        var c=DepthSweepTest.view(20,0).camera();
        model=atlas.update(c,new DepthSweep.Result(List.of(),0,0,0,-1),List.of());
        check(model.blocks().isEmpty()&&model.floor().isEmpty(),"reset on gap");
    }
}
