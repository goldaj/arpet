package fr.arpet.app;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.view.MotionEvent;
import java.util.function.Consumer;

/** A touch may have screen coordinates. An accessibility or keyboard
 * activation must have a meaningful alternative without coordinates. */
@android.annotation.SuppressLint("ViewConstructor") // Created in code only, with both activation handlers.
public final class SceneSurface extends GLSurfaceView {
    private final Consumer<MotionEvent> pointer;
    private final Runnable activation;
    private MotionEvent released;
    public SceneSurface(Context context,Consumer<MotionEvent> pointer,Runnable activation){
        super(context);
        this.pointer=pointer;this.activation=activation;
        setClickable(true);setFocusable(true);
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        if(!isEnabled())return false;
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_UP){
            released=event;
            try{return performClick();}
            finally{released=null;}
        }
        pointer.accept(event);
        return true;
    }
    @Override public boolean performClick(){
        super.performClick();
        if(released!=null)pointer.accept(released);
        else activation.run();
        return true;
    }
}
