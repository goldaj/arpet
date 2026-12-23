package fr.arpet.app;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.test.platform.app.InstrumentationRegistry;
import fr.arpet.core.Garden;
import org.junit.Test;
import static org.junit.Assert.*;

public final class GardenWidgetTest {
    @Test public void visibleGardenChanges(){
        var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        var day=GardenWidget.portrait(context,Garden.Activity.OBSERVE,13,0);
        assertTrue(day.getAllocationByteCount()<=102400);
        assertFalse(day.sameAs(GardenWidget.portrait(context,Garden.Activity.OBSERVE,23,0)));
        assertFalse(day.sameAs(GardenWidget.portrait(context,Garden.Activity.OBSERVE,13,5)));
        assertFalse(day.sameAs(GardenWidget.portrait(context,Garden.Activity.REST,13,0)));
    }

    @Test public void awayAndReturn(){
        var instance=InstrumentationRegistry.getInstrumentation();
        var context=new ContextWrapper(instance.getTargetContext()){
            @Override public SharedPreferences getSharedPreferences(String name,int flags){
                return super.getSharedPreferences("widget-qa-"+name,flags);
            }
        };
        var data=context.getSharedPreferences("garden",Context.MODE_PRIVATE);
        var pet=context.getSharedPreferences("companion",Context.MODE_PRIVATE);
        try{
            data.edit().clear().putLong("wall",System.currentTimeMillis()-8*Garden.INTERVAL)
                .putInt("boot",-2).apply();
            pet.edit().clear().putString("name","Miel").apply();
            var card=GardenWidget.card(context);
            var after=GardenStore.visit(context);
            assertEquals(8,after.moments());
            assertNotNull(after.latest(3));
            View[] shown={null};
            instance.runOnMainSync(()->shown[0]=card.apply(context,new FrameLayout(context)));
            var view=shown[0];
            assertNotNull(view);
            TextView name=view.findViewById(R.id.garden_name);
            TextView action=view.findViewById(R.id.garden_action);
            TextView level=view.findViewById(R.id.garden_level);
            assertEquals("Miel",name.getText().toString());
            assertTrue(action.getText().length()>5);
            assertEquals(after.label(),level.getText().toString());
            assertTrue(view.findViewById(R.id.garden_card).isClickable());
            assertEquals(after.moments(),GardenStore.visit(context).moments());
        }finally{
            data.edit().clear().apply();
            pet.edit().clear().apply();
        }
    }
}
