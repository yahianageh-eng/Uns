package eg.cairo.tilawa;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class PlayerUi extends Ui {
    Dialog full,queueDialog,timer;
    LinearLayout mini;
    ProgressBar progress;
    TextView small,miniPlay,miniNext,clock,play,sleep,rate,download,like,loop,shuffle;
    SeekBar seek;
    int shown=-1;
    boolean dragging;
    PlayerUi(MainActivity a){super(a);}
    void attach(){
        mini=a.column();mini.setBackgroundColor(a.panel);a.base.addView(mini,-1,-2);
        LinearLayout l=a.line(mini);
        small=a.text(l,"",14,a.ink);small.setOnClickListener(v->{
            if(Radio.ayah>0){a.tab=1;a.jump(Radio.ayah);a.openVerse(Radio.ayah,false);}
            else open();
        });
        miniPlay=icon(l,R.drawable.play,"تشغيل أو إيقاف",this::toggle);
        miniNext=icon(l,R.drawable.next,"السورة التالية",()->Radio.skip(1));
        icon(l,R.drawable.close,"إغلاق المشغّل",a::stop);
        progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
        progress.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(a.gold));mini.addView(progress,-1,a.dp(3));
    }
    void toggle(){
        if(Radio.state==Radio.State.LOADING)a.stop();
        else if(a.active())Radio.toggle();
        else if(Radio.song>0)a.listen(Tracks.r(Radio.song),Tracks.s(Radio.song));
        else if(Radio.ayah>0){a.q.selected=Radio.ayah;a.playVerse();}
        else a.play("",Radio.TITLE,Radio.CITY);
    }
    void sync(){
        if(mini==null)return;
        boolean error=Radio.state==Radio.State.ERROR;
        mini.setVisibility((a.active()||error)&&!a.hidden&&a.sheet==null?View.VISIBLE:View.GONE);
        small.setText(Radio.title+"\n"+(error?"تعذّر التشغيل • أعد المحاولة":Radio.state==Radio.State.LOADING?"جارٍ التحميل…":Radio.artist));
        a.icon(small,Radio.track.isEmpty()?R.drawable.station:R.drawable.book,a.accent,false);
        miniNext.setVisibility(Radio.song>0?View.VISIBLE:View.GONE);
        int res=Radio.state==Radio.State.LIVE?R.drawable.pause:Radio.state==Radio.State.LOADING?R.drawable.close:R.drawable.play;
        a.icon(miniPlay,res,a.accent,true);
        if(full!=null){
            if(Radio.state==Radio.State.IDLE||Radio.ayah>0){full.dismiss();return;}
            if(shown!=Radio.song)draw();
            if(play!=null)a.icon(play,res,a.accent,true);
        }
        tick();
    }
    void tick(){
        int duration=Radio.duration(),pos=Radio.position();
        progress.setMax(Math.max(1,duration));progress.setProgress(pos);
        if(full==null)return;
        if(shown>0){
            if(!dragging){seek.setMax(Math.max(duration,1));seek.setProgress(pos);}
            Downloads.Row r=new Downloads.Row(a,shown);
            download.setText(r.state==0?"تنزيل":r.progress());
            a.icon(download,r.state==Downloads.DONE?R.drawable.check:R.drawable.download,a.gold,false);
        }
        clock.setText(Radio.state==Radio.State.ERROR?"تعذر التشغيل • اضغط لإعادة المحاولة":Radio.state==Radio.State.LOADING?"جارٍ التحميل…":
            shown==0?"بث مباشر":Tracks.time(pos)+"   /   "+Tracks.time(duration));
        sleep.setText(Radio.stopAtEnd?"نهاية السورة":Radio.deadline>0?Tracks.time(Radio.deadline-SystemClock.elapsedRealtime()):"مؤقت النوم");
    }
    void favorite(int id){
        ArrayList<Integer> items=t.list("liked");
        if(!items.remove(Integer.valueOf(id)))items.add(id);t.save("liked",items);
        toast(items.contains(id)?"أضيفت إلى المفضلة":"أزيلت من المفضلة");
        if(full!=null)style();
    }
    void open(){
        if(full!=null)return;
        full=new Dialog(a,android.R.style.Theme_Material_NoActionBar);
        full.setOnDismissListener(d->{full=null;shown=-1;});
        full.show();
        full.getWindow().setStatusBarColor(a.bg);full.getWindow().setNavigationBarColor(a.bg);
        full.getWindow().getDecorView().setSystemUiVisibility(a.getWindow().getDecorView().getSystemUiVisibility());
        draw();sync();
    }
    void style(){
        if(shown<=0)return;
        like.setBackground(t.list("liked").contains(shown)?a.rounded(a.highlight):null);
        int mode=p.getInt("loop",0);
        loop.setText(new String[]{"بدون تكرار","تكرار السورة","تكرار القائمة"}[mode]);
        loop.setBackground(a.rounded(mode==0?a.panel:a.highlight));
        shuffle.setBackground(a.rounded(p.getBoolean("shuffle",false)?a.highlight:a.panel));
        rate.setTextDirection(View.TEXT_DIRECTION_LTR);rate.setText(p.getFloat("rate",1)+"×");
    }
    void draw(){
        shown=Radio.song;
        LinearLayout root=a.column();root.setBackgroundColor(a.bg);
        root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(a.dp(12),i.getSystemWindowInsetTop(),a.dp(12),i.getSystemWindowInsetBottom());return i;});
        LinearLayout top=a.line(root);
        icon(top,R.drawable.down,"تصغير",()->full.dismiss());
        center(top,"قيد التشغيل",18,a.accent);
        if(shown>0)icon(top,R.drawable.dots,"المزيد",()->a.library.options(shown));
        else icon(top,R.drawable.close,"إيقاف البث",a::stop);
        ScrollView sv=new ScrollView(a);sv.setFillViewport(true);root.addView(sv,-1,-1);
        LinearLayout col=a.column();col.setGravity(Gravity.CENTER);sv.addView(col,-1,-2);
        col.addView(new MainActivity.Skyline(a),-1,a.dp(shown>0?168:220));
        TextView title=center(col,Radio.title,30,a.ink);title.setTypeface(a.q.font);
        center(col,Radio.artist,18,a.accent);
        if(shown>0){
            center(col,"السورة "+a.number(Tracks.s(shown))+"   ·   "+(Radio.track.startsWith("/")?"من الجهاز":"عبر الإنترنت"),14,a.muted);
            seek=new SeekBar(a);seek.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            seek.setContentDescription("موضع التلاوة");seek.setProgressTintList(android.content.res.ColorStateList.valueOf(a.gold));
            seek.setThumbTintList(android.content.res.ColorStateList.valueOf(a.gold));col.addView(seek,-1,a.dp(38));
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar b){dragging=true;}
                public void onProgressChanged(SeekBar b,int v,boolean user){}
                public void onStopTrackingTouch(SeekBar b){Radio.seek(b.getProgress());dragging=false;}
            });
        }
        clock=center(col,"",14,a.muted);clock.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_LTR);clock.setOnClickListener(v->{if(Radio.state==Radio.State.ERROR)toggle();});
        LinearLayout controls=a.line(col);
        if(shown>0){
            a.tool(controls,R.drawable.prev,"السورة السابقة",()->Radio.skip(-1));
            a.button(controls,"−١٠",()->Radio.seek(Math.max(0,Radio.position()-10000))).setPadding(0,0,0,0);
        }
        play=a.tool(controls,R.drawable.play,"تشغيل أو توقف مؤقت",this::toggle);
        play.setLayoutParams(new LinearLayout.LayoutParams(a.dp(70),a.dp(70)));play.setPadding(0,a.dp(22),0,0);
        GradientDrawable disk=a.rounded(a.highlight);disk.setShape(GradientDrawable.OVAL);play.setBackground(disk);
        if(shown>0){
            a.button(controls,"+١٠",()->Radio.seek(Math.min(Radio.duration(),Radio.position()+10000))).setPadding(0,0,0,0);
            a.tool(controls,R.drawable.next,"السورة التالية",()->Radio.skip(1));
            LinearLayout row=a.line(col);
            like=icon(row,R.drawable.heart,"المفضلة",()->favorite(shown));
            download=a.button(row,"",()->a.library.action(shown));download.setTextSize(13);
            icon(row,R.drawable.queue,"قائمة التشغيل",this::queue);
            LinearLayout modes=a.line(col);
            loop=a.button(modes,"",()->{p.edit().putInt("loop",(p.getInt("loop",0)+1)%3).apply();style();});
            loop.setTextSize(14);a.icon(loop,R.drawable.repeat,a.gold,false);
            shuffle=icon(modes,R.drawable.shuffle,"ترتيب عشوائي",()->{p.edit().putBoolean("shuffle",!p.getBoolean("shuffle",false)).apply();style();});
            rate=a.button(modes,"",()->changeSpeed(this::style));rate.setTextSize(15);
        }
        LinearLayout last=a.line(col);last.setGravity(Gravity.CENTER);
        sleep=a.button(last,"",this::timer);sleep.setTextSize(14);a.icon(sleep,R.drawable.moon,a.gold,false);
        if(shown>0)a.button(last,"تغيير القارئ",()->reader(r->a.listen(r,Tracks.s(shown)))).setTextSize(15);
        style();full.setContentView(root);tick();
    }
    void timer(){
        if(!a.active()){toast("ابدأ التشغيل أولًا، ثم اضبط المؤقت من المشغّل");return;}
        timer=sheet("مؤقت النوم",col->{
            if(Radio.deadline>0||Radio.stopAtEnd)a.button(col,"إلغاء المؤقت",()->setTimer(0));
            for(int n:new int[]{5,10,15,20,30,45,60,90})a.button(col,"بعد "+a.number(n)+(n<=10?" دقائق":" دقيقة"),()->setTimer(n));
            if(Radio.song>0)a.button(col,"عند انتهاء السورة الحالية",()->setTimer(-1));
            a.button(col,"تحديد وقت مخصص",()->number("عدد الدقائق",1,720,15,this::setTimer));
        });
    }
    void setTimer(int n){Radio.sleep(n);timer.dismiss();tick();toast(n==0?"أُلغي المؤقت":"تم ضبط مؤقت النوم");}
    void queue(){
        if(queueDialog!=null)queueDialog.dismiss();
        ArrayList<Integer> ids=t.list("queue");
        queueDialog=sheet("قائمة التشغيل",col->{
            LinearLayout row=a.line(col);
            a.button(row,"إضافة سورة",()->reader(r->{
                String[] labels=new String[114];for(int i=0;i<114;i++)labels[i]=a.name(i+1);
                menu("اختر السورة",labels,k->{t.enqueue(Tracks.id(r,k+1),false);queue();});
            }));
            a.button(row,"مسح القائمة",()->{ids.clear();t.save("queue",ids);queue();});
            if(ids.isEmpty())center(col,"القائمة فارغة. عند التشغيل التلقائي تتبع السور ترتيب المصحف.",15,a.muted);
            else center(col,"اضغط مطولًا على المقبض واسحب لتغيير الترتيب",14,a.muted);
            for(int i=0;i<ids.size();i++){
                int k=i,id=ids.get(i);LinearLayout item=a.line(col);
                TextView grip=icon(item,R.drawable.drag,"تغيير الترتيب",()->{});
                grip.setOnLongClickListener(v->v.startDragAndDrop(ClipData.newPlainText("queue",""+k),new View.DragShadowBuilder(v),k,0));
                item.setOnDragListener((v,e)->{
                    if(!(e.getLocalState() instanceof Integer))return false;
                    if(e.getAction()==DragEvent.ACTION_DRAG_ENTERED)v.setBackground(a.rounded(a.highlight));
                    if(e.getAction()==DragEvent.ACTION_DRAG_EXITED||e.getAction()==DragEvent.ACTION_DRAG_ENDED)v.setBackground(null);
                    if(e.getAction()==DragEvent.ACTION_DROP){
                        int from=(Integer)e.getLocalState();ids.add(k,ids.remove(from));t.save("queue",ids);v.post(this::queue);
                    }return true;
                });
                TextView name=a.button(item,t.label(id),()->{queueDialog.dismiss();a.listen(Tracks.r(id),Tracks.s(id));});
                name.setTextSize(15);if(Radio.song==id&&a.active())name.setBackground(a.rounded(a.highlight));
                icon(item,R.drawable.close,"إزالة",()->{ids.remove(k);t.save("queue",ids);queue();});
            }
        });
    }
}
