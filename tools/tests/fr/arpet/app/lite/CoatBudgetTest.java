package fr.arpet.app.lite;
import fr.arpet.app.render.FurQuality;
public final class CoatBudgetTest {
    public static void main(String[] args){
        long ms=1;
        var budget=new CoatBudget();
        FurQuality q=null;
        for(int i=0;i<200;i++)q=budget.observe((ms+=19)*1_000_000L,true);
        if(q!=FurQuality.LOW)throw new AssertionError("Montée prématurée");
        for(int i=0;i<120;i++)q=budget.observe((ms+=19)*1_000_000L,true);
        if(q!=FurQuality.MEDIUM)throw new AssertionError("Détail absent");
        for(int i=0;i<90;i++)q=budget.observe((ms+=54)*1_000_000L,true);
        if(q!=FurQuality.LOW)throw new AssertionError("Délai prolongé");
        for(int i=0;i<490;i++)q=budget.observe((ms+=17)*1_000_000L,true);
        if(q!=FurQuality.LOW)throw new AssertionError("Oscillation");
        budget.automatic(false);
        for(int i=0;i<1800;i++)q=budget.observe((ms+=17)*1_000_000L,true);
        if(q!=FurQuality.LOW)throw new AssertionError("Économie ignorée");
        System.out.println("Pelage adaptatif · sélection, ralentissement, temporisation et choix manuel vérifiés");
    }
}
