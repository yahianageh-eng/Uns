package eg.cairo.tilawa;

import android.app.*;
import android.content.*;
import android.os.*;
import android.test.ActivityInstrumentationTestCase2;
import java.util.*;
import java.util.function.BooleanSupplier;

public class TransferCheck extends ActivityInstrumentationTestCase2<MainActivity> {
    MainActivity a;
    public TransferCheck(){super(MainActivity.class);}
    private void until(String step,BooleanSupplier ok,int seconds)throws Throwable{
        for(int i=0;i<seconds*5;i++){
            boolean[] pass={false};
            runTestOnUiThread(()->pass[0]=ok.getAsBoolean());
            if(pass[0]){android.util.Log.i("V4Check",step);return;}
            Thread.sleep(200);
        }
        fail(step+" failed "+Radio.state);
    }
    public void testIntegratedPlayback() throws Throwable{
        a=getActivity();
        Tracks t=a.tracks;
        a.prefs.edit().putBoolean("auto",true).putBoolean("wifi",true).apply();
        int x=108,y=112;
        Downloads.add(t,Arrays.asList(x,x,y));
        until("two downloads on WiFi",()->t.local(x)&&t.local(y),70);
        assertEquals(2,Downloads.rows(a).size());
        for(Downloads.Row r:Downloads.rows(a)){
            assertEquals(r.bytes,t.file(r.id).length());
            assertEquals(Downloads.DONE,r.state);
        }
        t.save("queue",Arrays.asList(x,y));
        runTestOnUiThread(()->a.listen(0,x));
        until("offline source",()->Radio.state==Radio.State.LIVE&&Radio.track.startsWith("/"),8);
        runTestOnUiThread(()->Radio.seek(Radio.duration()-1100));
        until("automatic next",()->Radio.state==Radio.State.LIVE&&Radio.song==y,12);
        runTestOnUiThread(()->{
            a.prefs.edit().putInt("loop",2).apply();
            Radio.seek(Radio.duration()-950);
        });
        until("repeat queue",()->Radio.state==Radio.State.LIVE&&Radio.song==x,10);
        runTestOnUiThread(()->{
            a.prefs.edit().putInt("loop",1).apply();
            Radio.seek(Radio.duration()-950);
        });
        Thread.sleep(2300);
        until("repeat one",()->Radio.state==Radio.State.LIVE&&Radio.song==x&&Radio.position()<3600,4);
        runTestOnUiThread(()->{
            a.prefs.edit().putInt("loop",0).putBoolean("shuffle",true).apply();
            Radio.skip(1);
        });
        until("shuffle",()->Radio.state==Radio.State.LIVE&&Radio.song==y,6);
        runTestOnUiThread(()->a.play("",Radio.TITLE,Radio.CITY));
        until("radio replaces track",()->Radio.state==Radio.State.LIVE&&Radio.song==0&&Radio.track.isEmpty(),55);
        runTestOnUiThread(()->a.listen(0,y));
        until("local replaces radio",()->Radio.state==Radio.State.LIVE&&Radio.song==y,6);
        runTestOnUiThread(()->{
            Radio.sleep(1);
            Radio.deadline=SystemClock.elapsedRealtime()+1200;
        });
        until("timer expiry",()->Radio.state==Radio.State.IDLE,6);
        getInstrumentation().getUiAutomation().grantRuntimePermission(a.getPackageName(),"android.permission.POST_NOTIFICATIONS");
        a.prefs.edit().putBoolean("rem0",true).apply();
        runTestOnUiThread(()->new Reminders().onReceive(a,new Intent(Reminders.ACTION).putExtra("kind",0)));
        NotificationManager nm=a.getSystemService(NotificationManager.class);
        until("notification posted",()->nm.getActiveNotifications().length>0,4);
        for(android.service.notification.StatusBarNotification n:nm.getActiveNotifications())
            if(n.getId()==500)n.getNotification().contentIntent.send();
        until("notification opens morning",()->"morning".equals(a.page),6);
        a.prefs.edit().putBoolean("rem0",false).apply();Reminders.schedule(a,0);
        until("notification removed",()->nm.getActiveNotifications().length==0,5);
    }
}
