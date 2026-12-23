package fr.arpet.core;

/** Voluntary interactions. Time advances only while the scene is active.
 * Reactions deform the coat and eyelids without changing the locomotion model. */
public final class Together {
    public enum Action { NONE, CUDDLE, GREET, NAP, DANCE, CATCH, WON }
    public static final int GOAL=3;
    private double age,phase,cooldown;
    private Action action=Action.NONE;
    private boolean playing;
    private int caught,generation;
    public Action action(){return action;}
    public boolean playing(){return playing;}
    public int caught(){return caught;}
    public int target(){return generation;}
    public double phase(){return phase;}
    public double age(){return age;}
    public boolean attentive(){return playing||action!=Action.NONE;}
    private void start(Action next){action=next;phase=0;}
    public void clear(){
        playing=false;
        caught=0;generation++;
        start(Action.NONE);
    }
    public void play(){
        clear();playing=true;
        start(Action.GREET);
    }
    public void rest(){
        boolean wake=action==Action.NAP;
        clear();
        start(wake?Action.GREET:Action.NAP);
    }
    public void greet(){clear();start(Action.GREET);}
    public void dance(){clear();start(Action.DANCE);}
    /** A continuous stroke is a single friendly gesture, never an XP stream. */
    public Bond.Reward stroke(){
        if(playing)return null;
        if(action!=Action.CUDDLE||phase>.52)start(Action.CUDDLE);
        if(cooldown>0)return null;
        cooldown=1.20;
        return Bond.Reward.CUDDLE;
    }
    public boolean ready(){return playing&&(action!=Action.CATCH||phase>.45);}
    /** Reject taps captured on a different star, even if GL was busy. */
    public boolean catchStar(int id){
        if(!ready()||generation!=id)return false;
        generation++;
        if(++caught==GOAL){
            playing=false;
            start(Action.WON);
        }else start(Action.CATCH);
        return true;
    }
    public void tick(double seconds){
        if(!Double.isFinite(seconds)||seconds<=0)return;
        double dt=Math.min(.10,seconds);
        age+=dt;phase+=dt;cooldown=Math.max(0,cooldown-dt);
        double length=switch(action){
            case NONE -> 0;
            case CUDDLE -> 1.6;
            case GREET,CATCH -> .84;
            case DANCE,WON -> 2.45;
            case NAP -> 24;
        };
        if(action!=Action.NONE&&phase>=length)start(Action.NONE);
    }
    private static double ease(double x){
        x=Math.min(1,Math.max(0,x));
        return x*x*(3-2*x);
    }
    /** All poses keep the same contact height, including the victory dance. */
    public PetPose react(PetPose pose){
        if(action==Action.NONE)return pose;
        double flatten=0,eyes=pose.eyeOpen(),t=phase;
        switch(action){
            case CUDDLE -> {
                double amp=ease(t/.18)*ease((1.6-t)/.55);
                flatten=amp*(.135+.018*Math.sin(t*11));
                eyes*=1-.98*amp;
            }
            case DANCE,WON -> {
                double amp=ease(t/.24)*ease((2.45-t)/.46);
                flatten=.145*amp*Math.sin(13*t);
                eyes*=1-.93*amp*Math.max(0,Math.sin(6.5*t));
            }
            case NAP -> {
                double amp=ease(t/.9)*ease((24-t)/.8);
                flatten=amp*(.25+.025*Math.cos(2.4*t));
                eyes*=1-amp;
            }
            case GREET,CATCH -> {
                double amp=ease(t/.12)*ease((.84-t)/.42);
                flatten=.105*Math.sin(t*11)*amp;
                eyes=Math.max(eyes,amp);
            }
            default -> { }
        }
        double sy=1-flatten;
        return new PetPose(pose.elevation(),pose.horizontalScale()/Math.sqrt(sy),pose.verticalScale()*sy,eyes);
    }
}
