package fr.arpet.app.lite;

public final class HeightAgreementTest {
    private static final long MS=1_000_000L,T=1000*MS;
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static double trace(double amplitude,boolean wrong){
        var imu=new VerticalMotion();
        var check=new HeightAgreement();check.reset(1.85);check.reference(T,1.85);
        double h=1.85,peak=0,max=0,w=Math.PI/1.6;
        imu.sample(T-10*MS,9.80665);
        for(int i=0;i<=320;i++){
            double t=.01*i;
            double ay=-.5*amplitude*w*w*Math.cos(t*w);
            imu.sample(T+i*10*MS,9.80665+ay);
            if(i%10!=0||i==0)continue;
            double truth=1.85-.5*amplitude*(1-Math.cos(t*w));
            double dy=.5*amplitude*(Math.cos(t*w)-Math.cos((t-.1)*w));
            var p=check.estimate(imu,T+i*10*MS,h+dy+(wrong&&i%40==0?.065:0));
            check(p!=null,"missing interval");
            h=p.adjusted();check.commit(p,p.time(),h);
            peak=Math.max(peak,h);max=Math.max(max,Math.abs(h-truth));
        }
        check(check.estimate(imu,T+3500*MS,h+.04)==null,"no acceleration extrapolation");
        check.interrupt();check(check.estimate(imu,T+3200*MS,h)==null,"stream break");
        System.out.printf("Hauteur amplitude %.2f parasites %b max %.3f fin %.3f pic %.3f%n",amplitude,wrong,max,h,peak);
        return max;
    }
    public static void main(String[] args){
        check(trace(1.18,false)<.01,"genuine bend");
        check(trace(-.45,false)<.01,"legitimate lift above calibration");
        check(trace(0,true)<.12,"unsupported jumps");
        var normal=new HeightAgreement();var motion=new VerticalMotion();
        normal.reset(1.48);normal.reference(T,1.48);
        for(int i=0;i<=12;i++)motion.sample(T+i*10*MS,9.80665+.2*Math.sin(i*.5));
        check(normal.estimate(motion,T+100*MS,1.44).correction()==0,"no clipping of a normal descent");
        normal.reference(T,2.25);
        check(normal.estimate(motion,T+100*MS,2.32).correction()<-.01,"brake unsupported height drift");
        var scale=new HeightAgreement();var imu=new VerticalMotion();
        scale.reset(1.65);scale.reference(T,2.24);
        for(int i=0;i<=20;i++)imu.sample(T+i*10*MS,9.80665);
        check(scale.estimate(imu,T+100*MS,2.24).adjusted()==2.24,"no auto lowering while static");
    }
}
