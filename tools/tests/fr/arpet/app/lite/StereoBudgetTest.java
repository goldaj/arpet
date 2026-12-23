package fr.arpet.app.lite;

/** A slow device examines fewer neighbourhoods, never fewer exposures
 * for a confirmed depth. Check recovery and the spatial cost of that choice. */
public final class StereoBudgetTest {
    private static final long MS=1_000_000L;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}

    private record Run(int tested,int confirmed,int masks){}
    private static Run run(int stride){
        var sweep=new DepthSweep();
        int sampled=0,checked=0,masks=0;
        for(int i=0;i<9;i++){
            var frame=DepthSweepTest.view(i,0);
            var result=sweep.measure(frame,stride);
            if(i<2)check(result.checked()==0&&result.field()==null,"missing third view");
            sampled+=result.tested();
            checked+=result.checked();
            if(result.field()!=null)masks++;
        }
        sweep.clear();
        for(int i=0;i<6;i++){
            var flat=DepthSweepTest.view(i,1);
            var result=sweep.measure(flat,stride);
            check(result.checked()==0&&result.field()==null,"flat appearance");
        }
        return new Run(sampled,checked,masks);
    }

    public static void main(String[] args){
        var budget=new StereoBudget();
        long t=50_000*MS;
        check(StereoBudget.nextMeasurement(t,t+44*MS,350*MS,false)==t+920*MS,"late dispatch");
        check(StereoBudget.nextMeasurement(t,t+20*MS,28*MS,false)==t+160*MS,"low load");
        check(StereoBudget.nextMeasurement(t,t,3*MS,true)==t+230*MS,"protect tracking");
        check(StereoBudget.nextMeasurement(t,t+21*MS,14*MS,false)==t+107*MS,"short stereo");
        check(StereoBudget.nextMeasurement(t,t+50*MS,20*MS,false)==t+150*MS,"bounded throughput");
        int cases=0;
        for(boolean strained:new boolean[]{false,true})for(int lag=0;lag<=370;lag+=2)
            for(int work=0;work<=1800;work+=10){
                long due=StereoBudget.nextMeasurement(t,t+lag*MS,work*MS,strained);
                check(due>=t+(lag+(strained?230:86))*MS&&due<=t+920*MS,"bounded clock");
                cases++;
            }
        System.out.println("Exposure scheduling "+cases+" dispatch, load and tracking combinations");
        check(budget.choose(false,0,0,false,true)==4,"unconfirmed first pair");
        check(budget.choose(false,0,0,true,true)==8,"interpreter warming");
        check(budget.choose(false,0,0,false,false)==1,"full density for confirmed views");
        check(budget.choose(false,0,0)==1,"nominal");
        check(budget.choose(true,0,0)==2,"tracking first");
        check(budget.choose(false,410*MS,0)==8,"old input");
        check(budget.choose(false,0,360*MS)==8,"cold CPU");
        budget.observe(1,640*MS,false);
        check(budget.choose(false,0,0)==8,"overrun");
        for(int level=8;level>1;level/=2){
            budget.observe(level,15*MS,false);
            check(budget.choose(false,0,0)==level,"no oscillation");
            budget.observe(level,15*MS,false);
            check(budget.choose(false,0,0)==level/2,"recovery");
        }
        budget.observe(1,110*MS,false);
        check(budget.choose(false,0,0)==2,"small overrun");
        budget.reset();
        check(budget.choose(false,0,0)==1,"new session");
        Run full=run(1);
        for(int stride:new int[]{2,4,8}){
            var reduced=run(stride);
            System.out.printf("Stereo 1/%d examined %d/%d confirmed %d masks %d%n",
                stride,reduced.tested,full.tested,reduced.confirmed,reduced.masks);
            check(reduced.tested*stride<1.12*full.tested,"cost");
            check(reduced.confirmed*stride>.68*full.confirmed,"retained quality");
            check(reduced.masks>=4,"usable layers");
        }
    }
}
