package fr.arpet.core;

/** Local, monotonic progression. No clock, owner identity, scene, location
 * or remote identifier. Returning after a long absence has no cost. */
public record Bond(String name,int cuddles,int games) {
    public static final String DEFAULT_NAME="Moka";
    private static final int CAP=1_000_000;
    private static final int[] MILESTONES={0,10,35,90,180};
    public static final int DANCE_AT=MILESTONES[1];
    public enum Reward { CUDDLE, GAME }
    public Bond {
        name=cleanName(name);
        cuddles=Math.min(CAP,Math.max(0,cuddles));
        games=Math.min(CAP,Math.max(0,games));
    }
    public static String cleanName(String name){
        if(name==null)return DEFAULT_NAME;
        StringBuilder out=new StringBuilder();
        boolean space=false;
        int count=0;
        for(int i=0;i<name.length()&&count<18;){
            int c=name.codePointAt(i);i+=Character.charCount(c);
            if(Character.isWhitespace(c)||Character.isSpaceChar(c)){space=out.length()>0;continue;}
            if(Character.isISOControl(c)||Character.getType(c)==Character.FORMAT
                    ||Character.getType(c)==Character.SURROGATE||c==0xFFFD)continue;
            if(space){
                if(count>=17)break;
                out.append(' ');count++;space=false;
            }
            out.appendCodePoint(c);count++;
        }
        return count==0?DEFAULT_NAME:out.toString();
    }
    public Bond rename(String chosen){return new Bond(chosen,cuddles,games);}
    public Bond add(Reward reward){
        return switch(reward){
            case CUDDLE -> new Bond(name,cuddles+1,games);
            case GAME -> new Bond(name,cuddles,games+1);
        };
    }
    public int points(){return 2*cuddles+8*games;}
    public boolean dance(){return points()>=DANCE_AT;}
    public int level(){
        for(int i=1;i<MILESTONES.length;i++)if(points()<MILESTONES[i])return i;
        return MILESTONES.length;
    }
    public int next(){return level()==MILESTONES.length?0:MILESTONES[level()];}
    public double progress(){
        int previous=MILESTONES[level()-1];
        return next()==0?1:(points()-previous)/(double)(next()-previous);
    }
    public String label(){
        return switch(level()){
            case 1 -> "Découverte";
            case 2 -> "Confiance";
            case 3 -> "Complicité";
            case 4 -> "Amitié";
            default -> "Inséparables";
        };
    }
}
