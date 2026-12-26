package eg.cairo.tilawa;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.function.IntConsumer;

final class SettingsUi extends Ui {
    SettingsUi(MainActivity a){super(a);}
    String version(){try{return a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;}catch(Exception e){return "";}}
    void settings(){
        boolean reading=a.page.equals("reading");
        if(!reading)a.heading("الإعدادات");
        a.heading("إعدادات القراءة");
        a.note("حجم خط القرآن والتفسير");
        TextView preview=center(a.body,a.q.text(1),a.size,a.ink);preview.setTypeface(a.q.font);
        LinearLayout l=a.line(a.body);
        for(int x:new int[]{20,24,30}){
            TextView b=a.button(l,a.number(x),()->{p.edit().putInt("size",x).apply();refresh();});
            if(a.size==x)b.setBackground(a.rounded(a.highlight));
        }
        btn("قارئ الآيات  ·  "+a.q.rec(),a::chooseVoice);
        btn("قارئ السور  ·  "+a.rec(p.getInt("reader",0)),()->reader(r->{p.edit().putInt("reader",r).apply();a.reader=r;refresh();}));
        btn("التفسير الافتراضي  ·  "+(a.book==1?"المختصر":"السعدي"),()->menu("التفسير",new String[]{"المختصر","السعدي"},i->{
            a.book=i+1;p.edit().putInt("book",a.book).apply();refresh();
        }));
        toggle("تشغيل التلاوة عند الضغط على الآية","versePlay",true,null);
        toggle("التشغيل المتتابع للآيات","continuous",false,null);
        toggle("حفظ آخر موضع للقراءة","savePage",true,null);
        toggle("بدء القراءة بملء الشاشة","immersive",false,null);
        if(reading)return;
        a.heading("إعدادات الصوت");
        toggle("التشغيل التلقائي للسورة التالية","auto",true,null);
        btn("سرعة التشغيل  ·  "+p.getFloat("rate",1)+"×",()->changeSpeed(this::refresh));
        toggle("استكمال الاستماع من آخر موضع","resume",true,null);
        toggle("التشغيل في الخلفية","background",true,null);
        btn("مؤقت النوم",a.player::timer);
        toggle("تفضيل الملفات المحملة","preferLocal",true,null);
        a.heading("إعدادات التنزيلات");
        toggle("التنزيل عبر Wi-Fi فقط","wifi",false,()->Downloads.wifiChanged(t));
        long sum=0;for(Downloads.Row r:Downloads.rows(a))sum+=r.bytes;
        a.note("الجودة الأصلية المتاحة لكل إصدار  ·  "+Tracks.bytes(sum));
        btn("إدارة التنزيلات",()->go("downloads"));
        btn("حذف ملفات الآيات المؤقتة",()->new AlertDialog.Builder(a).setTitle("حذف ذاكرة الآيات المؤقتة؟")
            .setMessage("ستبقى السور المحمّلة محفوظة.").setNegativeButton("إلغاء",null)
            .setPositiveButton("حذف",(d,i)->Downloads.io.execute(()->{
                File[] cache=new File(a.getCacheDir(),"ayah").listFiles();
                int removed=0;
                if(cache!=null)for(File f:cache)if(f.getName().endsWith(".mp3")&&f.delete())removed++;
                final int n=removed;a.runOnUiThread(()->toast("عدد الملفات المحذوفة "+a.number(n)));
            })).show());
        a.heading("التنبيهات والتذكيرات");btn("المواعيد وأيام التكرار وساعات الهدوء",()->go("alerts"));
        a.heading("المظهر");
        String[] modes={"فاتح","داكن","حسب النظام"};
        btn("الوضع  ·  "+modes[p.getInt("appearance",p.getBoolean("light",true)?0:1)],()->menu("المظهر",modes,i->{p.edit().putInt("appearance",i).apply();refresh();}));
        btn("حجم خط الأذكار  ·  "+a.number(p.getInt("zikrSize",24)),()->font(this::refresh));
        toggle("الانتقال التلقائي للذكر التالي","advanceDhikr",false,null);
        a.heading("معلومات التطبيق");
        btn("حول التطبيق  ·  "+version(),()->go("about"));
        btn("المصادر والمراجع",()->go("sources"));
    }
    void font(Runnable after){number("حجم خط الأذكار",16,36,p.getInt("zikrSize",24),n->{p.edit().putInt("zikrSize",n).apply();after.run();});}
    String time(int minutes){return String.format(Locale.US,"%02d:%02d",minutes/60,minutes%60);}
    void pick(int minutes,IntConsumer out){
        new TimePickerDialog(a,(v,h,m)->out.accept(h*60+m),minutes/60,minutes%60,true).show();
    }
    void change(int k){Reminders.schedule(a,k);refresh();}
    void alerts(){
        a.heading("التنبيهات والتذكيرات");
        a.note("تعمل المواعيد بالتوقيت المحلي، وقد يؤخّرها النظام لتوفير البطارية.");
        if(!a.getSystemService(NotificationManager.class).areNotificationsEnabled())btn("السماح بالإشعارات من إعدادات الجهاز",()->{
            Intent i=new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,a.getPackageName());
            try{a.startActivity(i);}catch(ActivityNotFoundException e){toast("افتح إعدادات التطبيق على الجهاز");}
        });
        for(int i=0;i<5;i++){
            int k=i;
            toggle(Reminders.TITLES[k],"rem"+k,false,()->{
                if(p.getBoolean("rem"+k,false))notifyPermission(80+k);
                change(k);
            });
            btn(k==4?"كل "+a.number(p.getInt("interval",60))+" دقيقة":String.join("   ·   ",Reminders.times(p,k)),()->times(k));
            int mask=p.getInt("days"+k,127);
            String[] days={"الأحد","الإثنين","الثلاثاء","الأربعاء","الخميس","الجمعة","السبت"};
            boolean[] selected=new boolean[7];ArrayList<String> names=new ArrayList<>();
            for(int n=0;n<7;n++){selected[n]=(mask&(1<<n))!=0;if(selected[n])names.add(days[n]);}
            TextView day=btn(mask==127?"يوميًا":String.join("، ",names),()->new AlertDialog.Builder(a)
                .setTitle("أيام التكرار").setMultiChoiceItems(days,selected,(d,j,on)->selected[j]=on)
                .setNeutralButton("يوميًا",(d,j)->{p.edit().putInt("days"+k,127).apply();change(k);})
                .setPositiveButton("حفظ",(d,j)->{
                    int m=0;for(int n=0;n<7;n++)if(selected[n])m|=1<<n;
                    if(m==0){toast("اختر يومًا على الأقل");return;}
                    p.edit().putInt("days"+k,m).apply();change(k);
                }).show());
            day.setTextSize(14);day.setTextColor(a.muted);day.setBackground(null);
            if(k==3)btn("هدف القراءة  ·  "+a.number(p.getInt("goal",5))+" صفحات",()->number("الصفحات يوميًا",1,604,p.getInt("goal",5),n->{p.edit().putInt("goal",n).apply();refresh();}));
        }
        a.heading("ساعات الهدوء");
        toggle("إيقاف الذكر الدوري أثناء النوم","quiet",true,()->change(4));
        for(String key:new String[]{"from","to"}){
            int min=p.getInt(key,key.equals("from")?1320:420);
            btn((key.equals("from")?"تبدأ ":"تنتهي ")+time(min),()->pick(min,n->{p.edit().putInt(key,n).apply();change(4);}));
        }
        toggle("صوت التذكيرات","sound",true,null);toggle("الاهتزاز","buzz",false,null);
    }
    void times(int k){
        if(k==4){
            menu("الفاصل بين الأذكار",new String[]{"٣٠ دقيقة","ساعة","ساعتان","٣ ساعات","٤ ساعات","فاصل مخصص"},i->{
                IntConsumer update=n->{p.edit().putInt("interval",n).apply();change(4);};
                if(i==5)number("الفاصل بالدقائق",15,1440,p.getInt("interval",60),update);
                else update.accept(new int[]{30,60,120,180,240}[i]);
            });return;
        }
        Set<String> set=Reminders.times(p,k);
        ArrayList<String> items=new ArrayList<>(set);
        if(k==3)items.add("إضافة موعد");
        if(set.size()>1)items.add("حذف موعد");
        IntConsumer choose=i->{
            if(i>set.size()){
                menu("حذف موعد",set.toArray(new String[0]),j->{set.remove(items.get(j));p.edit().putStringSet("times"+k,set).apply();change(k);});return;
            }
            String old=i<set.size()?items.get(i):"12:00";
            pick(Integer.parseInt(old.substring(0,2))*60+Integer.parseInt(old.substring(3)),n->{
                if(i<set.size())set.remove(old);set.add(time(n));p.edit().putStringSet("times"+k,set).apply();change(k);
            });
        };
        if(k==3)menu("مواعيد القراءة",items.toArray(new String[0]),choose);else choose.accept(0);
    }
    void about(){
        ImageView logo=new ImageView(a);logo.setImageResource(R.drawable.icon);a.body.addView(logo,-1,a.dp(76));
        center(a.body,a.getString(R.string.app_name),23,a.accent).setTypeface(Typeface.DEFAULT_BOLD);
        center(a.body,"الإصدار "+version(),14,a.muted);
        center(a.body,"تطبيق إسلامي يجمع بين بث إذاعة القرآن الكريم من القاهرة، والمصحف الشريف، والتفسير، والتلاوات الصوتية، والأذكار اليومية، مع إمكانية تحميل التلاوات والاستماع إليها دون اتصال بالإنترنت.",16,a.ink);
        LinearLayout card=a.column();card.setPadding(a.dp(12),a.dp(10),a.dp(12),a.dp(12));card.setBackground(a.rounded(a.panel));a.body.addView(card,-1,-2);
        TextView dev=center(card,"مطور التطبيق",16,a.accent);a.icon(dev,R.drawable.code,a.gold,true);
        center(card,"Yehia Nageh",21,a.ink).setTypeface(Typeface.DEFAULT_BOLD);
        center(card,"Android Developer",15,a.muted);
        LinearLayout links=a.line(card);
        TextView git=a.button(links,"GitHub",()->a.open("https://github.com/yahianageh-eng"));
        TextView linked=a.button(links,"LinkedIn",()->a.open("https://www.linkedin.com/in/yehia-nageh-abdelhmid-5a066b385/"));
        for(TextView b:new TextView[]{git,linked}){b.setBackground(a.rounded(a.highlight));a.icon(b,b==git?R.drawable.github:R.drawable.linkedin,a.accent,false);}
        center(a.body,"تم تطوير التطبيق بواسطة",14,a.muted);
        center(a.body,"dev/Yehia Nageh",16,a.accent).setTextDirection(View.TEXT_DIRECTION_LTR);
        center(a.body,"نسألكم الدعاء بظهر الغيب",17,a.ink);
        btn("المصادر والمراجع",()->go("sources"));
    }
}
