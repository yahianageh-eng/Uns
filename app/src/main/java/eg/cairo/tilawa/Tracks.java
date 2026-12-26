package eg.cairo.tilawa;

import android.content.*;
import android.net.*;
import org.json.*;
import java.io.File;
import java.util.*;

final class Tracks {
    final Context ctx;
    final SharedPreferences prefs;
    final JSONArray readers,names,chapters;
    static final int[] EDITIONS={53,118,112,121,125,123,102,92,30,54};
    final File folder;
    Tracks(Context c){
        ctx=c.getApplicationContext();
        prefs=ctx.getSharedPreferences("settings",0);
        readers=MainActivity.asset(ctx,"readers");
        names=MainActivity.asset(ctx,"names");
        chapters=MainActivity.asset(ctx,"chapters");
        folder=new File(ctx.getNoBackupFilesDir(),"surahs");
        folder.mkdirs();
    }
    static int id(int r,int s){return r*1000+s;}
    static int r(int id){return id/1000;}
    static int s(int id){return id%1000;}
    String title(int id){return "سورة "+names.optJSONArray(s(id)-1).optString(0);}
    String artist(int id){return readers.optJSONArray(r(id)).optString(0);}
    String label(int id){return title(id)+"  ·  "+artist(id);}
    String url(int id){return readers.optJSONArray(r(id)).optString(1)+String.format(Locale.US,"%03d.mp3",s(id));}
    File file(int id){return new File(folder,EDITIONS[r(id)]+"-"+s(id)+".mp3");}
    File partial(int id){return new File(file(id)+".part");}
    boolean local(int id){return file(id).isFile();}
    boolean online(boolean wifi){
        ConnectivityManager cm=ctx.getSystemService(ConnectivityManager.class);
        NetworkCapabilities n=cm.getNetworkCapabilities(cm.getActiveNetwork());
        return n!=null && n.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            && (!wifi||n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI));
    }
    Intent intent(int id){
        boolean local=local(id)&&(prefs.getBoolean("preferLocal",true)||!online(false));
        String main=chapters.optJSONArray(r(id)).optString(s(id)-1,url(id));
        return new Intent(ctx,Radio.class).putExtra("song",id).putExtra("track",local?file(id).getPath():main)
            .putExtra("fallback",local(id)?file(id).getPath():url(id)).putExtra("title",title(id)).putExtra("artist",artist(id));
    }
    ArrayList<Integer> list(String key){
        ArrayList<Integer> result=new ArrayList<>();
        for(String x:prefs.getString(key,"").split(","))if(!x.isEmpty())result.add(Integer.parseInt(x));
        return result;
    }
    void save(String key,List<Integer> ids){prefs.edit().putString(key,android.text.TextUtils.join(",",ids)).apply();}
    void enqueue(int id,boolean next){
        ArrayList<Integer> ids=list("queue");
        ids.remove(Integer.valueOf(id));
        int pos=ids.indexOf(Radio.song);
        if(next && pos<0 && Radio.song>0 && Radio.song!=id && Radio.state!=Radio.State.IDLE){
            ids.add(0,Radio.song);pos=0;
        }
        ids.add(next?pos+1:ids.size(),id);save("queue",ids);
    }
    int adjacent(int current,int direction,boolean automatic){
        int mode=prefs.getInt("loop",0);
        if(automatic&&mode==1)return current;
        if(automatic&&!prefs.getBoolean("auto",true)&&mode!=2)return 0;
        ArrayList<Integer> ids=list("queue");
        if(ids.isEmpty())for(int i=1;i<=114;i++)ids.add(id(r(current),i));
        boolean online=online(false);
        int index=ids.indexOf(current);
        if(prefs.getBoolean("shuffle",false)){
            ArrayList<Integer> options=new ArrayList<>();
            for(int item:ids)if(item!=current&&(online||local(item)))options.add(item);
            if(!options.isEmpty())return options.get(new Random().nextInt(options.size()));
            return mode==2?current:0;
        }
        if(index<0)index=direction>0?-1:ids.size();
        for(int i=0;i<ids.size();i++){
            index+=direction;
            if(index<0||index>=ids.size()){
                if(automatic&&mode!=2)return 0;
                index=direction>0?0:ids.size()-1;
            }
            int candidate=ids.get(index);
            if(online||local(candidate))return candidate;
        }
        return 0;
    }
    static String time(long ms){return String.format(Locale.US,"%02d:%02d",Math.max(0,ms)/60000,Math.max(0,ms)/1000%60);}
    static String bytes(long n){
        return "\u2066"+(n<1048576?String.format(Locale.US,"%.1f KB",n/1024d):String.format(Locale.US,"%.1f MB",n/1048576d))+"\u2069";
    }
}
