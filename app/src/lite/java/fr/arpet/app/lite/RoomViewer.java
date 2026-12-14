package fr.arpet.app.lite;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.util.List;
import fr.arpet.app.R;
import static fr.arpet.app.Ui.*;

/** Independent projection of the saved map. Blank areas have no measured
 * surface. Never opens a camera, samples an image or writes to the archive. */
final class RoomViewer extends View {
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ScaleGestureDetector pinch;
    private List<RoomMemory.Dot> dots=java.util.Collections.emptyList();
    private double centreX,centreZ,reach=1.5,high=1,spin,tilt,zoom;
    private float x,y,panX,panY;
    private boolean dragging;
    private final float density;

    RoomViewer(Context c){
        super(c);density=c.getResources().getDisplayMetrics().density;
        setBackground(round(c,INK,18));setClipToOutline(true);
        pinch=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){
                zoom=Math.max(.5,Math.min(10,zoom*d.getScaleFactor()));invalidate();return true;
            }
        });
    }
    void reset(boolean overhead){
        zoom=1;panX=panY=0;spin=overhead?0:-.43;tilt=overhead?Math.PI/2:.68;invalidate();
    }
    void show(RoomMemory.Preview view){
        dots=view.dots();
        double left=1e6,right=-1e6,top=-1e6,bottom=1e6;high=.35;
        for(var d:dots){
            var p=d.point();
            left=Math.min(left,p.x());right=Math.max(right,p.x());bottom=Math.min(bottom,p.z());top=Math.max(top,p.z());
            high=Math.max(high,p.y());
        }
        centreX=.5*(left+right);centreZ=.5*(top+bottom);
        reach=dots.isEmpty()?1:Math.max(1.05,.55*Math.hypot(right-left,top-bottom));
        reset(false);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        pinch.onTouchEvent(e);
        int a=e.getActionMasked();
        if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){
            getParent().requestDisallowInterceptTouchEvent(false);dragging=false;
            if(a==MotionEvent.ACTION_UP)performClick();return true;
        }
        getParent().requestDisallowInterceptTouchEvent(true);
        float px=e.getX(),py=e.getY();
        if(e.getPointerCount()>1){px=(px+e.getX(1))*.5f;py=(py+e.getY(1))*.5f;}
        if(a==MotionEvent.ACTION_MOVE&&dragging){
            if(e.getPointerCount()>1){panX+=px-x;panY+=py-y;}
            else{
                spin+=(px-x)*.009/density;
                tilt=Math.max(.09,Math.min(Math.PI*.5,tilt+(py-y)*.008/density));
            }
            invalidate();
        }
        x=px;y=py;dragging=a!=MotionEvent.ACTION_POINTER_UP;
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        float w=getWidth(),h=getHeight(),cx=w/2+panX,cy=h/2+panY;
        double co=Math.cos(spin),si=Math.sin(spin),vertical=Math.cos(tilt),depth=Math.sin(tilt);
        float unit=(float)(zoom*Math.min(w/(2.22*reach),h/(2.26*reach*depth+1.18*high*vertical)));
        float base=cy+(float)(unit*high*vertical*.5);
        brush.setStrokeWidth(density);brush.setColor(0x244DC0A3);
        double r=Math.min(32,Math.ceil(reach));
        for(int i=-(int)r;i<=r;i++){
            c.drawLine(cx+(float)(unit*(co*i+si*r)),base+(float)(unit*depth*(si*i-co*r)),
                cx+(float)(unit*(co*i-si*r)),base+(float)(unit*depth*(si*i+co*r)),brush);
            c.drawLine(cx+(float)(unit*(-co*r-si*i)),base+(float)(unit*depth*(-si*r+co*i)),
                cx+(float)(unit*(co*r-si*i)),base+(float)(unit*depth*(si*r+co*i)),brush);
        }
        float size=Math.max(1.5f*density,Math.min(8*density,.062f*unit));
        // Ground first, then elevated returns. Never draw hulls across holes.
        for(int layer=0;layer<2;layer++)for(var dot:dots){
            var p=dot.point();boolean floor=Math.abs(p.y())<.074;
            if(floor!=(layer==0))continue;
            double dx=p.x()-centreX,dz=p.z()-centreZ;
            float u=cx+(float)(unit*(dx*co-dz*si)),v=base+(float)(unit*depth*(dz*co+dx*si));
            float up=v-(float)(unit*p.y()*vertical);
            if(u<-size||u>w+size||up<-size||up>h+size)continue;
            if(dot.disputed()){
                brush.setColor(0xF5FF9681);brush.setStrokeWidth(1.5f*density);
                c.drawLine(u-size,up-size,u+size,up+size,brush);c.drawLine(u+size,up-size,u-size,up+size,brush);continue;
            }
            boolean stable=dot.weight()>.19;
            if(!floor&&stable){
                brush.setColor(0x1BFFE5AD);brush.setStrokeWidth(density);c.drawLine(u,up,u,v,brush);
            }
            brush.setColor(!stable?0x9FA1B9B2:floor?0xE394EAC8:AMBER);
            float radius=stable?size:.72f*size;
            c.drawCircle(u,up,radius,brush);
        }
        brush.setStrokeWidth(1.6f*density);brush.setColor(LIGHT);
        float len=unit>.25*w?unit*.25f:unit;
        brush.setTextSize(12*density);brush.setTextAlign(Paint.Align.LEFT);
        if(len<w*.55){
            float a=16*density,b=h-16*density;c.drawLine(a,b,a+len,b,brush);
            c.drawLine(a,b-3*density,a,b+3*density,brush);c.drawLine(a+len,b-3*density,a+len,b+3*density,brush);
            c.drawText(len==unit?"1 m":"25 cm",a,b-7*density,brush);
        }
    }

    static void open(Context c,String name,List<RoomArchive.Zone> archived){
        var zones=new java.util.ArrayList<RoomArchive.Zone>();
        int frames=0,empty=0,stable=0;
        for(var z:archived){
            frames+=z.frames();stable+=z.map().stats().stable();
            if(z.map().dots().isEmpty())empty+=z.frames();
            else zones.add(z);
        }
        if(c instanceof android.app.Activity a&&(a.isFinishing()||a.isDestroyed()))return;
        Dialog d=new Dialog(c);d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        var scroll=new ScrollView(c);scroll.setBackground(round(c,PAPER,24));scroll.setClipToOutline(true);
        var column=column(c);pad(column,16,16);scroll.addView(column);
        var title=label(c,name,22,INK);emphasis(title);column.addView(title);
        if(frames>0){
            column.addView(label(c,frames+" vues archivées · "+stable+" repères consolidés",14,FOREST));
            if(empty>0)column.addView(label(c,empty+" vues conservées sans zone en relief.",13,MUTED));
        }
        if(zones.isEmpty()){
            gap(column,10);
            column.addView(label(c,"Les anciennes vues permettent de reconnaître ce lieu. Pour ajouter le relief, choisis-le dans Lite et déplace-toi en gardant les mêmes objets dans le cadre.",15,MUTED));
        }else{
            var summary=label(c,"",14,MUTED);column.addView(summary);gap(column,8);
            var view=new RoomViewer(c);column.addView(view,new LinearLayout.LayoutParams(-1,dp(c,275)));
            gap(column,8);var buttons=row(c);column.addView(buttons);
            var top=button(c,"Dessus",FOREST,FAINT,12);var reset=button(c,"3D",FOREST,FAINT,12);
            share(buttons,top,42,1);share(buttons,reset,42,1);
            top.setOnClickListener(v->view.reset(true));reset.setOnClickListener(v->view.reset(false));
            var stats=label(c,"",14,INK);
            int[] index={0};
            Runnable change=()->{
                var zone=zones.get(index[0]);var p=zone.map();view.show(p);
                var m=p.stats();long last=0;
                for(var s:p.dots())last=Math.max(last,s.seen());
                String age=last==0?"":android.text.format.DateUtils.getRelativeTimeSpanString(last,
                    System.currentTimeMillis(),android.text.format.DateUtils.MINUTE_IN_MILLIS).toString();
                String views=c.getResources().getQuantityString(R.plurals.map_views,zone.frames(),zone.frames());
                String detail=age.isEmpty()?views:c.getString(R.string.map_age,views,age);
                if(zone.sources()>1)detail+=" · "+zone.sources()+" zones superposées";
                summary.setText(c.getString(R.string.map_zone,index[0]+1,zones.size(),detail));
                int hint=m.cells()==0?R.string.map_need_depth:
                    m.sectors()<8?R.string.map_need_angles:R.string.map_need_edges;
                stats.setText(c.getString(R.string.map_stats,m.stable(),m.cells(),m.sectors(),m.disputed(),
                    zone.parts().description(),c.getString(hint)));
                view.setContentDescription(c.getString(R.string.map_description,summary.getText(),stats.getText()));
            };
            if(zones.size()>1){
                var next=button(c,"Zone suivante",LIGHT,FOREST,12);share(buttons,next,42,1.8f);fit(next,11,14);
                next.setOnClickListener(v->{index[0]=(index[0]+1)%zones.size();change.run();});
            }
            gap(column,9);column.addView(label(c,"Glisse pour tourner. À deux doigts, zoome ou déplace la carte.",13,MUTED));
            gap(column,6);column.addView(label(c,"Vert · sol     Doré · relief     Gris · incertain\nCroix · ancien emplacement contredit",13,FOREST));
            gap(column,10);column.addView(stats);
            if(zones.size()>1)column.addView(label(c,"Les zones sans raccord vérifié restent séparées.",13,MUTED));
            change.run();
        }
        gap(column,14);
        var close=button(c,"Fermer",LIGHT,FOREST,14);column.addView(close,new LinearLayout.LayoutParams(-1,dp(c,48)));
        close.setOnClickListener(v->d.dismiss());d.setContentView(scroll);
        var window=d.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(new ColorDrawable(0));
            window.setLayout(Math.min(dp(c,480),c.getResources().getDisplayMetrics().widthPixels-dp(c,28)),-2);
        }
        d.show();
    }
}
