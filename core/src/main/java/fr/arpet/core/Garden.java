package fr.arpet.core;

/** Local, event-driven life between camera visits. No timer to keep alive,
 * no rewards to farm by repeatedly opening the application. */
public record Garden(long lastWall,long uptime,int boot,long remainder,int moments,int flowers,
                     int walks,int naps,int recent) {
    public static final long INTERVAL=20*60_000L;
    private static final long DAY=86_400_000L;
    public enum Activity {
        OBSERVE("Observe les nuages","a suivi les nuages"),
        RUN("Court après le vent","a fait le tour de la prairie"),
        REST("Somnole dans l’herbe","a fait une sieste"),
        GROW("Veille sur les fleurs","a fait éclore une fleur"),
        FIREFLIES("Suit les lucioles","a joué avec les lucioles"),
        STRETCH("S’étire au soleil","s’est étiré au soleil"),
        DREAM("Rêve sous les étoiles","a rêvé sous les étoiles");
        public final String now, past;
        Activity(String now,String past){this.now=now;this.past=past;}
    }
    private static final Activity[] OPTIONS=Activity.values();
    public Garden {
        remainder=Math.max(0,Math.min(INTERVAL-1,remainder));
        moments=Math.max(0,moments);
        flowers=Math.max(0,Math.min(moments,flowers));
        walks=Math.max(0,Math.min(moments,walks));
        naps=Math.max(0,Math.min(moments,naps));
    }
    public static Garden empty(){return new Garden(0,0,-1,0,0,0,0,0,0);}
    public Activity latest(int index){
        if(index<0||index>=Math.min(4,moments))return null;
        return OPTIONS[((recent>>>(3*index))&7)%OPTIONS.length];
    }
    public Activity current(int localHour,Bond bond){
        return choose(moments,localHour,bond);
    }
    private static Activity choose(int cycle,int hour,Bond bond){
        int pick=Math.floorMod(cycle*137+cycle/3*27+29*hour,101);
        if(hour<6 || hour>=22)return pick<76?Activity.DREAM:Activity.FIREFLIES;
        if(hour<9 && pick<47)return Activity.STRETCH;
        if(hour>=19 && pick<40)return Activity.FIREFLIES;
        if(pick>83)return Activity.GROW;
        if(pick<19)return Activity.REST;
        // A playful history makes runs more frequent. Affection favours gardening.
        if(pick<39+Math.min(18,bond.games()*3))return Activity.RUN;
        if(pick<46+Math.min(19,bond.cuddles()))return Activity.GROW;
        return Activity.OBSERVE;
    }
    public int stage(){return moments<6?0:moments<36?1:moments<144?2:3;}
    public String label(){return switch(stage()){
        case 0 -> "Petit coin d’herbe";
        case 1 -> "Jardin en herbe";
        case 2 -> "Jardin fleuri";
        default -> "Prairie des lucioles";
    };}
    public Garden advance(long now,long elapsed,int currentBoot,long zoneOffset,Bond bond,boolean withCamera){
        if(now<=0||elapsed<0)return this;
        long duration=0;
        if(lastWall>0&&!withCamera){
            // Monotonic time resists wall clock edits. On a reboot, limit
            // extrapolation even if the date was changed by several years.
            boolean same=boot>=0&&boot==currentBoot;
            if(same&&elapsed>=uptime)duration=elapsed-uptime;
            else if(now>lastWall)duration=now-lastWall;
        }
        long total=remainder+Math.min(2*DAY,duration);
        int n=moments,g=flowers,w=walks,s=naps,r=recent;
        while(total>=INTERVAL && n<Integer.MAX_VALUE){
            long when=now-total+zoneOffset;
            int hour=(int)(Math.floorMod(when,DAY)/3_600_000L);
            Activity a=choose(n++,hour,bond);
            r=((r<<3)|a.ordinal())&4095;
            if(a==Activity.GROW)g++;
            if(a==Activity.RUN||a==Activity.FIREFLIES)w++;
            if(a==Activity.REST||a==Activity.DREAM)s++;
            total-=INTERVAL;
        }
        return new Garden(now,elapsed,currentBoot,total%INTERVAL,n,g,w,s,r);
    }
}
