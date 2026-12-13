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
