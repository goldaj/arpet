package fr.arpet.app.lite;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Indication discrète de cadrage. La vue laisse passer les touchers destinés
 * au placement et ne modifie ni le compagnon ni la caméra. */
// Created only by LiteActivity with its three existing panels, never inflated.
@android.annotation.SuppressLint("ViewConstructor")
final class LiteDirectionView extends View {
    private final View top, bottom, map;
    private final float unit;
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path chevron = new Path();
    private volatile LiteDirection.Bearing bearing;
    private volatile int tilt;
    private static final LiteDirection.Bearing DOWN=new LiteDirection.Bearing(0,1,false);
    private static final LiteDirection.Bearing UP=new LiteDirection.Bearing(0,-1,false);
    private volatile boolean aiming;
    void aim(boolean on){
        if(aiming==on)return;
        aiming=on;postInvalidateOnAnimation();
    }
    private void finder(Canvas canvas){
        float x=getWidth()*.5f,y=getHeight()*.5f;
        float w=getWidth()*.20f,h=getHeight()*.17f;
        int save=canvas.save();
        canvas.translate(x,y);
        pen.setStyle(Paint.Style.STROKE);
        for(int pass=0;pass<2;pass++){
            pen.setColor(pass==0?0xAC102621:0xFFF0FFF8);
            pen.setStrokeWidth(unit*(pass==0?5:2.5f));
            for(int i=-1;i<=1;i+=2)for(int j=-1;j<=1;j+=2){
                canvas.drawLine(i*w,j*h,i*(w-14*unit),j*h,pen);
                canvas.drawLine(i*w,j*h,i*w,j*(h-14*unit),pen);
            }
            canvas.drawCircle(0,0,4.5f*unit,pen);
        }
        canvas.restoreToCount(save);
    }


    LiteDirectionView(View top, View bottom, View map) {
        super(top.getContext());
        this.top = top;
        this.bottom = bottom;
        this.map = map;
        unit = getResources().getDisplayMetrics().density;
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);
        chevron.moveTo(-3,-7);
        chevron.lineTo(4,0);
        chevron.lineTo(-3,7);
        OnLayoutChangeListener listener = (v, l, t, r, b, ol, ot, or, ob) -> invalidate();
        top.addOnLayoutChangeListener(listener);
        bottom.addOnLayoutChangeListener(listener);
        map.addOnLayoutChangeListener(listener);
    }

    // Appelé par le fil GL. Aucune lecture des contrôles sur ce fil.
    void update(LiteDirection.Bearing next,int hint) {
        if(tilt!=hint){tilt=hint;postInvalidateOnAnimation();}
        var old = bearing;
        if (next == old || (old != null && next != null && old.behind() == next.behind()
                && Math.abs(old.dx()-next.dx()) + Math.abs(old.dy()-next.dy()) < .006f)) return;
        bearing = next;
        postInvalidateOnAnimation();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if(aiming){finder(canvas);return;}
        int hint=tilt;
        var direction = hint==0?bearing:hint>0?DOWN:UP;
        if (direction == null) return;
        var spot = LiteDirection.place(direction, getWidth(), top.getBottom()-getTop(),
            bottom.getVisibility()==GONE?getHeight():bottom.getTop()-getTop(), 24*unit, map.getLeft()-getLeft()+map.getWidth()*.5f,
            map.getTop()-getTop()+map.getHeight()*.5f, map.getVisibility() == VISIBLE ? map.getWidth()*.5f : 0);
        if (spot == null) return;
        int save = canvas.save();
        canvas.translate(spot.x(), spot.y());
        canvas.scale(unit, unit);
        pen.setStyle(Paint.Style.FILL);
        pen.setColor(0xE70C1D25);
        canvas.drawCircle(0,0,17,pen);
        pen.setStyle(Paint.Style.STROKE);
        pen.setColor(hint==0?0xBFFFCF5A:0xBF80D6C1);
        pen.setStrokeWidth(1);
        canvas.drawCircle(0,0,16.5f,pen);
        canvas.rotate((float)Math.toDegrees(Math.atan2(direction.dy(), direction.dx())));
        pen.setColor(hint==0?0xFFFFCF5A:0xFF80D6C1);
        pen.setStrokeWidth(3.2f);
        if (direction.behind()) {
            canvas.translate(-4,0);
            canvas.drawPath(chevron,pen);
            canvas.translate(8,0);
        }
        canvas.drawPath(chevron,pen);
        canvas.restoreToCount(save);
    }
}
