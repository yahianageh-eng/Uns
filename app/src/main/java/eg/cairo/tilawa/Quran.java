package eg.cairo.tilawa;

import android.content.*;
import android.graphics.*;
import org.json.*;
import java.util.*;

final class Quran {
    final JSONArray verses,voices,chapters;
    final int[] page=new int[606], sura=new int[116], juz=new int[32];
    final Typeface font, naskh;
    private final MainActivity a;
    int current, selected, voice;
    private int loaded;
    private JSONArray tafsir;
    Quran(MainActivity activity){
        a=activity;
        verses=a.data("mushaf"); voices=a.data("voices"); chapters=a.data("chapters");
        naskh=Typeface.createFromAsset(a.getAssets(),"naskh.ttf");
        font=Typeface.createFromAsset(a.getAssets(),"amiri.ttf");
        page[605]=sura[115]=juz[31]=6237;
        for(int i=6236;i>0;i--){
            page[p(i)]=i; sura[s(i)]=i; juz[row(i).optInt(3)]=i;
        }
        int old=a.prefs.getInt("sura",0);
        if(old>0 && !a.prefs.contains("marks")){
            mark(sura[old]+a.prefs.getInt("verse",1)-1);
        }
        current=a.prefs.getBoolean("savePage",true)?a.prefs.getInt("lastPage",old>0?p(sura[old]+a.prefs.getInt("verse",1)-1):1):1;
        int[] migrated={2,1,3,0,0,0,4,0,0,5};
        voice=a.prefs.getInt("voice",migrated[a.prefs.getInt("reader",0)]);
    }
    Typeface face(String text){return text.indexOf('\u065e')<0?font:naskh;}
    JSONArray row(int id){return verses.optJSONArray(id-1);}
    int s(int id){return row(id).optInt(0);}
    int n(int id){return row(id).optInt(1);}
    int p(int id){return row(id).optInt(2);}
    String text(int id){return row(id).optString(8);}
    String label(int id){return "سورة "+a.name(s(id))+"  ·  الآية "+a.number(n(id));}
    String rec(){return voices.optJSONArray(voice).optString(0);}
    String url(int id){return voices.optJSONArray(voice).optString(1)+id+".mp3";}
    String tafsir(int id,int book){
        if(loaded!=s(id)){loaded=s(id);tafsir=a.data(""+loaded);}
        return tafsir.optJSONArray(n(id)-1).optString(book);
    }
    Set<String> marks(){return new HashSet<>(a.prefs.getStringSet("marks",Collections.emptySet()));}
    boolean saved(int id){return marks().contains(""+id);}
    void mark(int id){
        Set<String> set=marks();
        if(!set.remove(""+id))set.add(""+id);
        a.prefs.edit().putStringSet("marks",set).apply();
    }
    void move(int number){
        current=number;
        if(a.prefs.getBoolean("savePage",true))a.prefs.edit().putInt("lastPage",number).apply();
    }
    String footer(){
        int rub=row(page[current+1]-1).optInt(4);
        String[] fractions={"","ربع ","نصف ","ثلاثة أرباع "};
        return a.number(current)+"   ·   "+fractions[(rub-1)%4]+"الحزب "+a.number((rub+3)/4);
    }
}
