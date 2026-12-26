package eg.cairo.tilawa;

import android.app.*;
import android.content.*;
import android.media.*;
import android.media.session.*;
import android.os.*;
import java.io.*;
import java.net.*;
import java.util.Arrays;
import java.util.Comparator;
import org.json.JSONArray;

public class Radio extends Service {
    static final String TITLE = "إذاعة القرآن الكريم";
    static final String CITY = "من القاهرة";
    static final String STOP = "eg.cairo.tilawa.STOP";
    enum State { IDLE, LOADING, LIVE, PAUSED, ERROR }
    static String title = TITLE, artist = CITY, track = "";
    static State state = State.IDLE;
    static Runnable refresh;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaPlayer player;
    private MediaSession session;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private int attempt;
    private volatile int generation;
    private final java.util.concurrent.atomic.AtomicReference<HttpURLConnection> pending=new java.util.concurrent.atomic.AtomicReference<>();
    private Thread worker;
    private static Radio running;
    static int ayah,song;
    static long deadline;
    static boolean stopAtEnd;
    Tracks library;
    private boolean completedTrack;
    private final Runnable timer=new Runnable(){
        public void run(){
            if(deadline<=0)return;
            long left=deadline-SystemClock.elapsedRealtime();
            if(left<=0){finish(State.IDLE);return;}
            handler.postDelayed(this,Math.min(1000,left));
        }
    };
    static void sleep(int minutes){
        stopAtEnd=minutes<0;
        deadline=minutes>0?SystemClock.elapsedRealtime()+minutes*60000L:0;
        if(running!=null){running.handler.removeCallbacks(running.timer);running.timer.run();}
    }
    static void speed(){
        if(running==null||song==0||state!=State.LIVE)return;
        float rate=running.library.prefs.getFloat("rate",1f);
        try{running.player.setPlaybackParams(new PlaybackParams().setSpeed(rate).setPitch(1f));}
        catch(RuntimeException ignored){}
    }
    void remember(){
        if(song>0&&!completedTrack&&player!=null&&(state==State.LIVE||state==State.PAUSED))
            library.prefs.edit().putInt("pos"+song,time(false)).apply();
    }
    final Runnable checkpoint=new Runnable(){
        public void run(){remember();if(song>0)handler.postDelayed(this,5000);}
    };
    static void skip(int direction){
        if(running!=null&&song>0)running.advance(direction,false);
    }
    private void advance(int direction,boolean automatic){
        int next=library.adjacent(song,direction,automatic);
        if(next==0){if(automatic)finish(State.IDLE);return;}
        onStartCommand(library.intent(next),0,0);
    }
    static boolean repeat;
    private String fallback;
    private JSONArray catalog, names;
    static int duration(){return running==null?0:running.time(true);}
    static int position(){return running==null?0:running.time(false);}
    private int time(boolean length){
        if(player==null || (state!=State.LIVE && state!=State.PAUSED))return 0;
        try{return Math.max(0,length?player.getDuration():player.getCurrentPosition());}
        catch(IllegalStateException e){return 0;}
    }
    static void seek(int value){
        if(running!=null && duration()>0){
            running.player.seekTo(value);
            if(song>0)running.library.prefs.edit().putInt("pos"+song,value).apply();
        }
    }
    static void toggle(){
        if(running==null||running.player==null)return;
        if(state==State.LIVE){running.remember();running.player.pause();running.update(State.PAUSED);}
        else if(state==State.PAUSED){running.player.start();running.update(State.LIVE);speed();}
    }
    private final AudioAttributes attrs = new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    private final BroadcastReceiver unplugged = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) { finish(State.IDLE); }
    };

    public IBinder onBind(Intent i) { return null; }

    public void onCreate() {
        super.onCreate();
        running=this;library=new Tracks(this);
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("radio", TITLE, NotificationManager.IMPORTANCE_LOW));
        audio = getSystemService(AudioManager.class);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs).setOnAudioFocusChangeListener(change -> {
                if (change < 0) finish(State.IDLE);
            }).build();
        session = new MediaSession(this, "Cairo");
        session.setMetadata(new MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, TITLE)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, CITY).build());
        session.setCallback(new MediaSession.Callback() {
            public void onSkipToNext(){skip(1);}
            public void onSkipToPrevious(){skip(-1);}
            public void onSeekTo(long ms){seek((int)ms);}
            public void onStop() { finish(State.IDLE); }
            public void onPause() { if(state==State.LIVE)toggle(); }
            public void onPlay() { if(state==State.PAUSED)toggle(); }
        });
        registerReceiver(unplugged, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
    }

    private void update(State next) {
        state = next;
        if (refresh != null) refresh.run();
        if (next == State.IDLE || next == State.ERROR) return;
        boolean live = next == State.LIVE;
        session.setPlaybackState(new PlaybackState.Builder()
            .setActions((song>0?PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_SEEK_TO:0L) | PlaybackState.ACTION_STOP | (next==State.PAUSED?PlaybackState.ACTION_PLAY:PlaybackState.ACTION_PAUSE))
            .setState(live ? PlaybackState.STATE_PLAYING : next==State.PAUSED?PlaybackState.STATE_PAUSED:PlaybackState.STATE_BUFFERING,
                song>0?position():PlaybackState.PLAYBACK_POSITION_UNKNOWN, live ? (song>0?library.prefs.getFloat("rate",1f):1f) : 0).build());
        session.setActive(true);
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, Radio.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        startForeground(10, new Notification.Builder(this, "radio")
            .setContentTitle(title).setContentText(live ? artist : next==State.PAUSED?"متوقف مؤقتًا":"جارٍ الاتصال…")
            .setContentIntent(open).setSmallIcon(R.drawable.wave).setOngoing(true)
            .addAction(next==State.PAUSED?R.drawable.play:R.drawable.pause,next==State.PAUSED?"تشغيل":"توقف مؤقت",
                PendingIntent.getService(this,2,new Intent(this,Radio.class).setAction("toggle"),PendingIntent.FLAG_IMMUTABLE))
            .addAction(R.drawable.close, "إيقاف", stop)
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken())
                .setShowActionsInCompactView(0,1)).build());
    }

    public int onStartCommand(Intent i, int flags, int id) {
        if(i!=null && "toggle".equals(i.getAction())){toggle();return START_NOT_STICKY;}
        if (i == null || STOP.equals(i.getAction())) finish(State.IDLE);
        else {
            remember();
            clear();
            completedTrack=false;
            song=i.getIntExtra("song",0);
            if(song>0)library.prefs.edit().putInt("lastSong",song).apply();
            else stopAtEnd=false;
            ayah=i.getIntExtra("ayah",0);
            fallback=i.getStringExtra("fallback");
            track = i.getStringExtra("track");
            if (track == null) track = "";
            title = track.isEmpty() ? TITLE : i.getStringExtra("title");
            artist = track.isEmpty() ? CITY : i.getStringExtra("artist");
            session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist).build());
            attempt = 0;
            update(State.LOADING);
            if(deadline>0 && deadline<=SystemClock.elapsedRealtime()){finish(State.IDLE);return START_NOT_STICKY;}
            timer.run();
            if (audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) connect();
            else finish(State.ERROR);
        }
        return START_NOT_STICKY;
    }

    private void connect() {
        final int token = ++generation;
        handler.postDelayed(() -> retry(token), 24000);
        final int id=ayah;
        final String selected = attempt>0 && fallback!=null ? fallback : track;
        worker=new Thread(() -> {
            try {
                String url = id>0 ? cached(selected,token) : selected.isEmpty() ? Stream.resolve() : selected;
                handler.post(() -> prepare(token, url));
            } catch (Exception e) { handler.post(() -> retry(token)); }
        });worker.start();
    }

    private String cached(String url,int token) throws IOException {
        File dir=new File(getCacheDir(),"ayah");
        dir.mkdirs();
        File target=new File(dir,url.substring(url.indexOf("/audio/")+7).replace('/','_'));
        if(target.isFile()){target.setLastModified(System.currentTimeMillis());return target.getPath();}
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setConnectTimeout(5500);c.setReadTimeout(6500);
        File tmp=File.createTempFile("verse",".tmp",dir);
        try{
            if(token!=generation)throw new InterruptedIOException();
            pending.set(c);
            if(c.getResponseCode()!=200)throw new IOException();
            try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(tmp)){
                byte[] buf=new byte[16384];int n;
                while((n=in.read(buf))!=-1){
                    if(token!=generation||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    out.write(buf,0,n);
                }
            }
            if(tmp.length()<64 || (c.getContentLengthLong()>0 && tmp.length()!=c.getContentLengthLong()))throw new IOException();
            try(InputStream in=new FileInputStream(tmp)){
                int first=in.read();
                if(first==255){if((in.read()&224)!=224)throw new IOException();}
                else if(first!='I'||in.read()!='D'||in.read()!='3')throw new IOException();
            }
            if(token!=generation||!tmp.renameTo(target))throw new InterruptedIOException();
            File[] files=dir.listFiles((d,name)->name.endsWith(".mp3"));
            if(files!=null){
                Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
                long bytes=0;
                for(File f:files)if((bytes+=f.length())>64L*1024*1024 && !f.equals(target))f.delete();
            }
            return target.getPath();
        }finally{
            tmp.delete();c.disconnect();pending.compareAndSet(c,null);
        }
    }
    private void completed(){
        if(song>0){
            completedTrack=true;
            library.prefs.edit().remove("pos"+song).apply();
            if(stopAtEnd || (deadline>0&&SystemClock.elapsedRealtime()>=deadline)){finish(State.IDLE);return;}
            advance(1,true);return;
        }
        if(ayah==0){finish(State.IDLE);return;}
        if(repeat){player.seekTo(0);player.start();return;}
        if(ayah==6236||!getSharedPreferences("settings",0).getBoolean("continuous",false)){
            finish(State.IDLE);return;
        }
        if(catalog==null){catalog=MainActivity.asset(this,"mushaf");names=MainActivity.asset(this,"names");}
        JSONArray next=catalog.optJSONArray(ayah);
        String label="سورة "+names.optJSONArray(next.optInt(0)-1).optString(0)+"  ·  الآية "+
            String.format(new java.util.Locale("ar","EG"),"%d",next.optInt(1));
        onStartCommand(new Intent().putExtra("track",track.substring(0,track.lastIndexOf('/')+1)+(ayah+1)+".mp3")
            .putExtra("artist",artist).putExtra("title",label).putExtra("ayah",ayah+1),0,0);
    }
    private void prepare(int token, String url) {
        if (token != generation) return;
        if(song>0)track=url;
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(attrs);
            player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
            player.setOnSeekCompleteListener(p->{if(token==generation && song>0 && (state==State.PAUSED||state==State.LIVE)){remember();update(state);}});
            player.setOnErrorListener((p, what, extra) -> { retry(token); return true; });
            player.setOnCompletionListener(p -> {
                if (token != generation) return;
                if (track.isEmpty()) retry(token);
                else completed();
            });
            player.setOnPreparedListener(p -> {
                if (token != generation) return;
                handler.removeCallbacksAndMessages(null);
                try {
                    if(song>0){
                        int pos=library.prefs.getBoolean("resume",true)?library.prefs.getInt("pos"+song,0):0;
                        if(pos>0 && pos<p.getDuration()-1000)p.seekTo(pos);
                        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,title)
                            .putString(MediaMetadata.METADATA_KEY_ARTIST,artist).putLong(MediaMetadata.METADATA_KEY_DURATION,p.getDuration()).build());
                        handler.postDelayed(checkpoint,5000);
                    }
                    if(deadline>0&&SystemClock.elapsedRealtime()>=deadline){finish(State.IDLE);return;}
                    timer.run();
                    p.start();
                    update(State.LIVE);speed();
                    handler.postDelayed(() -> attempt = 0, 30000);
                } catch (IllegalStateException e) { retry(token); }
            });
            player.setDataSource(url);
            player.prepareAsync();
        } catch (Exception e) { retry(token); }
    }

    private void retry(int token) {
        if (token != generation) return;
        if (ayah>0 || ++attempt > 2) { finish(State.ERROR); return; }
        clear();
        update(State.LOADING);timer.run();
        handler.postDelayed(this::connect, 1500 * attempt);
    }

    private void clear() {
        generation++;
        if(worker!=null){worker.interrupt();worker=null;}
        HttpURLConnection old=pending.getAndSet(null);
        if(old!=null)new Thread(old::disconnect).start();
        handler.removeCallbacksAndMessages(null);
        if (player != null) { player.release(); player = null; }
    }

    private void finish(State end) {
        remember();deadline=0;stopAtEnd=false;
        clear();
        audio.abandonAudioFocusRequest(focus);
        session.setActive(false);
        update(end);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    public void onDestroy() {
        clear();
        audio.abandonAudioFocusRequest(focus);
        unregisterReceiver(unplugged);
        session.release();
        if (state != State.ERROR) update(State.IDLE);
        running=null;
        super.onDestroy();
    }
}
