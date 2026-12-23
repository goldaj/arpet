package fr.arpet.app.lite;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.List;
import java.util.function.Consumer;
import static fr.arpet.app.Ui.*;

/** A fitting aid for disconnected measurements of a single room. The
 * preview is deliberately separate from the model until the user accepts.
 * A floor rotation and translation preserve heights and measured scale. */
@android.annotation.SuppressLint("ViewConstructor") // Created with an immutable plan, never inflated.
final class RoomPlacement extends View {
    private static final int MINT=0xFF85E3C0,ORANGE=0xFFFFB645;
    private static final class Bounds {
        double left=Double.MAX_VALUE,top=left,right=-left,bottom=right;
        void add(V p){
            left=Math.min(left,p.x());right=Math.max(right,p.x());
            top=Math.min(top,p.z());bottom=Math.max(bottom,p.z());
        }
        Bounds(RoomMemory.Preview map,List<RoomEdge> edges){
            for(var p:map.dots())add(p.point());
            for(var edge:edges){add(edge.a());add(edge.b());}
        }
        double x(){return (left+right)*.5;}
        double z(){return (top+bottom)*.5;}
    }
    private final RoomAtlas.Plan plan;
    private final RoomAtlas.Draft draft;
    private final Bounds base,loose;
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private final Button save;
    private double angle,dx,dz,panX,panZ,zoom=1;
    private double lastX,lastY,span,twist;
    private int fingers;
    private double startX,startY;
    private boolean tap;

    static Dialog open(Context c,RoomAtlas.Plan plan,Consumer<Rigid> accept){
        var dialog=new Dialog(c,android.R.style.Theme_Material_Light_NoActionBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        var page=column(c);page.setFitsSystemWindows(true);page.setBackgroundColor(PAPER);
        var root=column(c);pad(root,12,10);page.addView(root,new LinearLayout.LayoutParams(-1,-1));
        var title=label(c,"Situer des mesures",21,INK);emphasis(title);root.addView(title);gap(root,8);
        var actions=row(c);
        choice(actions,"Annuler",dialog::dismiss);
        var save=button(c,"Valider",LIGHT,FOREST,12);fit(save,12,15);
        gap(actions,6);share(actions,save,46,1);save.setEnabled(false);
        var editor=new RoomPlacement(c,plan,save);
        save.setOnClickListener(v->{var fit=editor.placement();dialog.dismiss();accept.accept(fit);});
        var tools=column(c);
        var screen=c.getResources().getDisplayMetrics();
        if(screen.widthPixels>screen.heightPixels&&screen.widthPixels>dp(c,550)){
            var line=row(c);root.addView(line,new LinearLayout.LayoutParams(-1,0,1));
            line.addView(editor,new LinearLayout.LayoutParams(0,-1,1));gap(line,10);
            var scroll=new ScrollView(c);scroll.addView(tools);line.addView(scroll,new LinearLayout.LayoutParams(dp(c,260),-1));
        }else{
            root.addView(editor,new LinearLayout.LayoutParams(-1,0,1));gap(root,8);root.addView(tools);
        }
        tools.addView(label(c,"Touche le plan pour placer les points orange. Glisse pour ajuster. À deux doigts, tourne et zoome.",14,INK));
        gap(tools,6);
        var rotate=row(c);tools.addView(rotate);
        choice(rotate,"−5°",()->editor.rotate(-5));
        choice(rotate,"Recentrer",editor::reset);
        choice(rotate,"+5°",()->editor.rotate(5));
        gap(tools,8);
        tools.addView(label(c,"Seul le plan sera modifié. Tu pourras annuler dans Détails.",13,MUTED));
        gap(tools,8);tools.addView(actions);
        dialog.setContentView(page);var window=dialog.getWindow();
        if(window!=null)window.setLayout(-1,-1);
        dialog.show();return dialog;
    }
    private static void choice(LinearLayout line,String title,Runnable run){
        var c=line.getContext();if(line.getChildCount()>0)gap(line,6);
        var b=button(c,title,FOREST,FAINT,12);fit(b,11,15);b.setOnClickListener(v->run.run());
        share(line,b,46,1);
    }
    private RoomPlacement(Context c,RoomAtlas.Plan plan,Button save){
        super(c);this.plan=plan;draft=plan.draft();this.save=save;
        base=new Bounds(plan.map(),plan.edges());loose=new Bounds(draft.map(),draft.edges());
        d=getResources().getDisplayMetrics().density;
        setBackground(round(c,0xFF112E2D,18));setClipToOutline(true);
        setClickable(true);setFocusable(true);
        setContentDescription("Vue du dessus. Touche pour centrer le relevé. Un doigt déplace le relevé orange, deux doigts le tournent et agrandissent le plan.");
    }
    private void reset(){dx=dz=panX=panZ=angle=0;zoom=1;save.setEnabled(false);invalidate();}
    private void rotate(int degrees){angle+=Math.toRadians(degrees);save.setEnabled(true);invalidate();}
    private Rigid placement(){
        double co=Math.cos(angle),si=Math.sin(angle);
        return new Rigid(co,si,base.x()+dx-co*loose.x()+si*loose.z(),base.z()+dz-si*loose.x()-co*loose.z());
    }
    private double scale(){
        double w=Math.max(base.right-base.left,loose.right-loose.left)+.7;
        double h=Math.max(base.bottom-base.top,loose.bottom-loose.top)+.7;
        return Math.max(.1,zoom*Math.min(getWidth()/w,(getHeight()-56*d)/h));
    }
    @Override public boolean performClick(){
        super.performClick();
        dx=panX;dz=panZ;
        if(tap){dx+=(startX-getWidth()*.5)/scale();dz+=(startY-getHeight()*.5)/scale();}
        save.setEnabled(true);invalidate();return true;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            startX=e.getX();startY=e.getY();tap=true;
        }else if(e.getPointerCount()>1||Math.hypot(e.getX()-startX,e.getY()-startY)>5*d)tap=false;
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_UP){
            if(action==MotionEvent.ACTION_UP&&tap)performClick();
            fingers=0;tap=false;return true;
        }
        int n=Math.min(2,e.getPointerCount());double x=e.getX(),y=e.getY(),distance=0,turn=0;
        if(n==2){
            double vx=e.getX(1)-x,vy=e.getY(1)-y;
            distance=Math.hypot(vx,vy);turn=Math.atan2(vy,vx);
            x+=vx*.5;y+=vy*.5;
        }
        if(action==MotionEvent.ACTION_MOVE&&n==fingers){
            double step=scale();
            if(n==1){
                if(tap)return true;
                dx+=(x-lastX)/step;dz+=(y-lastY)/step;
                if(x!=lastX||y!=lastY)save.setEnabled(true);
            }else if(span>8*d&&distance>8*d){
                zoom=Math.max(.35,Math.min(7,zoom*distance/span));
                panX+=(lastX-getWidth()*.5)/step-(x-getWidth()*.5)/scale();
                panZ+=(lastY-getHeight()*.5)/step-(y-getHeight()*.5)/scale();
                angle+=turn-twist;
                if(Math.abs(angle)>.0001)save.setEnabled(true);
            }
            invalidate();
        }
        fingers=n;lastX=x;lastY=y;span=distance;twist=turn;
        return true;
    }
    private void draw(Canvas c,RoomMemory.Preview map,List<RoomEdge> edges,int color,float step){
        brush.setColor(color);brush.setStrokeCap(Paint.Cap.ROUND);
        for(var p:map.dots()){
            var point=p.point();boolean floor=point.y()<.105;
            brush.setAlpha(floor?92:208);
            c.drawCircle((float)point.x(),(float)point.z(),(floor?2:3)*d/step,brush);
        }
        brush.setAlpha(255);brush.setStrokeWidth(2*d/step);
        for(var line:edges)c.drawLine((float)line.a().x(),(float)line.a().z(),(float)line.b().x(),(float)line.b().z(),brush);
    }
    @Override protected void onDraw(Canvas c){
        float step=(float)scale(),x=getWidth()*.5f-(float)(base.x()+panX)*step,y=getHeight()*.5f-(float)(base.z()+panZ)*step;
        brush.setColor(0x2FFFFFFF);brush.setStrokeWidth(d);
        float spacing=step;int unit=1;
        while(spacing<26*d){unit*=2;spacing*=2;}
        for(float u=x%spacing;u<getWidth();u+=spacing)c.drawLine(u,0,u,getHeight(),brush);
        for(float v=y%spacing;v<getHeight();v+=spacing)c.drawLine(0,v,getWidth(),v,brush);
        c.save();c.translate(x,y);c.scale(step,step);
        draw(c,plan.map(),plan.edges(),MINT,step);
        var t=placement();c.translate((float)t.dx(),(float)t.dz());c.rotate((float)Math.toDegrees(angle));
        draw(c,draft.map(),draft.edges(),ORANGE,step);c.restore();
        brush.setColor(0xDC112E2D);c.drawRect(0,0,getWidth(),33*d,brush);
        brush.setColor(MINT);brush.setTextSize(13*d);brush.setTextAlign(Paint.Align.LEFT);
        c.drawText("●  Pièce",12*d,22*d,brush);brush.setColor(ORANGE);
        c.drawText("●  À situer",91*d,22*d,brush);
        brush.setColor(LIGHT);brush.setTextAlign(Paint.Align.RIGHT);
        c.drawText("Maille "+unit+" m",getWidth()-12*d,22*d,brush);
    }
}
