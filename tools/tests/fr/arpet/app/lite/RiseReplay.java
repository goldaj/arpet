package fr.arpet.app.lite;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Locale;

/** Causal replay of recorded velocity checks. Neither photos nor world
 * coordinates are necessary. The recorded downstream estimates stay fixed. */
public final class RiseReplay {
    private static final class Period {
        private final double start,end;
        private int count,rejected;
        Period(String a,String b){
            start=Double.parseDouble(a);end=Double.parseDouble(b);
            if(!(start<end))throw new IllegalArgumentException("Expected increasing time bounds in seconds");
        }
        void observe(double time,boolean hit){
            if(time>=start&&time<end){
                count++;
                if(hit)rejected++;
            }
        }
        void report(){
            System.out.printf(Locale.ROOT,"%.3f to %.3fs overlapping %d/%d%n",start,end,rejected,count);
        }
    }
    public static void main(String[] args) throws Exception {
        if(args.length%2!=0)throw new IllegalArgumentException("Expected pairs of bounds");
        var periods=new Period[args.length/2];
        for(int i=0;i<periods.length;i++)periods[i]=new Period(args[2*i],args[2*i+1]);
        var up=new VerticalMotion();
        var check=new RapidHeightCheck();
        int n=0,steps=0,drifts=0,measured=0,continuations=0,poses=0,touched=0;
        var cuts=new java.util.TreeSet<Long>();
        var in=new BufferedReader(new InputStreamReader(System.in));
        for(String line;(line=in.readLine())!=null;){
            String[] v=line.trim().split(" +");
            if(v[0].equals("a")&&v.length==3){
                up.sample(Long.parseLong(v[1]),Double.parseDouble(v[2]));continue;
            }
            if(v[0].equals("r")&&v.length==1){check.clear();cuts.clear();continue;}
            if(v[0].equals("x")&&v.length==1){check.clear();continue;}
            if(v[0].equals("p")&&v.length==4){
                // Count recorded chains whose time interval includes a
                // rejected endpoint. The replacement pose is unknown.
                poses++;
                Long cut=cuts.higher(Long.parseLong(v[2]));
                boolean hit=cut!=null&&cut<=Long.parseLong(v[3]);
                if(hit)touched++;
                double time=Double.parseDouble(v[1])*.001;
                for(var period:periods)period.observe(time,hit);
                continue;
            }
            if(!v[0].equals("d")||v.length!=10)throw new IllegalArgumentException("Expected 10 fields");
            boolean accepted=check.accept(up,Long.parseLong(v[2]),Long.parseLong(v[3]),
                    Double.parseDouble(v[4]),Double.parseDouble(v[5]),Double.parseDouble(v[6]),
                    v[7].equals("1"),v[8].equals("1"),Long.parseLong(v[9]));
            n++;
            if(Double.isFinite(check.innovation))measured++;
            if(!accepted){
                cuts.add(Long.parseLong(v[3]));
                if(check.result==RapidHeightCheck.Result.CONTINUATION){continuations++;continue;}
                System.out.printf(Locale.ROOT,"%.3fs %s speed %+.3f change %+.3f%n",Double.parseDouble(v[1])*.001,
                        check.result,check.rate,check.innovation);
                if(check.result==RapidHeightCheck.Result.IMPULSE)steps++;
                else drifts++;
            }
        }
        if(n==0)throw new IllegalArgumentException("No rapid links");
        System.out.printf(Locale.ROOT,"pairs %d compared %d impulse %d conflict %d continuation %d overlapping %d/%d%n",
                n,measured,steps,drifts,continuations,touched,poses);
        for(var period:periods)period.report();
    }
}
