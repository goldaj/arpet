package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

public final class ForecastTest {
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    private static final long MS=1_000_000L;
    private static PoseWindow.Row row(int i,double shift,double confidence){
        return new PoseWindow.Row((1000+120L*i)*MS,new Vec2(shift,0),1.24,confidence,new Vec2(0,0),0,new Vec2(0,0),0);
    }
    public static void main(String[] args){
        VisualForecast forecast=new VisualForecast();
        int[] sample={0,1,7,10,14,30,55,70};
        // Independently computed with the offline reference, in time order.
        double[] expected={.6438768633,.3679967931,.5452082726,.2591120506,.100805855,.6680712362,.1585796119,.1494412894};
        int j=0;
        for(int i=0;i<=70;i++){
            boolean bad=i%11>=6&&i%11<=8||i%17==0;
            forecast.observe((1000+132L*i)*MS,!bad,bad?2:8,9,.008,.08,.99,12,false,7,9,.026);
            if(i==sample[j]){
                check(Math.abs(forecast.risk()-expected[j])<1e-8,"offline vs mobile "+i+" "+forecast.risk());j++;
            }
        }
        forecast.reset();check(forecast.risk()==.5,"reset");
        var sparse=new PoseWindow();var fragile=new PoseWindow();
        int s=0,f=0;
        for(int i=0;i<32;i++){
            if(sparse.append(row(i,0,.9),.06)!=null)s++;
            if(fragile.append(row(i,0,.9),.55)!=null)f++;
        }
        check(sparse.size()==24&&s<=10&&f>s&&sparse.saved()>0,"ordinary sampling");
        check(sparse.append(row(32,.075,.94),.03)!=null,"confident step");
        check(sparse.append(row(33,.075,.94),.03)!=null,"step confirmation");
        check(sparse.append(row(34,.075,0),.03)!=null,"dropout");
        System.out.println("Prévision causale identique Python / Android, cadence et reprise vérifiées");
    }
}
