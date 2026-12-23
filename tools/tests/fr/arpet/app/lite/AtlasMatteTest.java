package fr.arpet.app.lite;

import java.util.Arrays;
import java.util.List;

/** Sparse tabletop, openings, per-exposure validity and background control. */
public final class AtlasMatteTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static DepthSweep.Point point(DepthSweep.View v,int x,int y){
        var c=v.camera();var ray=c.ray(x,y);
        double z=(.58-c.centre().y())/ray.y();
        return new DepthSweep.Point(x,y,c.centre().plus(ray.times(z)),z,.97,0,true);
    }
    private static SurfaceAtlas.Surfel cell(DepthSweep.Point p,long time,int tone){
        return new SurfaceAtlas.Surfel(p.world(),0,3,time,false,tone,time);
    }
    private static SurfaceAtlas.Model table(long t,List<SurfaceAtlas.Surfel> cloud){
        return new SurfaceAtlas.Model(t,cloud,List.of(),List.of(),List.of(),0,0,0);
    }
    public static void main(String[] args){
        var raw=DepthSweepTest.view(4,1);
        var view=new DepthSweep.View(raw.image(),raw.camera(),null);
        long now=view.camera().time();
        var a=point(view,55,96);var b=point(view,68,96);var c=point(view,62,102);
        var live=table(now,List.of(cell(b,now-170_000_000L,116),cell(c,now-260_000_000L,116)));
        int w=128,h=192,n=w*h,k=98*w+62;
        var samples=new DepthSweep.Result(List.of(a),1,1,.22,now-200_000_000L);
        var field=DepthMatte.build(view,samples,List.of(),live);
        check(field.atlasPixels()>=15&&(field.distances()[k]&255)>0,"reproject only supported area");
        double z=(field.distances()[k]&255)*DepthMatte.STEP;
        check(z>point(view,62,98).depth()&&z<point(view,62,98).depth()+.22,"conservative optical depth");
        check(field.distances()[k+20]==0,"no bounding rectangle");
        check(AtlasMatte.add(view,samples,table(now-1,live.cloud()),new byte[n])==0,"wrong generation");
        check(AtlasMatte.add(view,samples,table(now,List.of(cell(b,now-1,116),cell(c,now-1,210))),new byte[n])==0,
            "changed area must not be hidden");
        check(AtlasMatte.add(view,samples,table(now,List.of(cell(b,now-1,116),cell(c,now-2_000_000_000L,116))),new byte[n])==0,
            "retired evidence");
        var tableView=DepthSweepTest.view(4,1);
        var pins=new java.util.ArrayList<DepthSweep.Point>();
        for(int ey=102;ey<123;ey+=3)for(int ex=46;ex<=82;ex+=6)
            if(tableView.mask().label(ex,ey)==SceneObjects.TABLE)pins.add(point(tableView,ex,ey));
        var level=new DepthSweep.Result(pins,pins.size(),pins.size(),.24,now-300_000_000L);
        byte[] rim=new byte[n];
        int centre=w*110+65;
        check(PlaneMatte.add(tableView,level,live,rim)>12&&rim[centre]!=0,"tabletop with own depth");
        check((rim[centre]&255)*DepthMatte.STEP>point(tableView,65,110).depth(),"depth conservative");
        check(rim[centre+w*31]==0,"no infinite slab");
        Arrays.fill(rim,(byte)0);tableView.mask().groups()[centre]=0;
        PlaneMatte.add(tableView,level,live,rim);
        check(rim[centre]==0,"hole in instance");
        check(PlaneMatte.add(tableView,samples,live,rim)==0,"single point");
        var matte=new DepthMatte(w,h);
        check(matte.project(field,view.camera(),view.image())!=null,"depth upload");
        var later=DepthSweepTest.view(8,1,0,0,0,.50);
        check(matte.project(field,later.camera(),later.image())==null&&"age".equals(matte.result()),"expiry");
        for(int mode=0;mode<4;mode++){
            byte[] sparse=new byte[n];
            Arrays.fill(view.image().grey(),(byte)116);
            sparse[k-5]=sparse[k+5]=50;
            if(mode!=1)sparse[k-5*w]=sparse[k+5*w]=50;
            if(mode==2)view.image().grey()[k]=15;
            if(mode==3)sparse[k+5]=85;
            DepthLinks.join(view,sparse);
            check((sparse[k]!=0)==(mode==0),"open edge or incompatible layers "+mode);
        }
    }
}
