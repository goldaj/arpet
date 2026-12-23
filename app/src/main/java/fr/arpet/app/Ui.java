package fr.arpet.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small, resource-free controls shared by the home scene and camera. */
public final class Ui {
    private Ui(){}
    public static final int PAPER=0xFFFAF8EF,INK=0xFF152F2D,MUTED=0xFF4F6761,FOREST=0xFF105B50,
        GREEN=0xFFB4EBD1,GLASS=0xE51A2C2D,LIGHT=0xFFF9FFF7,AMBER=0xFFFFD988,
        FAINT=0xFFE7EEE5,CLOUD=0xFFF0F2E9;
    public static int dp(Context context,float n){return Math.round(n*context.getResources().getDisplayMetrics().density);}
    public static GradientDrawable round(Context c,int color,float radius){
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(color);shape.setCornerRadius(dp(c,radius));return shape;
    }
    public static void surface(View v,int color,int radius){
        GradientDrawable shape=round(v.getContext(),color,radius);
        v.setBackgroundTintList(null);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x3569AB97),shape,null));
    }
    public static void tint(Button b,int color,int background,int radius){
        surface(b,background,radius);
        b.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled},{}},new int[]{
            Color.argb(115,Color.red(color),Color.green(color),Color.blue(color)),color}));
    }
    public static TextView label(Context c,String text,int size,int color){
        TextView v=new TextView(c);
        v.setText(text);v.setTextSize(size);v.setTextColor(color);v.setIncludeFontPadding(false);
        v.setLineSpacing(dp(c,2),1);return v;
    }
    public static void emphasis(TextView text){
        text.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
    }
    public static void fit(TextView v,int minimum,int maximum){
        v.setSingleLine(true);v.setAutoSizeTextTypeUniformWithConfiguration(minimum,maximum,1,TypedValue.COMPLEX_UNIT_SP);
    }
    public static Button button(Context c,String title,int foreground,int background,int radius){
        Button b=new Button(c);b.setText(title);b.setTextSize(15);b.setAllCaps(false);
        b.setLetterSpacing(0);b.setGravity(Gravity.CENTER);b.setIncludeFontPadding(false);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);
        b.setPadding(dp(c,7),dp(c,5),dp(c,7),dp(c,5));
        b.setStateListAnimator(null);
        emphasis(b);tint(b,foreground,background,radius);return b;
    }
    public static LinearLayout row(Context c){
        LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);return row;
    }
    public static LinearLayout column(Context c){
        LinearLayout v=new LinearLayout(c);v.setOrientation(LinearLayout.VERTICAL);return v;
    }
    public static void pad(View v,int x,int y){
        int w=dp(v.getContext(),x),h=dp(v.getContext(),y);v.setPadding(w,h,w,h);
    }
    public static void gap(LinearLayout parent,int dp){
        boolean vertical=parent.getOrientation()==LinearLayout.VERTICAL;
        int n=dp(parent.getContext(),dp);
        parent.addView(new View(parent.getContext()),new LinearLayout.LayoutParams(vertical?1:n,vertical?n:1));
    }
    public static <T extends View> T share(LinearLayout row,T view,int height,float weight){
        row.addView(view,new LinearLayout.LayoutParams(0,height<0?height:dp(row.getContext(),height),weight));return view;
    }
    public static Button chip(LinearLayout row,String title,int height,int textSize){
        Button b=button(row.getContext(),title,LIGHT,0x00000000,16);
        fit(b,10,textSize);pad(b,2,2);
        return share(row,b,height,1);
    }
}
