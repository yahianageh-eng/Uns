package eg.cairo.tilawa;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.media.MediaMetadataRetriever;
import android.os.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public final class Downloads extends JobService {
    static final int NONE=0, WAIT=1, BUSY=2, PAUSE=3, DONE=4, FAIL=5;
    static final String[] labels={"تنزيل","في الانتظار","جارٍ التنزيل","متوقف مؤقتًا","تم التنزيل","تعذّر التنزيل"};
    static final int JOB=405;
    static final ExecutorService io=Executors.newSingleThreadExecutor();
    static final Object lock=new Object();
    static volatile int active;
    static volatile long revision;
    static volatile HttpURLConnection connection;
    static volatile int token;
    private volatile boolean stopped;
    private Tracks t;
    static SharedPreferences db(Context c){return c.getSharedPreferences("downloads-v4",0);}
    static final class Row {
        int id,state,duration,tries;
        long bytes,total,date,created;
        String error="",tag="";
        Row(Context c,int id){
            this.id=id;
            try{
                JSONObject o=new JSONObject(db(c).getString(""+id,"{}"));
                state=o.optInt("status");bytes=o.optLong("bytes");total=o.optLong("total");
                duration=o.optInt("duration");date=o.optLong("date");created=o.optLong("created");
                error=o.optString("error","");tag=o.optString("validator","");tries=o.optInt("tries");
            }catch(JSONException ignored){}
        }
        int percent(){return state==DONE?100:total>0?(int)Math.min(99,100*bytes/total):0;}
        void save(Tracks t){
            try{
                JSONObject o=new JSONObject().put("id",id).put("reader",Tracks.r(id)).put("name",t.artist(id))
                    .put("edition",Tracks.EDITIONS[Tracks.r(id)]).put("surah",Tracks.s(id)).put("title",t.title(id))
                    .put("path",t.file(id).getPath()).put("url",t.url(id)).put("duration",duration)
                    .put("status",state).put("progress",percent()).put("bytes",bytes).put("total",total)
                    .put("date",date).put("created",created).put("validator",tag).put("tries",tries).put("error",error);
                db(t.ctx).edit().putString(""+id,o.toString()).apply();revision++;
            }catch(JSONException e){throw new IllegalStateException(e);}
        }
        String progress(){
            if(state==FAIL)return error;
            if(state==DONE)return Tracks.time(duration)+"  ·  "+Tracks.bytes(bytes);
            return labels[state]+(total>0?"  \u2066"+percent()+"%\u2069\n\u2066"+Tracks.bytes(bytes)+" / "+Tracks.bytes(total)+"\u2069":
                bytes>0?"  ·  "+Tracks.bytes(bytes):"");
        }
    }
    static List<Row> rows(Context c){
        ArrayList<Row> result=new ArrayList<>();
        for(String key:db(c).getAll().keySet())result.add(new Row(c,Integer.parseInt(key)));
        result.sort(Comparator.comparingLong(r->r.created));return result;
    }
    static void schedule(Context c){
        JobScheduler scheduler=c.getSystemService(JobScheduler.class);
        synchronized(lock){
            if(active!=0||scheduler.getPendingJob(JOB)!=null)return;
            boolean wifi=c.getSharedPreferences("settings",0).getBoolean("wifi",false);
            JobInfo.Builder b=new JobInfo.Builder(JOB,new ComponentName(c,Downloads.class))
                .setPersisted(true).setBackoffCriteria(30000,JobInfo.BACKOFF_POLICY_EXPONENTIAL);
            if(wifi && Build.VERSION.SDK_INT>=28)b.setRequiredNetwork(new android.net.NetworkRequest.Builder()
                .addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
                .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET).build());
            else b.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
            scheduler.schedule(b.build());
        }
    }
    static void restore(Tracks t){
        io.execute(()->{
            boolean queued=false;
            for(Row r:rows(t.ctx)){
                synchronized(lock){
                    r=new Row(t.ctx,r.id);
                    if(r.state==BUSY&&active!=r.id){r.state=WAIT;r.save(t);}
                    if(r.state==DONE&&!t.local(r.id)){r.state=FAIL;r.error="الملف غير موجود";r.save(t);}
                    queued|=r.state==WAIT;
                }
            }
            if(queued)schedule(t.ctx);
        });
    }
    static void add(Tracks t,Collection<Integer> items){
        List<Integer> ids=new ArrayList<>(items);
        io.execute(()->{
            for(int id:ids)synchronized(lock){
                Row r=new Row(t.ctx,id);
                if(r.state==BUSY||r.state==WAIT||r.state==DONE)continue;
                r.state=WAIT;r.created=System.currentTimeMillis();r.error="";r.tries=0;r.save(t);
            }
            schedule(t.ctx);
        });
    }
    static void change(Tracks t,int id,int target){
        synchronized(lock){
            Row r=new Row(t.ctx,id);
            if(r.state==DONE && target!=NONE)return;
            if(active==id)interruptTransfer();
            if(target==NONE){
                if(t.file(id).exists()&&!t.file(id).delete()){r.state=FAIL;r.error="تعذّر حذف الملف";r.save(t);return;}
                t.partial(id).delete();
                db(t.ctx).edit().remove(""+id).apply();revision++;
            }else{r.state=target;r.bytes=t.partial(id).length();r.save(t);}
        }
    }
    static void interruptTransfer(){
        token++;
        HttpURLConnection old=connection;
        if(old!=null)new Thread(old::disconnect).start();
    }
    static void wifiChanged(Tracks t){
        t.ctx.getSystemService(JobScheduler.class).cancel(JOB);
        synchronized(lock){if(active!=0)interruptTransfer();}
        restore(t);
    }
    @Override public boolean onStartJob(JobParameters params){
        t=new Tracks(this);stopped=false;
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("files","تنزيل التلاوات",NotificationManager.IMPORTANCE_LOW));
        new Thread(()->run(params),"surah-transfer").start();return true;
    }
    @Override public boolean onStopJob(JobParameters params){
        stopped=true;
        synchronized(lock){interruptTransfer();}
        getSystemService(NotificationManager.class).cancel(JOB);
        return true;
    }
    private void run(JobParameters params){
        boolean retry=false;
        while(!stopped){
            Row item=null;
            for(Row r:rows(this))if(r.state==WAIT||r.state==BUSY){item=r;break;}
            if(item==null||stopped)break;
            if(!t.online(t.prefs.getBoolean("wifi",false))){retry=true;break;}
            int key;
            synchronized(lock){
                item=new Row(this,item.id);
                if(item.state!=WAIT&&item.state!=BUSY)continue;
                active=item.id;key=++token;item.state=BUSY;item.save(t);
            }
            try{transfer(item,key);}
            catch(Exception e){
                synchronized(lock){
                    if(token==key){
                        item.bytes=t.partial(item.id).length();
                        boolean full=t.folder.getUsableSpace()<10*1024*1024||e instanceof NoRoom;
                        if(!full && ++item.tries<=3){item.state=WAIT;retry=true;}
                        else{item.state=FAIL;item.error=full?"مساحة التخزين غير كافية":"فشل التحقق أو الاتصال • أعد المحاولة";}
                        item.save(t);
                    }
                }
            }finally{
                synchronized(lock){
                    if(key!=token && new Row(this,item.id).state==BUSY){item.state=WAIT;item.save(t);}
                    if(new Row(this,item.id).state==NONE)t.partial(item.id).delete();
                    active=0;connection=null;
                }
            }
            if(retry)break;
        }
        getSystemService(NotificationManager.class).cancel(JOB);
        boolean again=retry;
        new Handler(Looper.getMainLooper()).post(()->{
            if(!stopped){jobFinished(params,again);if(!again)restore(t);}
        });
    }
    static final class NoRoom extends IOException {}
    private void transfer(Row row,int key)throws Exception{
        File part=t.partial(row.id);
        long start=part.length();
        HttpURLConnection c=(HttpURLConnection)new URL(t.url(row.id)).openConnection();
        connection=c;c.setConnectTimeout(12000);c.setReadTimeout(15000);
        c.setRequestProperty("Accept-Encoding","identity");
        if(start>0 && !row.tag.isEmpty()){
            c.setRequestProperty("Range","bytes="+start+"-");c.setRequestProperty("If-Range",row.tag);
        }
        try{
            int code=c.getResponseCode();
            if(code==200)start=0;
            else if(code!=206||!String.valueOf(c.getHeaderField("Content-Range")).startsWith("bytes "+start+"-")){
                if(code==416)part.delete();throw new IOException();
            }
            String tag=c.getHeaderField("ETag");
            if(tag==null||tag.startsWith("W/"))tag=c.getHeaderField("Last-Modified");
            row.tag=tag==null?"":tag;
            row.total=c.getContentLengthLong()>0?start+c.getContentLengthLong():0;
            if(t.folder.getUsableSpace()<Math.max(0,row.total-start)+8388608)throw new NoRoom();
            row.bytes=start;long update=0;
            try(InputStream in=c.getInputStream(); FileOutputStream out=new FileOutputStream(part,start>0)){
                byte[] buf=new byte[65536];int n;
                while((n=in.read(buf))!=-1){
                    if(key!=token||stopped)throw new InterruptedIOException();
                    out.write(buf,0,n);row.bytes+=n;
                    long now=SystemClock.elapsedRealtime();
                    if(now-update>700){
                        if(!t.online(t.prefs.getBoolean("wifi",false)))throw new IOException();
                        if(t.folder.getUsableSpace()<8388608)throw new NoRoom();
                        synchronized(lock){if(key!=token)throw new InterruptedIOException();row.save(t);}
                        notifyProgress(row);update=now;
                    }
                }
                out.getFD().sync();
            }
            // Validate a complete ranged response, not just the last received chunk.
            String range=c.getHeaderField("Content-Range");
            if(code==206 && range!=null && !range.endsWith("/"+part.length()))throw new IOException();
            if(part.length()<1024||row.total>0&&part.length()!=row.total)throw new IOException();
            MediaMetadataRetriever meta=new MediaMetadataRetriever();
            try{
                meta.setDataSource(part.getPath());
                row.duration=Integer.parseInt(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                if(row.duration<=0||!"yes".equals(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)))throw new IOException();
            }catch(Exception bad){part.delete();throw bad;}finally{meta.release();}
            synchronized(lock){
                if(key!=token||stopped)throw new InterruptedIOException();
                if(!part.renameTo(t.file(row.id)))throw new IOException();
                row.date=System.currentTimeMillis();row.total=row.bytes;row.state=DONE;row.save(t);
            }
        }finally{c.disconnect();}
    }
    private void notifyProgress(Row row){
        Intent i=new Intent(this,MainActivity.class).putExtra("dest","downloads");
        PendingIntent open=PendingIntent.getActivity(this,JOB,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        getSystemService(NotificationManager.class).notify(JOB,new Notification.Builder(this,"files")
            .setSmallIcon(R.drawable.download).setContentIntent(open).setContentTitle(t.label(row.id))
            .setContentText(row.progress()).setOnlyAlertOnce(true).setOngoing(true)
            .setProgress(100,row.percent(),row.total<=0).build());
    }
}
