package eg.cairo.tilawa;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.*;

class Ui {
    final MainActivity a;
    final Tracks t;
    final SharedPreferences p;
    Ui(MainActivity a){this.a=a;t=a.tracks;p=a.prefs;}
    void toast(String s){Toast.makeText(a,s,Toast.LENGTH_SHORT).show();}
    void refresh(){int y=a.scroll.getScrollY();a.show(a.page);ScrollView s=a.scroll;s.post(()->s.scrollTo(0,y));}
    void go(String page){a.show(page);}
    TextView btn(String title,Runnable task){return a.button(a.body,title,task);}
    TextView center(LinearLayout parent,String value,int size,int color){
        TextView b=a.text(parent,value,size,color);b.setGravity(Gravity.CENTER);return b;
    }
    TextView icon(LinearLayout l,int res,String desc,Runnable task){
        TextView v=a.tool(l,res,desc,task);v.setLayoutParams(new LinearLayout.LayoutParams(a.dp(43),a.dp(46)));return v;
    }
    void menu(String title,String[] items,IntConsumer click){
        new AlertDialog.Builder(a).setTitle(title).setItems(items,(d,i)->click.accept(i)).show();
    }
    void number(String title,int min,int max,int value,IntConsumer picked){
        NumberPicker n=new NumberPicker(a);n.setMinValue(min);n.setMaxValue(max);n.setValue(value);n.setWrapSelectorWheel(false);
        new AlertDialog.Builder(a).setTitle(title).setView(n).setNegativeButton("إلغاء",null)
            .setPositiveButton("حفظ",(d,i)->{n.clearFocus();picked.accept(n.getValue());}).show();
    }
    void reader(IntConsumer picked){
        String[] names=new String[a.readers.length()];
        for(int i=0;i<names.length;i++)names[i]=a.rec(i);
        menu("اختر القارئ",names,picked);
    }
    void changeSpeed(Runnable after){
        menu("سرعة التشغيل",new String[]{"0.75×","1×","1.25×","1.5×"},i->{
            p.edit().putFloat("rate",.75f+.25f*i).apply();Radio.speed();after.run();
        });
    }
    void toggle(String title,String key,boolean initial,Runnable after){
        LinearLayout row=a.line(a.body);row.setBackground(a.rounded(a.panel));
        a.text(row,title,16,a.ink);
        Switch sw=new Switch(a);sw.setChecked(p.getBoolean(key,initial));sw.setContentDescription(title);
        sw.setPadding(a.dp(10),0,a.dp(10),0);row.addView(sw,-2,a.dp(54));
        sw.setOnCheckedChangeListener((v,on)->{p.edit().putBoolean(key,on).apply();if(after!=null)after.run();});
        row.setOnClickListener(v->sw.toggle());
        LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)row.getLayoutParams();
        lp.setMargins(a.dp(4),a.dp(3),a.dp(4),a.dp(3));
    }
    Dialog sheet(String title,Consumer<LinearLayout> content){
        Dialog d=new Dialog(a,android.R.style.Theme_Material_Dialog_NoActionBar);
        Window w=d.getWindow();w.setGravity(Gravity.BOTTOM);w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setWindowAnimations(android.R.style.Animation_InputMethod);d.setCanceledOnTouchOutside(true);
        LinearLayout card=a.column();card.setBackground(a.rounded(a.bg));card.setPadding(a.dp(13),a.dp(12),a.dp(13),a.dp(16));
        LinearLayout head=a.line(card);a.text(head,title,21,a.accent);icon(head,R.drawable.close,"إغلاق",d::dismiss);
        ScrollView sv=new ScrollView(a);card.addView(sv,-1,-2);LinearLayout col=a.column();sv.addView(col);
        content.accept(col);d.setContentView(card);d.show();w.setLayout(-1,-2);return d;
    }
    void notifyPermission(int request){
        if(Build.VERSION.SDK_INT>=33&&a.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)
            a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},request);
    }
}
