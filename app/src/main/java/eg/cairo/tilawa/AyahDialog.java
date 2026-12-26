package eg.cairo.tilawa;

import android.app.Dialog;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;

final class AyahDialog extends Dialog {
    private final MainActivity a;
    private final Quran q;
    private LinearLayout card;
    private TextView play,clock,message,repeat,bookmark;
    private SeekBar bar;
    private boolean expanded,seeking;
    private float start;
    AyahDialog(MainActivity activity){
        super(activity,android.R.style.Theme_Material_Dialog_NoActionBar);
        a=activity;q=a.q;
        Window w=getWindow();
        w.setGravity(Gravity.BOTTOM);w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setDimAmount(.16f);w.setWindowAnimations(android.R.style.Animation_InputMethod);
        setCanceledOnTouchOutside(true);
    }
    void resize(){
        int screen=a.getResources().getDisplayMetrics().heightPixels;
        getWindow().setLayout(-1,(int)(screen*(expanded?.91:.65)));
    }
    void fill(){
        if(card!=null)card.removeCallbacks(tick);
        card=a.column();int r=a.dp(26);
        GradientDrawable bg=a.rounded(a.bg);
        bg.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
        card.setBackground(bg);card.setPadding(a.dp(12),a.dp(6),a.dp(12),a.dp(10));
        View handle=new View(a);handle.setBackground(a.rounded(a.border));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(a.dp(45),a.dp(5));lp.gravity=Gravity.CENTER;
        lp.setMargins(0,a.dp(4),0,a.dp(5));card.addView(handle,lp);
        LinearLayout header=a.line(card);
        TextView title=a.text(header,q.label(q.selected),18,a.accent);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setOnClickListener(v->{expanded=!expanded;resize();});
        View.OnTouchListener drag=(v,e)->{
            if(e.getAction()==MotionEvent.ACTION_DOWN)start=e.getRawY();
            if(e.getAction()==MotionEvent.ACTION_UP){
                float delta=e.getRawY()-start;
                if(delta>a.dp(85)&&!expanded)dismiss();
                else if(Math.abs(delta)>a.dp(18)){expanded=delta<0;resize();}
                else v.performClick();
            }
            return true;
        };
        title.setOnTouchListener(drag);handle.setOnTouchListener(drag);
        handle.setOnClickListener(v->title.performClick());
        a.tool(header,R.drawable.close,"إغلاق",this::dismiss).setLayoutParams(new LinearLayout.LayoutParams(a.dp(48),a.dp(48)));
        ScrollView sv=new ScrollView(a);
        card.addView(sv,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout content=a.column();sv.addView(content);
        TextView verse=a.text(content,q.text(q.selected),a.size,a.ink);
        verse.setTypeface(q.face(q.text(q.selected)));verse.setGravity(Gravity.CENTER);verse.setTextIsSelectable(true);
        TextView voice=a.button(content,q.rec()+"   ·   تغيير القارئ",a::chooseVoice);
        voice.setTextSize(15);voice.setMinHeight(a.dp(40));voice.setTextColor(a.accent);
        LinearLayout controls=a.line(content);
        a.tool(controls,R.drawable.prev,"الآية السابقة",()->a.select(q.selected-1)).setEnabled(q.selected>1);
        play=a.tool(controls,R.drawable.play,"تشغيل",()->{
            if(Radio.ayah==q.selected && a.active()){
                if(Radio.state==Radio.State.LOADING)a.stop();else Radio.toggle();
            }else a.playVerse();
        });
        a.tool(controls,R.drawable.next,"الآية التالية",()->a.select(q.selected+1)).setEnabled(q.selected<6236);
        repeat=a.tool(controls,R.drawable.repeat,"تكرار الآية",()->{Radio.repeat=!Radio.repeat;status();});
        LinearLayout timeline=a.line(content);
        bar=new SeekBar(a);bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(a.gold));
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(a.gold));
        bar.setContentDescription("موضع التلاوة");
        timeline.addView(bar,new LinearLayout.LayoutParams(0,a.dp(35),1));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){seeking=true;}
            public void onProgressChanged(SeekBar b,int p,boolean user){}
            public void onStopTrackingTouch(SeekBar b){Radio.seek(b.getProgress());seeking=false;}
        });
        clock=a.text(timeline,"",12,a.muted);clock.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        clock.setTextDirection(View.TEXT_DIRECTION_LTR);
        message=a.text(content,"",14,a.accent);message.setOnClickListener(v->a.playVerse());
        LinearLayout books=a.line(content);
        for(int i=1;i<=2;i++){
            int k=i;
            TextView t=a.button(books,i==1?"المختصر":"تفسير السعدي",()->{
                a.book=k;a.prefs.edit().putInt("book",k).apply();fill();
            });
            t.setTextSize(16);t.setMinHeight(a.dp(42));t.setTextColor(a.accent);
            if(a.book==i)t.setBackground(a.rounded(a.highlight));
        }
        TextView taf=a.text(content,q.tafsir(q.selected,a.book),Math.max(16,a.size-5),a.ink);
        taf.setLineSpacing(a.dp(3),1.12f);taf.setTextIsSelectable(true);
        LinearLayout actions=a.line(card);
        bookmark=a.tool(actions,R.drawable.bookmark,"حفظ علامة مرجعية",()->{a.bookmark(q.selected);status();});
        a.tool(actions,R.drawable.copy,"نسخ الآية",()->{
            a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(q.label(q.selected),q.text(q.selected)));
            Toast.makeText(a,"نُسخت الآية",Toast.LENGTH_SHORT).show();
        });
        a.tool(actions,R.drawable.share,"مشاركة الآية",()->a.startActivity(Intent.createChooser(
            new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,q.text(q.selected)+"\n"+q.label(q.selected)),"مشاركة الآية")));
        setContentView(card);resize();status();card.post(tick);
    }
    private String time(int ms){return String.format(Locale.US,"%02d:%02d",ms/60000,(ms/1000)%60);}
    private final Runnable tick=new Runnable(){
        public void run(){
            if(!isShowing())return;
            int duration=Radio.ayah==q.selected?Radio.duration():0;
            int position=duration>0?Radio.position():0;
            if(!seeking){bar.setMax(Math.max(1,duration));bar.setProgress(position);}
            clock.setText(time(position)+" / "+time(duration));card.postDelayed(this,350);
        }
    };
    protected void onStop(){if(card!=null)card.removeCallbacks(tick);super.onStop();}
    void status(){
        if(play==null)return;
        boolean current=Radio.ayah==q.selected;
        boolean live=current&&Radio.state==Radio.State.LIVE;
        a.icon(play,live?R.drawable.pause:R.drawable.play,a.accent,true);
        play.setContentDescription(live?"إيقاف مؤقت":"تشغيل");
        play.setBackground(a.rounded(a.highlight));
        repeat.setBackground(Radio.repeat?a.rounded(a.highlight):null);repeat.setSelected(Radio.repeat);
        bookmark.setBackground(q.saved(q.selected)?a.rounded(a.highlight):null);
        message.setText(current&&Radio.state==Radio.State.ERROR?"تعذر تشغيل التلاوة، تحقق من اتصالك بالإنترنت":
            current&&Radio.state==Radio.State.LOADING?"جارٍ تحميل التلاوة…":"");
        message.setVisibility(message.length()==0?View.GONE:View.VISIBLE);
    }
}
