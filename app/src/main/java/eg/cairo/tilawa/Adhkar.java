package eg.cairo.tilawa;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

final class Adhkar extends Ui {
    final String[] keys={"morning","evening","sleep","wake","prayer","salah","mosque","homeDhikr","travel","food","qPrayers","sunnah"};
    final String[] names={"أذكار الصباح","أذكار المساء","أذكار النوم","أذكار الاستيقاظ","بعد الصلاة","أذكار الصلاة","أذكار المسجد","أذكار المنزل","أذكار السفر","أذكار الطعام","أدعية قرآنية","أدعية نبوية"};
    final int[] icons={R.drawable.sunrise,R.drawable.sunset,R.drawable.moon,R.drawable.sun,R.drawable.beads,R.drawable.rug,R.drawable.mosque,R.drawable.home,R.drawable.travel,R.drawable.food,R.drawable.book,R.drawable.star};
    final JSONArray data;
    final int[] positions=new int[12];
    Adhkar(MainActivity a){super(a);data=a.data("adhkar");}
    void grid(){
        a.heading("الأذكار");
        int width=a.getResources().getConfiguration().screenWidthDp;
        boolean wide=a.getResources().getConfiguration().orientation==2;
        int cols=width>=840?4:(wide||width>=600)?3:2;
        for(int i=0;i<12;i+=cols){
            LinearLayout row=a.line(a.body);
            row.setLayoutParams(new LinearLayout.LayoutParams(-1,0,1));
            row.setMinimumHeight(a.dp(106));
            for(int j=0;j<cols;j++){
                int k=i+j;
                int count=data.optJSONArray(k).length();
                TextView card=a.button(row,names[k]+"\n"+(count==2?"ذِكران":a.number(count)+(count>10?" ذكرًا":" أذكار")),()->go(keys[k]));
                card.setTextSize(16);card.setPadding(a.dp(2),a.dp(7),a.dp(2),a.dp(7));
                card.setMinHeight(a.dp(100));card.getLayoutParams().height=-1;
                GradientDrawable bg=a.rounded(a.panel);bg.setStroke(a.dp(1),a.border);
                card.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(a.highlight),bg,null));
                card.setElevation(a.dp(1));
                a.icon(card,icons[k],a.gold,true);
            }
        }
    }
    void read(){
        int k=Arrays.asList(keys).indexOf(a.page);if(k<0)return;
        int pos=positions[k];String key=keys[k]+":"+pos;
        JSONArray entries=data.optJSONArray(k),entry=entries.optJSONArray(pos);
        int total=entry.optInt(1),done=0;
        for(int i=0;i<entries.length();i++)if(a.counts.getOrDefault(keys[k]+":"+i,0)>=entries.optJSONArray(i).optInt(1))done++;
        LinearLayout title=a.line(a.body);a.text(title,names[k],20,a.accent);
        TextView size=a.button(title,"حجم الخط",()->a.settingsUi.font(()->go(keys[k])));size.setTextSize(14);
        ProgressBar bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(entries.length());bar.setProgress(done);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(a.gold));
        a.body.addView(bar,-1,a.dp(9));center(a.body,"الذكر "+a.number(pos+1)+" من "+a.number(entries.length())+"   ·   اكتمل "+a.number(done),15,a.muted);
        String words=entry.optString(0);
        TextView content=center(a.body,words,p.getInt("zikrSize",24),a.ink);content.setLineSpacing(a.dp(4),1.08f);
        if(k==10)content.setTypeface(a.q.face(words));
        center(a.body,entry.optString(2),14,a.muted);
        int left=total-a.counts.getOrDefault(key,0);
        TextView count=btn("",()->{});count.setTextSize(25);count.setMinHeight(a.dp(82));count.setBackground(a.rounded(a.highlight));
        count.setText(left==0?"اكتمل": "المتبقي  "+a.number(left)+"  /  "+a.number(total));
        final int completed=done;
        View.OnClickListener press=v->{
            int n=a.counts.getOrDefault(key,0);
            if(n>=total)return;
            a.counts.put(key,++n);
            count.setText(n==total?"اكتمل":"المتبقي  "+a.number(total-n)+"  /  "+a.number(total));
            if(n==total){
                bar.setProgress(completed+1,true);
                count.animate().scaleX(.95f).scaleY(.95f).setDuration(140).withEndAction(()->{
                    if(!count.isAttachedToWindow())return;
                    if(p.getBoolean("advanceDhikr",false)&&pos+1<entries.length())positions[k]++;
                    go(keys[k]);
                });
            }
        };
        count.setOnClickListener(press);content.setOnClickListener(press);
        LinearLayout nav=a.line(a.body);
        a.button(nav,"السابق",()->{positions[k]--;go(keys[k]);}).setEnabled(pos>0);
        a.button(nav,"تصفير",()->{a.counts.remove(key);go(keys[k]);});
        a.button(nav,"التالي",()->{positions[k]++;go(keys[k]);}).setEnabled(pos+1<entries.length());
        LinearLayout tools=a.line(a.body);
        a.tool(tools,R.drawable.copy,"نسخ",()->{a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(names[k],words));toast("تم النسخ");});
        a.tool(tools,R.drawable.share,"مشاركة",()->a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,words+"\n"+entry.optString(2)),"مشاركة")));
        btn("إعادة ضبط القسم",()->{a.counts.keySet().removeIf(x->x.startsWith(keys[k]+":"));positions[k]=0;go(keys[k]);});
    }
}
