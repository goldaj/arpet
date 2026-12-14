package fr.arpet.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import fr.arpet.core.RoamRange;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/** Device calibration is distinct from the per-session world and from the pet. */
public final class SceneSettings {
    private final SharedPreferences prefs;
    public SceneSettings(Context context){prefs=context.getSharedPreferences("scene",0);}
    public int heightIndex(){return Math.max(0,Math.min(24,prefs.getInt("height",12)));}
    public double height(){return .65+.05*heightIndex();}
    public double stride(){return .35+.05*Math.max(0,Math.min(14,prefs.getInt("stride",7)));}
    public boolean free(){return prefs.getBoolean("free",false);}
    public void free(boolean free){prefs.edit().putBoolean("free",free).apply();}
    public RoamRange range(){return RoamRange.at(prefs.getInt("range",RoamRange.DEFAULT.index()));}
    public boolean first(){return !prefs.getBoolean("met",false);}
    public void met(){prefs.edit().putBoolean("met",true).apply();}
    public static boolean remote(){return !BuildConfig.POSE_ADDRESS.isEmpty()&&!BuildConfig.POSE_CERTIFICATE.isEmpty();}
    public boolean assisted(){return remote()&&prefs.getBoolean("assist",true);}
    public static String metric(double value){return String.format(Locale.FRANCE,"%.2f m",value);}

    /** One commit per gesture. Moving the slider must not clear the map
     * on every pixel. Keyboard increment and accessibility actions work too. */
    public void distance(LinearLayout panel,boolean height,boolean light,DoubleConsumer changed){
        String key=height?"height":"stride";
        double base=height?.65:.35;
        int max=height?24:14;
        int index=height?heightIndex():(int)Math.round((stride()-.35)/.05);
        String subject=height?"Hauteur de l’objectif":"Longueur du pas";
        slider(panel,subject,key,base,.05,index,max,light,changed);
    }

    public void roaming(LinearLayout panel,DoubleConsumer changed){
        slider(panel,"Rayon de promenade","range",RoamRange.MIN,RoamRange.STEP,range().index(),RoamRange.LAST,false,changed);
    }
    // The live camera needs an explicit commit. A swipe through settings,
    // a keyboard step or a screen reader adjustment must not reset tracking.
    public Runnable liveHeight(LinearLayout panel,DoubleConsumer changed){
        return slider(panel,"Hauteur de l’objectif","height",.65,.05,heightIndex(),24,false,changed);
    }
    private Runnable slider(LinearLayout panel,String subject,String key,double base,double step,
                        int index,int max,boolean light,DoubleConsumer changed){
        Context c=panel.getContext();
        int color=light?Ui.INK:Ui.LIGHT;
        var title=Ui.label(c,subject,14,color);Ui.emphasis(title);
        var value=Ui.label(c,metric(base+step*index),16,light?Ui.FOREST:Ui.GREEN);Ui.emphasis(value);
        LinearLayout row=Ui.row(c);panel.addView(row);Ui.share(row,title,-2,1);row.addView(value);
        var actions=Ui.row(c);panel.addView(actions);
        int back=light?Ui.FAINT:0x19FFFFFF;
        Button down=Ui.button(c,"−",color,back,15),up=Ui.button(c,"+",color,back,15);
        String amount=step==.05?"cinq centimètres":"vingt-cinq centimètres";
        down.setContentDescription("Réduire de "+amount+" · "+subject);
        up.setContentDescription("Augmenter de "+amount+" · "+subject);
        down.setTextSize(20);up.setTextSize(20);
        actions.addView(down,new LinearLayout.LayoutParams(Ui.dp(c,46),Ui.dp(c,44)));
        var seek=new SeekBar(c);
        seek.setMax(max);seek.setProgress(index);
        android.content.res.ColorStateList tint=android.content.res.ColorStateList.valueOf(light?Ui.FOREST:Ui.GREEN);
        seek.setThumbTintList(tint);seek.setProgressTintList(tint);
        seek.setContentDescription(subject+" · "+value.getText());
        Ui.share(actions,seek,50,1);
        actions.addView(up,new LinearLayout.LayoutParams(Ui.dp(c,46),Ui.dp(c,44)));
        down.setEnabled(index>0);up.setEnabled(index<max);
        boolean draft=key.equals("height")&&!light;
        Button apply=draft?Ui.button(c,"Recaler à "+value.getText(),Ui.INK,Ui.GREEN,15):null;
        if(apply!=null){
            panel.addView(apply,new LinearLayout.LayoutParams(-1,Ui.dp(c,46)));
            apply.setOnClickListener(v->{
                int i=seek.getProgress();
                prefs.edit().putInt(key,i).apply();
                changed.accept(base+step*i);
                apply.setText("Recaler à "+value.getText());
            });
        }
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            private boolean dragging;
            private int saved=index;
            private void save(int i){
                if(draft||saved==i)return;
                saved=i;
                prefs.edit().putInt(key,i).apply();
                changed.accept(base+step*i);
            }
            @Override public void onProgressChanged(SeekBar s,int i,boolean user){
                value.setText(metric(base+step*i));
                seek.setContentDescription(subject+" · "+value.getText());
                down.setEnabled(i>0);up.setEnabled(i<max);
                if(apply!=null)apply.setText((i==heightIndex()?"Recaler à ":"Appliquer ")+value.getText());
                if(!dragging)save(i);
            }
            @Override public void onStartTrackingTouch(SeekBar s){dragging=true;}
            @Override public void onStopTrackingTouch(SeekBar s){dragging=false;save(s.getProgress());}
        });
        down.setOnClickListener(v->seek.setProgress(seek.getProgress()-1));
        up.setOnClickListener(v->seek.setProgress(seek.getProgress()+1));
        return ()->seek.setProgress(heightIndex());
    }
    public Switch assistControl(LinearLayout panel,boolean light,Consumer<Boolean> change){
        if(!remote())return null;
        var toggle=toggle(panel,"Aide du VPS",assisted(),light,enabled->{
            prefs.edit().putBoolean("assist",enabled).apply();change.accept(enabled);
        });
        return toggle;
    }
    public static Switch toggle(LinearLayout panel,String label,boolean initial,boolean light,Consumer<Boolean> action){
        Context c=panel.getContext();
        Switch toggle=new Switch(c);
        toggle.setText(label);toggle.setTextSize(15);Ui.emphasis(toggle);
        toggle.setTextColor(light?Ui.INK:Color.WHITE);toggle.setChecked(initial);toggle.setGravity(Gravity.CENTER_VERTICAL);
        toggle.setMinimumHeight(Ui.dp(c,48));
        int[][] states={{android.R.attr.state_checked},{}};
        toggle.setThumbTintList(new android.content.res.ColorStateList(states,new int[]{light?Ui.FOREST:Ui.GREEN,light?0xFF73847C:0xFFF0F4EF}));
        toggle.setTrackTintList(new android.content.res.ColorStateList(states,new int[]{light?0xFF91CCB6:0xFF548578,light?0xFFCBD6D0:0xFF667573}));
        toggle.setOnCheckedChangeListener((v,checked)->action.accept(checked));panel.addView(toggle);
        return toggle;
    }
}
