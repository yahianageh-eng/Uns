package eg.cairo.tilawa;

import android.test.ActivityInstrumentationTestCase2;
import android.content.*;
import java.time.*;
import java.util.*;
import org.json.JSONArray;

@SuppressWarnings("deprecation")
public class OfflineTest extends ActivityInstrumentationTestCase2<MainActivity>{
    public OfflineTest(){super(MainActivity.class);}
    public void testReminderCalendar(){
        SharedPreferences p=getActivity().getSharedPreferences("calendar-test",0);
        p.edit().clear().putInt("days0",126).putStringSet("times0",Collections.singleton("07:00"))
            .putStringSet("times3",new HashSet<>(Arrays.asList("09:00","13:30","20:00"))).apply();
        ZonedDateTime sat=ZonedDateTime.parse("2026-12-26T10:00:00+02:00[Africa/Cairo]");
        assertEquals(sat.plusDays(2).withHour(7).toInstant().toEpochMilli(),Reminders.next(p,0,sat));
        assertEquals(sat.withHour(13).withMinute(30).toInstant().toEpochMilli(),Reminders.next(p,3,sat));
        assertEquals(sat.plusDays(1).withHour(7).toInstant().toEpochMilli(),Reminders.next(p,4,sat.withHour(23)));
        assertTrue(Reminders.quiet(1320,1320,420));
        assertFalse(Reminders.quiet(420,1320,420));
        assertFalse(Reminders.quiet(600,1320,420));
        assertTrue(Reminders.quiet(720,600,780));
        p.edit().clear().apply();
    }
    public void testCatalog(){
        MainActivity a=getActivity();
        Tracks t=a.tracks;
        Set<String> files=new HashSet<>();
        for(int r=0;r<10;r++)for(int s=1;s<=114;s++){
            int id=Tracks.id(r,s);
            assertEquals(s,Tracks.s(id));assertEquals(r,Tracks.r(id));
            assertTrue(t.url(id).startsWith("https://cdn.mp3quran.net/"));
            assertTrue(files.add(t.file(id).getAbsolutePath()));
            assertFalse(t.file(id).equals(t.partial(id)));
            assertEquals(a.rec(r),t.artist(id));
        }
        assertEquals(1140,files.size());
        JSONArray z=MainActivity.asset(a,"adhkar");
        assertEquals(12,z.length());
        int count=0;
        for(int i=0;i<z.length();i++){
            JSONArray category=z.optJSONArray(i);
            for(int j=0;j<category.length();j++){
                JSONArray row=category.optJSONArray(j);
                assertTrue(row.optString(0).length()>0);
                assertTrue(row.optInt(1)>0);
                assertTrue(row.optString(2).length()>0);count++;
            }
        }
        assertEquals(62,count);
    }
    public void testQueueAndDeepLinks() throws Throwable{
        MainActivity a=getActivity();Tracks t=a.tracks;
        String before=t.prefs.getString("queue","");
        int loop=t.prefs.getInt("loop",0);
        boolean auto=t.prefs.getBoolean("auto",true), shuffle=t.prefs.getBoolean("shuffle",false);
        try{
            t.save("queue",Arrays.asList(1,1001,1003));
            t.prefs.edit().putInt("loop",1).apply();
            assertEquals(1001,t.adjacent(1001,1,true));
            t.prefs.edit().putInt("loop",0).putBoolean("auto",false).apply();
            assertEquals(0,t.adjacent(1001,1,true));
            if(t.online(false)){
                t.prefs.edit().putInt("loop",2).putBoolean("shuffle",false).apply();
                assertEquals(1,t.adjacent(1003,1,true));
                assertEquals(1003,t.adjacent(1,-1,true));
                t.prefs.edit().putBoolean("shuffle",true).apply();
                for(int n=0;n<10;n++)assertTrue(Arrays.asList(1,1003).contains(t.adjacent(1001,1,true)));
            }
            assertEquals(Arrays.asList(1,1001,1003),new Tracks(a).list("queue"));
            runTestOnUiThread(()->{
                for(String dest:Reminders.DEST){
                    a.route(new Intent().putExtra("dest",dest));assertEquals(dest,a.page);
                }
                a.route(new Intent().putExtra("dest","downloads"));assertNotNull(a.library.list);
                assertEquals(2,a.tab);
            });
        }finally{
            t.prefs.edit().putInt("loop",loop).putBoolean("auto",auto).putBoolean("shuffle",shuffle).putString("queue",before).apply();
        }
    }
}
