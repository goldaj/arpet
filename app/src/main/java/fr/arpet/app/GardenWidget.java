package fr.arpet.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Optional launcher widget. Updates are scheduled by the launcher.
 * No alarm, camera, network, location or background process. */
public final class GardenWidget extends AppWidgetProvider {
    static void refresh(Context context){
        AppWidgetManager manager=AppWidgetManager.getInstance(context);
        if(manager==null)return;
        try{
            int[] ids=manager.getAppWidgetIds(new ComponentName(context,GardenWidget.class));
            if(ids.length!=0)update(context,manager,ids);
        }catch(IllegalStateException|SecurityException ignored){
            // A restricted profile or launcher can suspend widget access.
        }
    }
    @Override public void onUpdate(Context context,AppWidgetManager manager,int[] ids){
        if(ids!=null&&ids.length>0)update(context,manager,ids);
    }
    private static void update(Context context,AppWidgetManager manager,int[] ids){
        manager.updateAppWidget(ids,card(context));
    }
    static RemoteViews card(Context context){
        var garden=GardenStore.visit(context);
        var pet=BondStore.load(context);
        var scene=GardenStore.inScene();
        RemoteViews card=new RemoteViews(context.getPackageName(),R.layout.garden_widget);
        card.setTextViewText(R.id.garden_name,pet.name());
        card.setTextViewText(R.id.garden_action,scene?"Avec toi":garden.current(GardenStore.hour(),pet).now);
        card.setTextViewText(R.id.garden_level,garden.label());
        var home=new Intent(context,DashboardActivity.class).setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        card.setOnClickPendingIntent(R.id.garden_card,PendingIntent.getActivity(context,9,home,
            PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        return card;
    }
}
