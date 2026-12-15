package fr.arpet.app.lite;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import androidx.test.platform.app.InstrumentationRegistry;
import fr.arpet.app.DashboardActivity;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

/** No camera or place database. The fixture exists only in this test APK. */
public final class RoomPlanTest {
    private static RoomMemory.Dot sample(double x,double y,double z,boolean weak){
        return new RoomMemory.Dot(new V(x,y,z),0,RoomMemory.Kind.SURFACE,.8,weak?0:.5,
            weak?1:3,0,System.currentTimeMillis(),false,0);
    }
    private static RoomAtlas.Plan room(){
        var dots=new ArrayList<RoomMemory.Dot>();
        for(int x=-10;x<=10;x++)for(int z=-8;z<=8;z++){
            if(x>=-7&&x<=-5&&z>=0&&z<=2)continue;
            dots.add(sample(.18*x,0,.18*z,x>=7&&z>=0));
        }
        for(int x=-10;x<=10;x++)for(int h=1;h<=9;h++)if(x<=-6||x>=-1)
            dots.add(sample(.18*x,.18*h,-1.59,x>7));
        for(int z=-8;z<=7;z++)for(int h=1;h<9;h++)dots.add(sample(-1.95,.18*h,z*.18,h>6&&z>1));
        for(int x=-2;x<=4;x++)for(int z=-3;z<=1;z++)dots.add(new RoomMemory.Dot(
            new V(.15*x,.55,.15*z),SceneObjects.TABLE,RoomMemory.Kind.FURNITURE,.83,.5,3,0,System.currentTimeMillis(),false,8));
        for(int x:new int[]{-2,4})for(int z:new int[]{-3,1})for(int y=1;y<4;y++)dots.add(sample(.15*x,.14*y,.15*z,false));
        for(int x=5;x<=9;x++)for(int z=3;z<=7;z++){
            dots.add(sample(.17*x,.43,.14*z,false));dots.add(sample(.17*x,(z-2)*.14+.43,.98,false));
        }
        int strong=0;
        for(var p:dots)if(p.weight()>0)strong++;
        var view=new RoomMemory.Preview(1,dots,new RoomMemory.Summary(dots.size(),strong,0,0,0,9));
        var edges=List.of(
            new RoomEdge(1,new V(-.30,.55,.15),new V(.60,.55,.15),140),
            new RoomEdge(2,new V(.60,.55,.15),new V(.60,.55,-.45),148),
            new RoomEdge(3,new V(.60,.55,.15),new V(.60,0,.15),130),
            new RoomEdge(4,new V(-.30,.55,.15),new V(-.30,0,.15),128),
            new RoomEdge(5,new V(-.18,0,-1.59),new V(-.18,1.62,-1.59),160));
        return new RoomAtlas.Plan(3,118,118,0,0,0,view,edges,3,2,1,0,null,0,0);
    }
    private static View find(View v,String name){
        if(v instanceof Button b&&name.contentEquals(b.getText())||v instanceof RoomPlanView&&name.equals("plan")||
            v instanceof RoomPlacement&&name.equals("ajustement"))return v;
        if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){
            var hit=find(group.getChildAt(i),name);if(hit!=null)return hit;
        }
        return null;
    }
    private static void press(View root,String label){
        var b=find(root,label);assertNotNull(b);assertTrue(b.isEnabled());assertTrue(b.performClick());
    }
    private static void snapshot(View v,String name)throws Exception{
        if(!"1".equals(InstrumentationRegistry.getArguments().getString("capturePlan")))return;
        var a=InstrumentationRegistry.getInstrumentation();
        var bitmap=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        a.runOnMainSync(()->v.draw(new Canvas(bitmap)));
        try(var stream=new FileOutputStream(new File(a.getTargetContext().getCacheDir(),name+".png"))){
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,stream));
        }finally{bitmap.recycle();}
    }
    @Test public void manualPreviewRequiresAnExplicitPlacement()throws Exception{
        var a=InstrumentationRegistry.getInstrumentation();
        var activity=a.startActivitySync(new Intent(a.getTargetContext(),DashboardActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        var ref=new AtomicReference<Dialog>();
        var result=new AtomicReference<RoomRegistration.Rigid>();
        var all=room();
        var points=new ArrayList<RoomMemory.Dot>();
        for(var p:all.map().dots())if(p.point().x()>.75&&p.point().z()>.3&&p.point().y()>.3)points.add(p);
        var extra=new RoomMemory.Preview(0,points,new RoomMemory.Summary(points.size(),0,0,0,0,0));
        var draft=new RoomAtlas.Draft(extra,List.of(),new RoomAtlas.Reference(2,2,RoomRegistration.Rigid.ID),
            new RoomAtlas.Reference(1,1,RoomRegistration.Rigid.ID));
        var plan=new RoomAtlas.Plan(3,118,90,0,points.size(),0,all.map(),all.edges(),2,1,0,0,draft,0,0);
        try{
            a.runOnMainSync(()->ref.set(RoomPlacement.open(activity,plan,result::set)));
            a.waitForIdleSync();
            View root=ref.get().getWindow().getDecorView();
            assertFalse(find(root,"Valider").isEnabled());
            a.runOnMainSync(()->{
                press(root,"ajustement");assertTrue(find(root,"Valider").isEnabled());
                press(root,"+5°");press(root,"Recentrer");press(root,"−5°");
            });
            a.waitForIdleSync();snapshot(root,"ajustement");
            assertNull(result.get());
            a.runOnMainSync(()->press(root,"Valider"));
            a.waitForIdleSync();assertFalse(ref.get().isShowing());
            assertEquals(Math.sin(Math.toRadians(-5)),result.get().sin(),1e-8);
        }finally{
            a.runOnMainSync(()->{if(ref.get()!=null)ref.get().dismiss();activity.finish();});
        }
    }
    // Optional public RGB-D replay. Only the local instrumentation APK can
    // receive this file. The renderer never sees the depth reference.
    @Test public void rereadPublicOffice()throws Exception{
        var a=InstrumentationRegistry.getInstrumentation();
        var assets=a.getContext().getAssets();
        org.junit.Assume.assumeTrue(java.util.Arrays.asList(assets.list("")).contains("density-demo.bin"));
        var memory=new RoomMemory();
        var rows=new ArrayList<byte[]>();
        var later=new ArrayList<byte[]>();
        var id=RoomRegistration.Rigid.ID;
        try(var stream=new java.io.DataInputStream(new java.io.BufferedInputStream(assets.open("density-demo.bin")))){
            int count=stream.readInt();
            for(int i=0;i<count;i++){
                var row=new byte[stream.readInt()];stream.readFully(row);rows.add(row);
                var added=new byte[stream.readInt()];stream.readFully(added);later.add(added.length==0?null:added);
                memory.add(MetricView.decode(row),id,1,1000+i);
            }
            assertEquals(-1,stream.read());
        }
        var excluded=new java.util.HashSet<Long>();
        for(var e:memory.cells.entrySet())if(e.getValue().unstable())excluded.add(e.getKey());
        int n=rows.size();
        var map=memory.preview(0,id,null,0,5000);
        var history=new RoomAtlas();
        var complete=new RoomAtlas();
        history.source(1,n,map,excluded);complete.source(1,n,map,excluded);
        for(int i=0;i<n;i++){
            var row=rows.get(i);var frame=MetricView.forPlan(row);
            var bits=frame.features().usable()?PlaceBook.sketch(frame.features()):null;
            history.capture(1L+i,1,1,1,id,frame,bits,row);
            complete.capture(1L+i,1,1,1,id,frame,bits,row,later.get(i));
        }
        var archive=history.assemble();
        var plan=complete.assemble();
        var old=new ArrayList<RoomMemory.Dot>();
        int stable=0;
        for(var p:archive.map().dots())if(!p.detail()&&!p.replayed()){
            old.add(p);if(p.weight()>0)stable++;
        }
        var preview=new RoomMemory.Preview(0,old,new RoomMemory.Summary(old.size(),stable,0,0,0,0));
        var base=new RoomAtlas.Plan(1,n,n,0,0,0,preview,archive.edges(),0,0,0,0,null,0,0);
        assertTrue(archive.map().dots().size()>old.size());
        assertTrue(plan.map().dots().size()>archive.map().dots().size());
        assertEquals(0,complete.badDetail);
        assertEquals(n,plan.frames());
        android.util.Log.i("ARPet-test","density "+old.size()+" / "+archive.map().dots().size()+" / "+plan.map().dots().size());
        var activity=a.startActivitySync(new Intent(a.getTargetContext(),DashboardActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        var ref=new AtomicReference<Dialog>();
        try{
            int i=0;
            for(var scene:new RoomAtlas.Plan[]{base,archive,plan}){
                String title=new String[]{"Avant","Relu","Après"}[i];
                a.runOnMainSync(()->ref.set(RoomViewer.open(activity,"Bureau · "+title,scene)));
                a.waitForIdleSync();
                View root=ref.get().getWindow().getDecorView();
                var view=find(root,"plan");assertNotNull(view);
                boolean[] loaded={false};
                for(int j=0;j<600&&!loaded[0];j++){
                    a.runOnMainSync(()->loaded[0]=view.getContentDescription()!=null);
                    if(!loaded[0])Thread.sleep(40);
                }
                assertTrue(loaded[0]);a.waitForIdleSync();
                snapshot(root,new String[]{"avant","historique","apres"}[i++]);
                a.runOnMainSync(()->ref.get().dismiss());
            }
        }finally{
            a.runOnMainSync(()->{if(ref.get()!=null)ref.get().dismiss();activity.finish();});
        }
    }
    @Test public void exploreModel()throws Exception{
        var a=InstrumentationRegistry.getInstrumentation();
        var activity=a.startActivitySync(new Intent(a.getTargetContext(),DashboardActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        var ref=new AtomicReference<Dialog>();
        var plan=room();
        try{
            a.runOnMainSync(()->ref.set(RoomViewer.open(activity,"Pièce témoin",plan)));
            a.waitForIdleSync();
            View root=ref.get().getWindow().getDecorView();
            var view=find(root,"plan");assertNotNull(view);
            boolean[] loaded={false};
            for(int i=0;i<125&&!loaded[0];i++){
                a.runOnMainSync(()->loaded[0]=view.getContentDescription()!=null);
                if(!loaded[0])Thread.sleep(40);
            }
            assertTrue(loaded[0]);assertTrue(view.getHeight()>130);
            assertTrue(view.getContentDescription().toString().contains("3 visites"));
            assertFalse(view.getContentDescription().toString().contains("Zone"));
            snapshot(root,"relief");
            a.runOnMainSync(()->{press(root,"+");press(root,"−");press(root,"Dessus");press(root,"À revoir");});
            a.waitForIdleSync();snapshot(root,"lacunes");
            a.runOnMainSync(()->{press(root,"Suivant");press(root,"Points");press(root,"Recentrer");press(root,"Relief");press(root,"Fermer");});
            a.waitForIdleSync();assertFalse(ref.get().isShowing());
        }finally{
            a.runOnMainSync(()->{if(ref.get()!=null)ref.get().dismiss();activity.finish();});
        }
    }
}
