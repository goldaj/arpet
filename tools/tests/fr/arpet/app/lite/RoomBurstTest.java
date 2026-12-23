package fr.arpet.app.lite;

import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.ArrayList;
import java.util.Set;

public final class RoomBurstTest {
    private static void require(boolean value,String what){if(!value)throw new AssertionError(what);}
    private static void meter(){
        var rate=new RoomRate();
        long ms=1_000_000L;
        require(rate.label(0).isEmpty(),"empty meter");
        rate.add(1,1);
        require(rate.label(2).equals("<1 mes./s"),"one hit");
        rate.add(20*ms,23);
        require(rate.label(60*ms).equals("8 mes./s"),"trailing rate");
        require(rate.label(3020*ms).isEmpty(),"stationary expiration");
        rate.add(4000*ms,10);rate.clear();
        require(rate.label(4000*ms).isEmpty(),"new room");
    }
    private static void details()throws Exception{
        var v=DepthSweepTest.view(0,0);
        V a=new V(-.055,0,-1.4),b=new V(.055,0,-1.4);
        require(RoomMemory.key(a)==RoomMemory.key(b),"one coarse cell");
        var raw=new MetricView(1,v.camera(),v.image().crop(),.04,
            new PlacePrint.Signature(new PlacePrint.Feature[0]),new double[0],
            new MetricView.Sample[]{new MetricView.Sample(a,0,.98),new MetricView.Sample(b,0,.96)});
        var memory=new RoomMemory();
        memory.add(raw,Rigid.ID,1,1000);
        var base=memory.preview(0,Rigid.ID,null,0,5000);
        require(base.dots().size()==1,"navigation remains coarse");
        var survey=new RoomSurvey(base.dots(),Set.of());
        var bytes=raw.encode();var read=MetricView.forPlan(bytes);
        require(read.samples().length==2&&MetricView.forMatch(bytes).samples().length==0,"separate readers");
        survey.add(read,Rigid.ID,1);survey.add(read,Rigid.ID,1);
        var more=survey.draw(base);
        require(more.dots().size()==2&&more.stats().stable()==0&&base.dots().size()==1,"no duplicate or new vote");
        var retired=new RoomSurvey(base.dots(),Set.of(RoomMemory.key(a)));
        retired.add(read,Rigid.ID,1);retired.track(b);
        require(retired.draw(base).dots().size()==1,"no retired point");
        var pack=new byte[]{58,72,5,0,0,(byte)244};
        var dots=new ArrayList<V>();
        require(!RoomBurst.read(new byte[]{58,72,5,0,0,(byte)244,2,2,1,0,0,0},v.camera(),
            (p,label,score,x,y)->dots.add(p))&&dots.isEmpty(),"malformed tail");
        require(RoomBurst.read(pack,v.camera(),(p,label,score,x,y)->dots.add(p))&&dots.size()==1,"one real sample");
        pack[4]=(byte)SceneObjects.PERSON;
        require(!RoomBurst.read(pack,v.camera(),(p,label,score,x,y)->dots.add(p))&&dots.size()==1,"person excluded");
    }
    public static void main(String[] args)throws Exception{
        meter();details();
        var sweep=new DepthSweep();var window=new RoomBurst<Integer>();
        int points=0,good=0;
        var used=new java.util.HashSet<Integer>();
        for(int i=0;i<9;i++){
            var job=window.add(1,i,DepthSweepTest.view(i,0),0,true);
            if(i<2)require(job==null,"no third view");
            if(job==null)continue;
            require(job.id()<i&&used.add(job.id()),"original target once");
            var result=job.measure(sweep,1);
            var data=RoomBurst.encode(job,result);if(data==null)continue;
            var eye=job.target().camera();var errors=new ArrayList<Double>();
            require(RoomBurst.read(data,eye,(p,label,score,x,y)->{
                require((x-4)%6!=0||(y-4)%6!=0,"interleaved seeds");
                errors.add(p.minus(DepthSweepTest.intersect(eye,eye.ray(x,y))).norm());
            }),"replay codec");
            for(double error:errors){points++;if(error<.12)good++;}
        }
        require(points>100&&good>.80*points,"recovered depth "+good+"/"+points);
        require(window.add(2,9,DepthSweepTest.view(9,0),0,true)==null,"new generation");
        window.clear();
        for(int i=0;i<6;i++)require(window.add(1,i,DepthSweepTest.view(i,0,.2,0,0,.5),0,true)==null,"no translation");
        for(int mode=0;mode<=4;mode++){
            window.clear();
            for(int i=0;i<5;i++){
                var work=window.add(1,i,DepthSweepTest.view(i,mode),0,mode!=0);
                if(mode==0||mode==3||mode==4)require(work==null,"load, blur or motion");
                if(mode==1&&work!=null)require(RoomBurst.encode(work,work.measure(sweep,1))==null,"blank wall");
            }
        }
        System.out.printf("Relecture · %d points · %d à moins de 12 cm · %d expositions%n",points,good,used.size());
    }
}
