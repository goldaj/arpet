package fr.arpet.app.lite;
import java.util.Arrays;
import java.util.Locale;
import static fr.arpet.app.lite.RoomReplay.*;

/** Isolate the optical work from rasterisation, logging and the renderer.
 * Timings are descriptive, never acceptance thresholds. No camera input. */
public final class DirectCost {
    private static String times(long[] values,int count){
        if(count==0)return "–";
        Arrays.sort(values,0,count);
        return String.format(Locale.US,"%.2f/%.2f/%.2f",values[count/2]*1e-6,
            values[count*95/100]*1e-6,values[count*99/100]*1e-6);
    }
    private static void measure(int code){
        int n=330,route=code/100;
        var frames=new GroundFlow.Frame[n];
        var scene=new RoomOcclusion(code%10,true,true);
        for(int i=0;i<n;i++){
            int k=code<100?i:i+140;
            frames[i]=image(k,at(k*.033,route,true),0,code/10%10,scene);
        }
        var solver=new DirectFloor();
        for(boolean enabled:new boolean[]{false,true}){
            long[] total=new long[n*3],plane=new long[n*3],axis=new long[n*3];
            int hits=0,checked=0,directions=0;
            for(int j=-1;j<3;j++){
                solver.reset();solver.allowLayers=enabled;
                for(int i=0;i<n;i++){
                    long start=System.nanoTime();
                    var d=solver.track(frames[i]);
                    long cost=System.nanoTime()-start;
                    if(j<0)continue;
                    total[j*n+i]=cost;
                    if(d!=null&&d.layer()!=null&&d.layer().support()>0)hits++;
                    if(solver.profileNs()>0)plane[checked++]=solver.profileNs();
                    if(solver.directionNs()>0)axis[directions++]=solver.directionNs();
                }
            }
            System.out.printf(Locale.US,
                "%d active=%b n=%d total=%s ms profile=%d/%d %s ms direction=%d %s ms%n",
                code,enabled,total.length,times(total,total.length),hits,checked,
                times(plane,checked),directions,times(axis,directions));
        }
    }
    public static void main(String[] args){
        System.out.println("Durées en ms, médiane / p95 / p99");
        if(args.length==0)for(int code:new int[]{0,401,526,103,405,427})measure(code);
        else for(String id:args)measure(Integer.parseInt(id));
    }
}
