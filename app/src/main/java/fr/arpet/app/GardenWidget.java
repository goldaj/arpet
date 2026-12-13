package fr.arpet.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.widget.RemoteViews;
import fr.arpet.core.Garden;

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
        int hour=GardenStore.hour();
        var current=garden.current(hour,pet);
        card.setImageViewBitmap(R.id.garden_portrait,portrait(context,scene?Garden.Activity.OBSERVE:current,
            hour,garden.flowers()));
        card.setTextViewText(R.id.garden_name,pet.name());
        card.setTextViewText(R.id.garden_action,scene?"Avec toi":current.now);
        card.setTextViewText(R.id.garden_level,garden.label());
        var home=new Intent(context,DashboardActivity.class).setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        card.setOnClickPendingIntent(R.id.garden_card,PendingIntent.getActivity(context,9,home,
            PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        return card;
    }

    // The launcher receives just this small, static illustration. Its sky,
    // growth and stance change only on normal widget refreshes.
    static Bitmap portrait(Context context,Garden.Activity action,int hour,int flowers){
        boolean night=hour<6||hour>=21;
        boolean nap=action==Garden.Activity.DREAM||action==Garden.Activity.REST;
        var image=Bitmap.createBitmap(160,160,Bitmap.Config.ARGB_8888);
        var canvas=new Canvas(image);
        var paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(0,0,0,122,night?0xFF46477D:0xFF82DDCB,
            night?0xFF87AECA:0xFFFFF1C0,Shader.TileMode.CLAMP));
        canvas.drawCircle(80,80,79,paint);
        paint.setShader(null);
        var path=new Path();path.addCircle(80,80,78,Path.Direction.CW);
        canvas.clipPath(path);
        paint.setColor(0xFFFFF4CD);canvas.drawCircle(112,38,16,paint);
        if(night){
            paint.setColor(0xFF5F6F9C);canvas.drawCircle(119,32,14,paint);
        }
        paint.setColor(night?0xFF3D7978:0xFF57A38B);
        canvas.drawOval(-40,88,174,197,paint);
        paint.setColor(night?0xFF265F5D:0xFF328369);
        canvas.drawOval(50,101,200,189,paint);
        int save=canvas.save();
        canvas.translate(80,nap?96:action==Garden.Activity.RUN?72:83);
        canvas.rotate(nap?-12:action==Garden.Activity.RUN?9:0);
        canvas.scale(1,nap?.80f:1);
        var emblem=context.getDrawable(R.drawable.pet_emblem);
        if(emblem!=null){emblem.setBounds(-112,-112,112,112);emblem.draw(canvas);}
        canvas.restoreToCount(save);
        for(int i=0;i<Math.min(8,flowers);i++){
            float x=26+(i*41)%108,y=136-((x-80)*(x-80))/100+5*(i%2);
            paint.setColor(0xFFFFF7DA);
            canvas.drawCircle(x,y,4.2f,paint);
            paint.setColor(0xFFD98B2D);canvas.drawCircle(x,y,2,paint);
        }
        if(night||action==Garden.Activity.FIREFLIES){
            paint.setColor(0xFFFFF6A5);
            for(int i=0;i<7;i++)canvas.drawCircle(20+i*20,24+(i*59)%98,2.4f,paint);
        }
        return image;
    }
}
