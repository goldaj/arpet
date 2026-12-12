package fr.arpet.app;

import android.content.Context;
import android.content.SharedPreferences;
import fr.arpet.core.Bond;

/** Shared by the menu and the live scene. Only a local nickname and two
 * counters. Never include a profile or the nickname in diagnostics. */
public final class BondStore {
    private BondStore(){}
    private static SharedPreferences file(Context context){
        return context.getSharedPreferences("companion",Context.MODE_PRIVATE);
    }
    public static synchronized Bond load(Context context){
        var file=file(context);
        return new Bond(file.getString("name",Bond.DEFAULT_NAME),file.getInt("cuddles",0),file.getInt("games",0));
    }
    public static synchronized Bond rename(Context context,String name){
        var next=load(context).rename(name);
        file(context).edit().putString("name",next.name()).apply();
        return next;
    }
    public static synchronized Bond add(Context context,Bond.Reward reward){
        var next=load(context).add(reward);
        file(context).edit().putInt("cuddles",next.cuddles()).putInt("games",next.games()).apply();
        return next;
    }
}
