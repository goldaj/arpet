package fr.arpet.core;

public final class GardenTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        long step=Garden.INTERVAL;
        long day=20000*86400000L, now=day+12*3600000,elapsed=2*step;
        Bond bond=new Bond("Moka",5,15);
        var g=Garden.empty().advance(now,elapsed,4,0,bond,false);
        check(g.moments()==0&&g.latest(0)==null,"invented first visit");
        var first=g.current(12,bond);
        var partial=g.advance(now+step/3,elapsed+step/3,4,0,bond,false);
        var tick=partial.advance(now+step,elapsed+step,4,0,bond,false);
        check(tick.latest(0)==first&&tick.moments()==1,"timeline");
        var busy=tick.advance(now+5*step,elapsed+5*step,4,0,bond,true);
        check(busy.moments()==1&&busy.remainder()==0,"double camera activity");
        var jump=busy.advance(now+40*step,elapsed+5*step+1,4,0,bond,false);
        check(jump.moments()==1&&jump.remainder()==1,"clock change");
        var back=jump.advance(now,elapsed+5*step+2,4,0,bond,false);
        check(back.moments()==1&&back.remainder()==2,"clock rollback");
        var reboot=tick.advance(now+5*step,1,5,0,bond,false);
        check(reboot.moments()==5,"time across reboot");
        var batch=g.advance(now+144*step,elapsed+144*step,4,0,bond,false);
        var split=g;
        for(int i=1;i<=144;i++)split=split.advance(now+i*step,elapsed+i*step,4,0,bond,false);
        check(batch.equals(split),"widget visits changed evolution");
        check(batch.flowers()>0&&batch.walks()>10&&batch.naps()>10&&batch.stage()==3,"life variety");
        var after=batch.advance(now+70000*step,7,5,0,bond,false);
        check(after.moments()==288&&after.flowers()>=batch.flowers()&&bond.points()==130,"long absence");
        for(int hour=0;hour<24;hour++){
            var a=g.current(hour,bond);
            if(hour<6||hour>=22)check(a==Garden.Activity.DREAM||a==Garden.Activity.FIREFLIES,"night");
        }
        check(after.latest(-1)==null&&after.latest(4)==null,"recent activity bound");
        System.out.println("PASS garden continuity, camera exclusion, day and night, absence, widget and clock changes");
    }
}
