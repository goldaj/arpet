package fr.arpet.app.lite;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Feed chronological, de-duplicated launches from replay-learning.py.
 * Each loss is computed from a prediction made before the result arrived. */
public final class LearningReplay {
    public static void main(String[] args)throws Exception{
        SessionLearning learned=new SessionLearning();
        double total=0,cost=0;int samples=0;
        for(int i=0;i<args.length;i++){
            // Simulate process death at every boundary.
            var restored=new SessionLearning();
            if(!restored.restore(learned.encode()))throw new AssertionError();
            learned=restored;learned.begin();
            var legacy=new VisualForecast();var current=new VisualForecast();current.learning=learned;
            double prior=0,live=0;int count=0;long last=0;
            for(var row:Files.readAllLines(Path.of(args[i]))){
                if(row.equals("-")){current.reset();legacy.reset();last=0;continue;}
                var s=row.split(" ");
                double[] d=new double[s.length];
                for(int j=0;j<s.length;j++)d[j]=Double.parseDouble(s[j]);
                long stamp=Long.parseLong(s[0]);double lost=1-d[1];
                if(last>0&&stamp-last>=35_000_000L&&stamp-last<=380_000_000L){
                    double a=legacy.risk()-lost,b=current.risk()-lost;
                    prior+=a*a;live+=b*b;count++;
                }
                last=stamp;
                for(var f:new VisualForecast[]{legacy,current})
                    f.observe(stamp,d[1]!=0,(int)d[2],(int)d[3],d[4],d[5],d[6],(int)d[7],d[8]!=0,(int)d[9],(int)d[10],d[11]);
            }
            System.out.printf(Locale.ROOT,"Lancement %d · %d paires · Brier %.6f → %.6f%n",i+1,count,prior/count,live/count);
            total+=prior;cost+=live;samples+=count;
        }
        var output=System.getProperty("arpet.output");
        if(output!=null)Files.write(Path.of(output),learned.encode());
        var stats=learned.score(SessionLearning.Task.TRACK);
        System.out.printf(Locale.ROOT,"Total %d · %.6f → %.6f · modifiées %d%n",samples,total/samples,cost/samples,stats.applied());
    }
}
