package eg.cairo.tilawa;

import android.app.*;
import android.content.*;
import android.os.*;
import android.media.*;
import java.util.*;
import java.time.*;

public class Reminders extends BroadcastReceiver {
    static final String[] TITLES={"أذكار الصباح","أذكار المساء","أذكار النوم","التذكير بقراءة القرآن","التذكير بذكر الله"};
    static final String[] DEST={"morning","evening","sleep","read","zikr"};
    static final String[] TEXT={"ابدأ يومك بذكر الله","حان وقت أذكار المساء","اختم يومك بأذكار النوم","وردك اليومي ينتظرك"};
    static final String[] WORDS={"سبحان الله","الحمد لله","الله أكبر","لا إله إلا الله","أستغفر الله","سبحان الله وبحمده"};
    static final String ACTION="eg.cairo.tilawa.REMIND";
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("settings",0);}
    static Set<String> times(SharedPreferences p,int k){
        return new TreeSet<>(p.getStringSet("times"+k,Collections.singleton(new String[]{"07:00","17:00","22:00","13:00","00:00"}[k])));
    }
    static boolean quiet(int now,int from,int to){return from<to?now>=from&&now<to:now>=from||now<to;}
    static long next(SharedPreferences p,int k,ZonedDateTime now){
        int mask=p.getInt("days"+k,127);
        if(k==4){
            ZonedDateTime d=now.plusMinutes(p.getInt("interval",60));
            for(int n=0;n<8*1440;n++,d=d.plusMinutes(1)){
                if((mask&(1<<(d.getDayOfWeek().getValue()%7)))!=0 && (!p.getBoolean("quiet",true)||
                    !quiet(d.getHour()*60+d.getMinute(),p.getInt("from",1320),p.getInt("to",420))))return d.toInstant().toEpochMilli();
            }
        }else for(int days=0;days<=7;days++){
            LocalDate date=now.toLocalDate().plusDays(days);
            if((mask&(1<<(date.getDayOfWeek().getValue()%7)))==0)continue;
            for(String text:times(p,k)){
                ZonedDateTime when=date.atTime(LocalTime.parse(text)).atZone(now.getZone());
                if(when.isAfter(now))return when.toInstant().toEpochMilli();
            }
        }
        return 0;
    }
    static void schedule(Context c,int k){
        SharedPreferences p=prefs(c);AlarmManager am=c.getSystemService(AlarmManager.class);
        PendingIntent pi=PendingIntent.getBroadcast(c,500+k,new Intent(c,Reminders.class).setAction(ACTION).putExtra("kind",k),
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
        if(!p.getBoolean("rem"+k,false)){c.getSystemService(NotificationManager.class).cancel(500+k);return;}
        long due=next(p,k,ZonedDateTime.now());
        if(due!=0)am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,due,pi);
    }
    public void onReceive(Context c,Intent i){
        if(!ACTION.equals(i.getAction())){
            for(int k=0;k<5;k++)schedule(c,k);return;
        }
        int k=i.getIntExtra("kind",-1);if(k<0||k>=5)return;
        SharedPreferences p=prefs(c);schedule(c,k);
        ZonedDateTime now=ZonedDateTime.now();
        if(!p.getBoolean("rem"+k,false)||(p.getInt("days"+k,127)&(1<<(now.getDayOfWeek().getValue()%7)))==0)return;
        if(k==4&&p.getBoolean("quiet",true)&&quiet(now.getHour()*60+now.getMinute(),p.getInt("from",1320),p.getInt("to",420)))return;
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(!nm.areNotificationsEnabled())return;
        boolean sound=p.getBoolean("sound",true),vibe=p.getBoolean("buzz",false);
        String channel="reminder-"+sound+"-"+vibe;
        NotificationChannel ch=new NotificationChannel(channel,"التذكيرات"+(sound?" بصوت":" صامتة")+(vibe?" واهتزاز":""),NotificationManager.IMPORTANCE_DEFAULT);
        ch.enableVibration(vibe);if(!sound)ch.setSound(null,null);nm.createNotificationChannel(ch);
        String msg=k==4?WORDS[new Random().nextInt(WORDS.length)]:TEXT[k];
        if(k==3)msg+=" • هدفك اليوم "+p.getInt("goal",5)+" صفحات";
        PendingIntent open=PendingIntent.getActivity(c,500+k,new Intent(c,MainActivity.class)
            .setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("dest",DEST[k]),
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        nm.notify(500+k,new Notification.Builder(c,channel).setSmallIcon(R.drawable.book).setContentTitle(TITLES[k])
            .setContentText(msg).setContentIntent(open).setAutoCancel(true).build());
    }
}
