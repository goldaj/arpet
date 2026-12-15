package fr.arpet.app.lite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import java.util.Arrays;
import java.util.function.Consumer;
import fr.arpet.app.lite.SceneTriangulation.V;
import static fr.arpet.app.Ui.*;

/** A local orthographic viewport. The mesh and the missing surface overlay
 * are presentation data. Gestures change only this inspection camera. */
final class RoomPlanView extends View {
    enum Layer { RELIEF, POINTS, COVERAGE }
    private static final int SKY=0xFF8DDDE6,CORAL=0xFFFF9985;
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final GestureDetector taps;
    private final RoomOrbit orbit=new RoomOrbit();
    private final float d;
    private final Consumer<String> detail;
    private RoomRelief.Model model;
    private Layer mode=Layer.RELIEF;
    private float[] x,y,depth;
    private long[] order;
    private boolean[] connected;
    private float lastX,lastY;
    private double span;
    private int fingers;
    private RoomRelief.Tile selected;
    private int target=-1;
    private RoomMarkers labels;

    RoomPlanView(Context c,Consumer<String> detail){
        super(c);this.detail=detail;d=getResources().getDisplayMetrics().density;
        setBackground(round(c,0xFF112E2D,18));setClipToOutline(true);setClickable(true);
        taps=new GestureDetector(c,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onDoubleTap(MotionEvent e){
                orbit.move(e.getX(),e.getY(),getWidth()*.5,getHeight()*.5,1.9);invalidate();return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e){
                select(e.getX(),e.getY());return performClick();
            }
        });
    }
    void show(RoomRelief.Model m){
        model=m;target=-1;selected=null;
        if(m!=null){
            labels=new RoomMarkers(m.targets().size());
            int n=m.points().size();
            x=new float[n];y=new float[n];depth=new float[n];order=new long[n+m.faces().size()+m.edges().size()];
            connected=new boolean[n];
            for(var f:m.faces())connected[f.a()]=connected[f.b()]=connected[f.c()]=true;
            orbit.reset(m,false);
        }
        invalidate();
    }
    void mode(Layer layer){mode=layer;target=-1;selected=null;invalidate();}
    void reset(boolean overhead){
        if(model==null)return;
        orbit.reset(model,overhead);selected=null;target=-1;invalidate();
    }
    void zoom(double ratio){
        double u=getWidth()*.5,v=getHeight()*.5;
        orbit.move(u,v,u,v,ratio);invalidate();
    }
    void next(){
        if(model==null||model.targets().isEmpty())return;
        target=(target+1)%model.targets().size();
        choose(model.targets().get(target),true);
    }
    private void choose(RoomRelief.Tile t,boolean focus){
        selected=t;if(focus)orbit.focus(t.point());
        int index=model.targets().indexOf(t);
        if(index>=0)target=index;
        String where=index>=0?"Repère "+(index+1)+" · ":"";
        long cm=Math.round(t.point().y()*100);
        where+=Math.abs(cm)<12?"Près du sol · ":"Vers "+cm+" cm · ";
        detail.accept(where+switch(t.need()){
            case CHANGE->"Changement possible. Revois l’ancien emplacement sous deux angles.";
            case HOLE->"Ici, aucune mesure. Vérifie s’il y a un passage ou une surface.";
            case ANGLE->"Un seul angle. Décale-toi sur le côté en gardant ce point visible.";
            case DENSITY->"Peu de relief confirmé. Approche lentement et conserve du sol dans le cadre.";
            case OK->"Points consolidés · "+t.firm()+". Revois aussi les faces cachées.";
        });
        invalidate();
    }
    private void select(float px,float py){
        if(model==null)return;
        if(mode==Layer.RELIEF)for(int i=0;i<shown;i++)if(boxes[i].contains(px,py)){
            var part=names[i];
            detail.accept(part.text()+" · "+part.measured()+" points consolidés. Le nom éventuel reste une hypothèse.");
            selected=new RoomRelief.Tile(part.point(),RoomRelief.Need.OK,part.measured(),part.measured(),0);
            invalidate();return;
        }
        if(mode==Layer.COVERAGE){
            int badge=labels.pick(px,py,d);
            if(badge>=0){choose(model.targets().get(badge),false);return;}
            RoomRelief.Tile best=null;float score=d*28;
            for(var tile:model.tiles()){
                var p=tile.point();float r=(float)Math.hypot(px-orbit.u(p),py-orbit.v(p));
                if(r<score){score=r;best=tile;}
            }
            if(best!=null)choose(best,false);
        }else{
            int n=-1;double best=22*d;
            for(int i=0;i<model.points().size();i++){
                var p=model.points().get(i).point();
                double r=Math.hypot(px-orbit.u(p),py-orbit.v(p));
                if(r<best){n=i;best=r;}
            }
            RoomEdge selectedEdge=null;double where=0;
            if(mode==Layer.RELIEF)for(var edge:model.edges()){
                var a=edge.a();var b=edge.b();
                double u=orbit.u(a),v=orbit.v(a),dx=orbit.u(b)-u,dy=orbit.v(b)-v;
                double t=Math.min(1,Math.max(0,((px-u)*dx+(py-v)*dy)/Math.max(.001,dx*dx+dy*dy)));
                double score=Math.hypot(u+dx*t-px,v+dy*t-py);
                if(score<best&&score<12*d){selectedEdge=edge;where=t;best=score;}
            }
            if(selectedEdge!=null){
                var delta=selectedEdge.b().minus(selectedEdge.a());
                var p=selectedEdge.a().plus(delta.times(where));
                detail.accept("Arête mesurée · longueur "+Math.round(delta.norm()*100)+" cm · point à "+
                    Math.round(p.y()*100)+" cm du sol");
                selected=new RoomRelief.Tile(p,RoomRelief.Need.OK,0,0,0);invalidate();
            }else if(n>=0){
                var dot=model.points().get(n);
                var p=dot.point();
                String state=dot.detail()?"Mesure fine de la visite":dot.replayed()?"Repère recoupé sur trois vues":
                    dot.later()?"Mesure vérifiée après passage":dot.reconstructed()?"Reconstitué sur deux vues":
                    dot.disputed()?"Position contredite":dot.weight()>0?"Point consolidé":"Point à confirmer";
                String age=dot.seen()>0?" · "+android.text.format.DateUtils.getRelativeTimeSpanString(
                    dot.seen(),System.currentTimeMillis(),android.text.format.DateUtils.MINUTE_IN_MILLIS):"";
                detail.accept(state+" · "+Math.round(p.y()*100)+" cm du sol · "+dot.directions()+
                    (dot.directions()>1?" angles":" angle")+age);
                selected=new RoomRelief.Tile(p,RoomRelief.Need.OK,1,1,0);invalidate();
            }
        }
    }
    @Override public boolean performClick(){super.performClick();return true;}
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){orbit.size(w,h);}
    @Override public boolean onTouchEvent(MotionEvent event){
        taps.onTouchEvent(event);
        int action=event.getActionMasked();
        boolean finish=action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL;
        if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(!finish);
        if(finish||action==MotionEvent.ACTION_POINTER_UP){fingers=0;span=0;return true;}
        float px=event.getX(),py=event.getY();
        int n=event.getPointerCount();double distance=0;
        if(n==2){
            distance=Math.hypot(px-event.getX(1),py-event.getY(1));
            px=(px+event.getX(1))*.5f;py=(py+event.getY(1))*.5f;
        }
        if(action==MotionEvent.ACTION_MOVE&&n==fingers){
            if(n==1)orbit.turn((px-lastX)*.011/d,(py-lastY)*.0085/d);
            if(n==2)orbit.move(lastX,lastY,px,py,span>=12*d&&distance>=12*d?distance/span:1);
            invalidate();
        }
        fingers=n;span=distance;lastX=px;lastY=py;return true;
    }
    private void grid(Canvas canvas){
        var c=model.centre();
        double step=orbit.unit()*.5<20*d?1:orbit.unit()*.5>100*d?.25:.5;
        int n=(int)Math.min(54,Math.ceil(model.radius()/step)+1);
        double cx=Math.rint(c.x()/step)*step,cz=Math.rint(c.z()/step)*step,r=n*step;
        brush.setStrokeWidth(.65f*d);
        for(int i=-n;i<=n;i++){
            double a=cx+i*step,b=cz+i*step;
            brush.setColor(Math.abs(a-Math.rint(a))<.001?0x352AC2AF:0x182AC2AF);
            line(canvas,a,cz-r,a,cz+r);
            brush.setColor(Math.abs(b-Math.rint(b))<.001?0x352AC2AF:0x182AC2AF);
            line(canvas,cx-r,b,cx+r,b);
        }
    }
    private void line(Canvas canvas,double a,double b,double c,double e){
        canvas.drawLine(orbit.x(a,b),orbit.y(a,0,b),orbit.x(c,e),orbit.y(c,0,e),brush);
    }
    private static int mark(RoomRelief.Need n){
        return switch(n){case CHANGE->CORAL;case HOLE->LIGHT;case OK->GREEN;default->AMBER;};
    }
    private void markers(Canvas canvas){
        var targets=model.targets();
        labels.place(targets,orbit,getWidth(),getHeight(),d);
        brush.setStrokeWidth(1.45f*d);brush.setStyle(Paint.Style.FILL);
        for(int i=0;i<targets.size();i++){
            if(Float.isNaN(labels.x(i)))continue;
            var t=targets.get(i);var p=t.point();brush.setColor(mark(t.need()));
            canvas.drawLine(orbit.u(p),orbit.v(p),labels.x(i),labels.y(i),brush);
        }
        brush.setTextAlign(Paint.Align.CENTER);brush.setTextSize(12*d);
        for(int i=0;i<targets.size();i++){
            float a=labels.x(i),b=labels.y(i);if(Float.isNaN(a))continue;
            var t=targets.get(i);
            brush.setColor(INK);canvas.drawCircle(a,b,11.7f*d,brush);
            brush.setColor(mark(t.need()));canvas.drawCircle(a,b,10.7f*d,brush);
            brush.setColor(INK);canvas.drawText(""+(i+1),a,b+4*d,brush);
        }
    }
    private void highlight(Canvas canvas){
        var p=selected.point();float u=orbit.u(p),v=orbit.v(p);
        brush.setColor(mark(selected.need()));brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(1.7f*d);
        canvas.drawCircle(u,v,10*d,brush);brush.setStyle(Paint.Style.FILL);
    }
    private void tiles(Canvas canvas){
        double r=RoomRelief.STEP*.43;
        for(var t:model.tiles()){
            var p=t.point();float u=orbit.u(p),v=orbit.v(p);
            if(u<-r*orbit.unit()||u>getWidth()+r*orbit.unit()||v<-r*orbit.unit()||v>getHeight()+r*orbit.unit())continue;
            int color=mark(t.need());brush.setColor(color);
            double a=p.x()-r,b=p.x()+r,c=p.z()-r,e=p.z()+r,h=p.y();
            path.rewind();path.moveTo(orbit.x(a,c),orbit.y(a,h,c));path.lineTo(orbit.x(b,c),orbit.y(b,h,c));
            path.lineTo(orbit.x(b,e),orbit.y(b,h,e));path.lineTo(orbit.x(a,e),orbit.y(a,h,e));path.close();
            if(t.need()==RoomRelief.Need.HOLE){
                brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(1.3f*d);
                canvas.drawPath(path,brush);brush.setStyle(Paint.Style.FILL);
                canvas.drawCircle(u,v,1.8f*d,brush);
            }else{
                brush.setAlpha(t.need()==RoomRelief.Need.OK?54:81);canvas.drawPath(path,brush);
                brush.setColor(color);
                if(t.need()==RoomRelief.Need.CHANGE)cross(canvas,u,v,5*d);
                else canvas.drawCircle(u,v,2.4f*d,brush);
            }
        }
        markers(canvas);
    }
    private void cross(Canvas c,float u,float v,float r){
        brush.setStrokeWidth(1.6f*d);c.drawLine(u-r,v-r,u+r,v+r,brush);c.drawLine(u-r,v+r,u+r,v-r,brush);
    }
    private void triangle(Canvas c,RoomRelief.Face f){
        int a=f.a(),b=f.b(),q=f.c();
        path.rewind();path.moveTo(x[a],y[a]);path.lineTo(x[b],y[b]);path.lineTo(x[q],y[q]);path.close();
        // Shade each patch once. Bright outlines on thousands of tiny
        // triangles hide shape, particularly on a small screen.
        int color=f.ground()?0x74DABB:f.vertical()?0x83CFE1:0xFFCE78;
        float light=.66f+.34f*f.light();
        brush.setARGB(f.firm()?241:133,(int)((color>>16)*light),
            (int)((color>>8&255)*light),(int)((color&255)*light));
        c.drawPath(path,brush);
        if(orbit.unit()>210*d&&f.firm()){
            brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(.48f*d);brush.setAlpha(96);
            c.drawPath(path,brush);brush.setStyle(Paint.Style.FILL);
        }
    }
    private void underside(Canvas c){
        // A faint plan projection reads as depth without constructing
        // a hull. Only draw beneath supported horizontal patches.
        brush.setColor(0x39000000);path.rewind();
        for(var f:model.faces())if(!f.ground()&&!f.vertical()&&f.firm()){
            V p=model.points().get(f.a()).point(),q=model.points().get(f.b()).point(),r=model.points().get(f.c()).point();
            path.moveTo(orbit.u(p),orbit.y(p.x(),.012,p.z()));
            path.lineTo(orbit.u(q),orbit.y(q.x(),.012,q.z()));
            path.lineTo(orbit.u(r),orbit.y(r.x(),.012,r.z()));path.close();
        }
        c.drawPath(path,brush);
    }
    private void scene(Canvas c){
        int n=model.points().size(),used=0;
        float size=(float)Math.max(1.6*d,Math.min(6*d,.04*orbit.unit()));
        for(int i=0;i<n;i++){
            var p=model.points().get(i).point();
            x[i]=orbit.u(p);y[i]=orbit.v(p);depth[i]=orbit.depth(p);
            if(x[i]<-size||y[i]<-size||x[i]>size+getWidth()||y[i]>size+getHeight())continue;
            order[used++]=((long)Math.round(10000*depth[i])<<32)|i;
        }
        if(mode!=Layer.POINTS)for(int i=0;i<model.faces().size();i++){
            var f=model.faces().get(i);
            int a=f.a(),b=f.b(),q=f.c();
            if(x[a]<0&&x[b]<0&&x[q]<0||y[a]<0&&y[b]<0&&y[q]<0||
                x[a]>getWidth()&&x[b]>getWidth()&&x[q]>getWidth()||
                y[a]>getHeight()&&y[b]>getHeight()&&y[q]>getHeight())continue;
            float z=(depth[a]+depth[b]+depth[q])/3;
            order[used++]=((long)Math.round(10000*z-.5f)<<32)|(i+n);
        }
        int wires=n+model.faces().size();
        if(mode==Layer.RELIEF)for(int i=0;i<model.edges().size();i++){
            var e=model.edges().get(i);
            float z=.5f*(orbit.depth(e.a())+orbit.depth(e.b()));
            order[used++]=((long)Math.round(10000*z+1)<<32)|(i+wires);
        }
        Arrays.sort(order,0,used);
        if(mode==Layer.RELIEF)underside(c);
        for(int j=0;j<used;j++){
            int i=(int)order[j];
            if(i>=wires){
                var e=model.edges().get(i-wires);
                brush.setColor(0xE2F8FCFF);brush.setStrokeWidth(1.7f*d);
                c.drawLine(orbit.u(e.a()),orbit.v(e.a()),orbit.u(e.b()),orbit.v(e.b()),brush);continue;
            }
            if(i>=n){triangle(c,model.faces().get(i-n));continue;}
            var dot=model.points().get(i);
            if(dot.disputed()){
                if(mode==Layer.RELIEF){
                    brush.setColor(0x9DE89983);c.drawCircle(x[i],y[i],Math.min(1.15f*d,size*.48f),brush);
                }else{brush.setColor(CORAL);cross(c,x[i],y[i],size);}
                continue;
            }
            boolean fixed=dot.weight()>0;
            boolean fine=dot.detail()||dot.later();
            brush.setColor(fixed?Math.abs(dot.point().y())<.074?GREEN:AMBER:fine?0xFFD8EDE7:0xFFACBFBE);
            boolean mesh=connected[i]&&mode!=Layer.POINTS;
            brush.setAlpha(mesh?(fixed?92:58):fixed?255:mode==Layer.RELIEF?182:222);
            c.drawCircle(x[i],y[i],size*(fixed?1:fine?.81f:.72f)*(mesh?.39f:mode==Layer.POINTS?1:.93f),brush);
        }
    }
    // Keep caption boxes away from each other and the zoom controls.
    // The pointer is anchored to a measured vertex of the named surface.
    private final android.graphics.RectF[] boxes={new android.graphics.RectF(),new android.graphics.RectF(),
        new android.graphics.RectF(),new android.graphics.RectF()};
    private final RoomRelief.Caption[] names=new RoomRelief.Caption[boxes.length];
    private int shown;
    private void captions(Canvas canvas){
        brush.setTextSize(11.5f*d);brush.setTextAlign(Paint.Align.CENTER);brush.setStyle(Paint.Style.FILL);
        for(var item:model.captions()){
            if(shown==boxes.length)break;
            float u=orbit.u(item.point()),v=orbit.v(item.point());
            if(u<0||u>getWidth()||v<0||v>getHeight())continue;
            float w=brush.measureText(item.text())*.5f+8*d;
            float x=Math.max(w+6*d,Math.min(getWidth()-w-6*d,u));
            var rect=boxes[shown];
            for(int i=0;i<4;i++){
                float y=v+(i%2==0?-1:1)*(33+i/2*27)*d;
                rect.set(x-w,y-11*d,x+w,y+11*d);
                if(rect.top<29*d||rect.bottom>getHeight()-29*d||
                    rect.right>getWidth()-58*d&&rect.bottom>getHeight()-111*d)continue;
                boolean overlap=false;
                for(int j=0;j<shown;j++)if(android.graphics.RectF.intersects(rect,boxes[j]))overlap=true;
                if(overlap)continue;
                brush.setColor(0xFFEBDDBF);brush.setStrokeWidth(1.2f*d);
                canvas.drawLine(x,y,u,v,brush);canvas.drawCircle(u,v,2.4f*d,brush);
                brush.setColor(0xF8123531);canvas.drawRoundRect(rect,8*d,8*d,brush);
                brush.setColor(0xFFFFE6B7);canvas.drawText(item.text(),x,y+4*d,brush);
                names[shown++]=item;break;
            }
        }
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);if(model==null)return;
        grid(c);scene(c);shown=0;
        if(mode==Layer.RELIEF)captions(c);
        if(mode==Layer.COVERAGE)tiles(c);
        if(selected!=null)highlight(c);
        double step=1;
        if(orbit.unit()>getWidth()*.30){
            step=.5;
            if(step*orbit.unit()>getWidth()*.30)step=.25;
            if(step*orbit.unit()>getWidth()*.30)step=.1;
            if(step*orbit.unit()>getWidth()*.30)step=.05;
            if(step*orbit.unit()>getWidth()*.30)step=.02;
        }else while(step*orbit.unit()<33*d&&step<32)step*=2;
        float width=(float)(step*orbit.unit());
        float a=16*d,b=getHeight()-16*d;
        brush.setColor(GLASS);c.drawRoundRect(6*d,b-26*d,a+Math.max(width,40*d)+10*d,b+9*d,7*d,7*d,brush);
        brush.setColor(LIGHT);brush.setStrokeWidth(1.5f*d);brush.setTextSize(12*d);brush.setTextAlign(Paint.Align.LEFT);
        c.drawLine(a,b,a+width,b,brush);c.drawLine(a,b-3*d,a,b+3*d,brush);c.drawLine(a+width,b-3*d,a+width,b+3*d,brush);
        c.drawText(step>=1?(int)step+" m":Math.round(step*100)+" cm",a,b-7*d,brush);
        brush.setTextAlign(Paint.Align.RIGHT);
        c.drawText((orbit.top()?"Dessus":"3D")+"  × "+Float.toString(Math.round(orbit.magnification()*10)/10f).replace('.',','),getWidth()-14*d,22*d,brush);
    }
}
