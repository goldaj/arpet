package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

public final class EarlyFrameTest {
    private static final long MS=1_000_000L;
    private static final class Sensor implements LitePoseSource {
        long offset;
        public boolean start(){return true;}
        public void stop(){}
        public Estimate sample(long time){
            return new Estimate(new float[]{1,0,0,0,1,0,0,0,1},new Vec2(0,0),time+offset);
        }
        public Estimate sampleAt(long frame,long now){return sample(frame);}
    }

    public static void main(String[] args)throws Exception{
        long stamp=1600*MS,now=stamp+87*MS;
        var worker=new DirectWorker();
        var metadata=new ExposureHistory();
        var sensor=new Sensor();
        worker.start();
        try{
            var early=new EarlyFrame(worker,worker.generation(),sensor,metadata,MotionFixture.CROP,
                0,1.30,0,stamp,128,192);
            byte[] pixels=new byte[128*192];
            metadata.add(stamp-33*MS,18*MS,22*MS);
            if(early.offer(stamp,pixels,now))throw new AssertionError("Décalage approximatif");
            metadata.add(stamp,18*MS,22*MS);
            if(early.offer(stamp,pixels,stamp+19*MS))throw new AssertionError("Pose future");
            sensor.offset=-MS;
            if(early.offer(stamp,pixels,now))throw new AssertionError("Rotation extrapolée");
            sensor.offset=0;
            if(!early.offer(stamp,pixels,now)||early.offer(stamp,pixels,now))
                throw new AssertionError("Doublon YUV");
            var later=RoomReplay.image(1,RoomReplay.at(0,0),0,0);
            if(worker.offer(later,stamp))throw new AssertionError("Même exposition via GL");
            long deadline=System.nanoTime()+2000*MS;
            DirectWorker.Result result;
            do{
                if(worker.poll(stamp+19*MS)!=null)throw new AssertionError("Résultat du futur");
                result=worker.poll(stamp+20*MS);
                if(result==null)Thread.sleep(1);
            }while(result==null&&System.nanoTime()<deadline);
            if(result==null||result.failed()||!result.early()||result.time()!=stamp+20*MS)
                throw new AssertionError("Mauvais instant de capture");
            worker.clear();
            if(early.offer(stamp,pixels,now))throw new AssertionError("Ancienne génération");
        }finally{worker.stop();}
        var slow=RoomReplay.run(true,true,0,3,false,3,true);
        if(slow.direct()<110||slow.p95()>48||slow.scale()>.13||slow.rms()>.055)
            throw new AssertionError("Flexion à faible fréquence de rendu "+slow);
    }
}
