package eg.cairo.tilawa;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.JSONArray;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {
    static final int GOLD=0xffffda98, NIGHT=0xff052722;
    int ink,accent,panel,bg,muted,size;
    SharedPreferences prefs;
    LinearLayout body,base;
    ScrollView scroll;
    TextView radio;
    Tracks tracks;
    PlayerUi player;
    SettingsUi settingsUi;
    Adhkar adhkar;
    Library library;
    boolean visible;
    final Handler updates=new Handler(Looper.getMainLooper());
    final Runnable pulse=new Runnable(){
        public void run(){
            if(!visible)return;
            if(active()||player.full!=null)player.tick();
            library.refreshDownloads();
            if(active()||library.list!=null||player.full!=null)updates.postDelayed(this,500);
        }
    };
    void startPulse(){updates.removeCallbacks(pulse);if(visible)updates.post(pulse);}
    void route(Intent i){
        String dest=i.getStringExtra("dest");
        if(dest==null)return;
        if(dest.equals("downloads"))tab=2;
        else if(dest.equals("read"))tab=1;
        else if(Arrays.asList(Reminders.DEST).contains(dest))tab=3;
        else return;
        if(player.full!=null)player.full.dismiss();if(sheet!=null)sheet.dismiss();
        i.removeExtra("dest");show(dest);
    }
    protected void onNewIntent(Intent i){super.onNewIntent(i);route(i);}
    public void onRequestPermissionsResult(int request,String[] names,int[] result){
        super.onRequestPermissionsResult(request,names,result);
        if(request==70||request>=80&&request<85){
            if(result.length==0||result[0]!=android.content.pm.PackageManager.PERMISSION_GRANTED){
                if(request>=80){int k=request-80;prefs.edit().putBoolean("rem"+k,false).apply();Reminders.schedule(this,k);}
                Toast.makeText(this,"الإشعارات غير مفعّلة. يمكنك السماح بها من إعدادات الجهاز.",Toast.LENGTH_LONG).show();
            }
            if(page.equals("alerts"))settingsUi.refresh();
        }
    }
    JSONArray names,readers;
    String page="home";
    int reader=0,book=1;

    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    JSONArray data(String name){return asset(this,name);}
    static JSONArray asset(Context host,String name){
        try(InputStream in=host.getAssets().open(name+".json"); ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[16384];
            int n;
            while((n=in.read(buf))!=-1) out.write(buf,0,n);
            return new JSONArray(out.toString("UTF-8"));
        }catch(Exception e){throw new IllegalStateException(name,e);}
    }
    String name(int i){return names.optJSONArray(i-1).optString(0);}
    String rec(int i){return readers.optJSONArray(i).optString(0);}
    String number(int i){return String.format(new Locale("ar","EG"),"%d",i);}
    public void onCreate(Bundle state){
        super.onCreate(state);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        prefs=getSharedPreferences("settings",0);
        names=data("names"); readers=data("readers");
        q=new Quran(this);
        tracks=new Tracks(this);player=new PlayerUi(this);library=new Library(this);settingsUi=new SettingsUi(this);adhkar=new Adhkar(this);
        reader=prefs.getInt("reader",0);
        Downloads.restore(tracks);
        book=prefs.getInt("book",1);
        if(state!=null){
            tab=state.getInt("tab");q.selected=state.getInt("selected");page=state.getString("page","home");
            reader=state.getInt("reader");
            history=state.getStringArray("history");positions=state.getIntArray("positions");
            audioQuery=state.getString("audioQuery","");indexQuery=state.getString("indexQuery","");

        }
        show(page);route(getIntent());
        if(state!=null){
            if(library.list!=null)library.list.setSelection(positions[tab]);else scroll.post(()->scroll.scrollTo(0,positions[tab]));
            if(state.getBoolean("sheet") && q.selected>0){
                sheet=new AyahDialog(this);sheet.setOnDismissListener(d->{sheet=null;sync();});
                sheet.show();sheet.fill();
            }
        }
    }
    protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        positions[tab]=scroll.getScrollY();history[tab]=page;
        b.putStringArray("history",history);b.putIntArray("positions",positions);
        b.putBoolean("sheet",sheet!=null);b.putString("audioQuery",audioQuery);b.putString("indexQuery",indexQuery);
        b.putInt("tab",tab);b.putInt("selected",q.selected);b.putString("page",page); b.putInt("reader",reader);

    }
    protected void onStart(){
        super.onStart();visible=true;Radio.refresh=this::sync;
        if(Radio.ayah>0 && active() && prefs.getBoolean("continuous",false)){
            focusVerse(Radio.ayah);
            if(sheet!=null)sheet.fill();
        }
        sync();
    }
    protected void onStop(){
        visible=false;updates.removeCallbacks(pulse);Radio.refresh=null;
        if(!isChangingConfigurations()&&active()&&!prefs.getBoolean("background",true))stop();
        super.onStop();
    }
    boolean active(){return Radio.state==Radio.State.PAUSED || Radio.state==Radio.State.LIVE || Radio.state==Radio.State.LOADING;}
    void stop(){startService(new Intent(this,Radio.class).setAction(Radio.STOP));}
    void play(String url,String title,String artist){
        if(active() && Radio.track.equals(url)){stop();return;}
        startForegroundService(new Intent(this,Radio.class).putExtra("track",url)
            .putExtra("title",title).putExtra("artist",artist));
    }
    void listen(int r,int s){
        int id=Tracks.id(r,s);
        if(Radio.song==id&&active()){player.open();return;}
        startForegroundService(tracks.intent(id));
    }
    GradientDrawable rounded(int color){
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(17));return d;
    }
    LinearLayout line(LinearLayout parent){
        LinearLayout l=new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(l,-1,-2);return l;
    }
    TextView text(LinearLayout parent,String value,int sp,int color){
        TextView t=new TextView(this);
        t.setText(value); t.setTextColor(color); t.setTextSize(sp);
        t.setGravity(Gravity.CENTER_VERTICAL|Gravity.START); t.setTextDirection(View.TEXT_DIRECTION_RTL);
        t.setPadding(dp(10),dp(7),dp(10),dp(7));
        LinearLayout.LayoutParams lp=parent.getOrientation()==LinearLayout.HORIZONTAL?
            new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(dp(4),dp(4),dp(4),dp(4)); parent.addView(t,lp);return t;
    }
    TextView button(LinearLayout parent,String label,Runnable task){
        TextView t=text(parent,label,17,ink);
        t.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33a67c45),rounded(panel),null));
        t.setMinHeight(dp(53));t.setGravity(Gravity.CENTER);
        t.setOnClickListener(v->task.run()); t.setFocusable(true);
        return t;
    }
    void heading(String s){text(body,s,20,accent).setTypeface(Typeface.DEFAULT_BOLD);}
    void note(String s){text(body,s,15,muted);}
    Quran q;
    Mushaf readerView;
    AyahDialog sheet;
    TextView topName,part,foot;
    LinearLayout nav,top,footer;
    int gold,border,highlight;
    boolean hidden;
    int tab;
    String audioQuery="",indexQuery="";
    final String[] roots={"home","read","rec","zikr","more"};
    String[] history=roots.clone();
    int[] positions=new int[5];
    HashMap<String,Integer> counts=new HashMap<>();
    int pendingAyah;
    protected void onDestroy(){
        if(sheet!=null)sheet.dismiss();
        if(player.full!=null)player.full.dismiss();
        if(player.queueDialog!=null)player.queueDialog.dismiss();
        if(player.timer!=null)player.timer.dismiss();
        super.onDestroy();
    }
    void sync(){
        boolean err=Radio.state==Radio.State.ERROR;
        if(radio!=null)radio.setText(active()&&Radio.track.isEmpty()?"إيقاف الإذاعة":"تشغيل الإذاعة");
        boolean verseAudio=Radio.ayah>0;
        boolean modal=sheet!=null&&sheet.isShowing();
        if(modal && verseAudio){
            if(Radio.ayah!=q.selected && Radio.state==Radio.State.LOADING && pendingAyah==0){
                focusVerse(Radio.ayah);sheet.fill();
            }
            sheet.status();
        }
        if(!modal && verseAudio && Radio.state==Radio.State.LOADING && pendingAyah==0 && prefs.getBoolean("continuous",false)){
            focusVerse(Radio.ayah);
        }
        if(Radio.ayah==pendingAyah)pendingAyah=0;
        player.sync();startPulse();
    }
    void playVerse(){
        int id=q.selected;
        pendingAyah=id;
        startForegroundService(new Intent(this,Radio.class).putExtra("ayah",id)
            .putExtra("title",q.label(id)).putExtra("artist",q.rec()).putExtra("track",q.url(id)));
    }
    void focusVerse(int id){
        q.selected=id;
        if(q.current!=q.p(id)){if(readerView!=null)goPage(q.p(id));else q.move(q.p(id));}
        if(readerView!=null){readerView.invalidate();header();}
    }
    void select(int id){openVerse(id,prefs.getBoolean("versePlay",true));}
    void openVerse(int id,boolean autoplay){
        if(id<1||id>6236)return;
        focusVerse(id);
        if(sheet==null){
            sheet=new AyahDialog(this);
            sheet.setOnDismissListener(d->{sheet=null;sync();});
            sheet.show();
        }
        sheet.fill();if(autoplay)playVerse();sync();
    }
    void chooseVoice(){
        Dialog d=new Dialog(this);
        LinearLayout col=column();
        col.setBackground(rounded(bg));col.setPadding(dp(12),dp(12),dp(12),dp(12));
        text(col,"قارئ الآيات",21,accent);
        EditText search=search(col,"ابحث باسم القارئ");
        ScrollView sv=new ScrollView(this);col.addView(sv,-1,-2);
        LinearLayout list=column();sv.addView(list);
        ArrayList<TextView> items=new ArrayList<>();
        for(int i=0;i<q.voices.length();i++){
            int k=i;
            TextView t=button(list,q.voices.optJSONArray(i).optString(0),()->{
                q.voice=k;prefs.edit().putInt("voice",k).apply();d.dismiss();
                if(sheet!=null)openVerse(q.selected,true);else if(page.equals("settings")||page.equals("reading")||page.equals("more"))settingsUi.refresh();
            });
            if(i==q.voice){icon(t,R.drawable.check,gold,false);t.setTextColor(accent);}
            items.add(t);
        }
        filter(search,items);d.setContentView(col);d.show();
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.getWindow().setLayout((int)(getResources().getDisplayMetrics().widthPixels*.92),-2);
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
    LinearLayout column(){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);return l;
    }
    void icon(TextView t,int res,int color,boolean above){
        Drawable d=getDrawable(res).mutate();d.setTint(color);
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(above?null:d,above?d:null,null,null);
        t.setCompoundDrawablePadding(dp(3));
    }
    TextView tool(LinearLayout l,int res,String label,Runnable onTap){
        TextView t=button(l,"",onTap);
        t.setBackground(null);t.setContentDescription(label);t.setPadding(0,0,0,0);t.setMinHeight(dp(44));
        t.setLayoutParams(new LinearLayout.LayoutParams(0,dp(46),1));
        t.setTextSize(0);t.setPadding(0,dp(11),0,0);icon(t,res,accent,true);return t;
    }
    void switchTab(int i){
        history[tab]=page;positions[tab]=library.list!=null?library.list.getFirstVisiblePosition():scroll.getScrollY();
        boolean same=tab==i;tab=i;
        if(same)positions[i]=0;
        show(same?roots[i]:history[i]);
        if(library.list!=null)library.list.setSelection(positions[tab]);else scroll.post(()->scroll.scrollTo(0,positions[tab]));
    }
    void bottom(){
        nav=line(base);nav.setBackgroundColor(bg);
        String[] titles={"الإذاعة","المصحف","التلاوات","الأذكار","المزيد"};
        int[] icons={R.drawable.station,R.drawable.book,R.drawable.headphones,R.drawable.beads,R.drawable.grid};
        for(int i=0;i<5;i++){
            final int k=i;
            TextView b=button(nav,titles[i],()->switchTab(k));
            b.setTextSize(12);b.setTextColor(i==tab?accent:muted);b.setSelected(i==tab);
            b.setPadding(0,dp(6),0,dp(4));b.setMinHeight(dp(54));
            b.setBackground(i==tab?rounded(highlight):null);
            icon(b,icons[i],i==tab?gold:muted,true);
        }
    }
    void show(String next){
        library.list=null;page=next;radio=null;readerView=null;hidden=false;
        int appearance=prefs.getInt("appearance",prefs.getBoolean("light",true)?0:1);
        boolean light=appearance==0||appearance==2&&(getResources().getConfiguration().uiMode&48)!=32;
        size=prefs.getInt("size",24);
        ink=light?0xff11100d:0xfff9ecda;accent=light?0xff79502c:0xffe4bf88;
        panel=light?0xfffaF0de:0xff332e26;bg=light?0xfffdf6e8:0xff201d19;
        muted=light?0xff805e39:0xffd1b897;gold=light?0xffa67c45:0xffdeb97e;
        border=light?0xffc9a878:0xff9c835e;highlight=light?0xffeeddb9:0xff584329;
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        getWindow().getDecorView().setSystemUiVisibility(light?View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0);
        base=column();base.setBackgroundColor(bg);
        base.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;
        });
        if(!Arrays.asList(roots).contains(page)&&!(tab==2&&(page.equals("audio")||page.equals("downloads")))){
            TextView back=button(base,"رجوع",this::onBackPressed);
            back.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);back.setBackground(null);back.setMinHeight(dp(40));
            icon(back,R.drawable.prev,accent,false);
        }
        scroll=new ScrollView(this);scroll.setFillViewport(true);
        body=column();body.setPadding(dp(11),dp(6),dp(11),dp(16));
        if(page.equals("read"))reader();
        else{
            base.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));scroll.addView(body,-1,-2);
            content();
        }
        player.attach();
        bottom();setContentView(base);sync();
        if(page.equals("read")&&prefs.getBoolean("immersive",false))immersive();
        base.setAlpha(.65f);base.animate().alpha(1).setDuration(135);
    }
    void reader(){
        top=line(base);
        topName=button(top,"",this::verseList);
        topName.setLayoutParams(new LinearLayout.LayoutParams(0,dp(48),1));
        topName.setBackground(null);topName.setPadding(dp(4),0,dp(8),0);
        topName.setTextColor(accent);topName.setTextSize(16);topName.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        topName.setSingleLine(true);icon(topName,R.drawable.next,gold,false);
        TextView grid=tool(top,R.drawable.grid,"فهرس المصحف",()->show("index"));
        grid.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout left=line(top);left.setLayoutParams(new LinearLayout.LayoutParams(0,dp(48),1));
        part=button(left,"",()->show("parts"));part.setTextSize(14);part.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        part.setTextColor(accent);part.setPadding(0,0,0,0);part.setBackground(null);
        TextView mark=tool(left,R.drawable.bookmark,"حفظ علامة",()->bookmark(q.selected>0&&q.p(q.selected)==q.current?q.selected:q.page[q.current]));
        mark.setLayoutParams(new LinearLayout.LayoutParams(dp(44),dp(46)));
        base.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        readerView=new Mushaf(this);scroll.addView(readerView,-1,-2);
        footer=line(base);
        tool(footer,R.drawable.prev,"الصفحة السابقة",()->goPage(q.current-1));
        tool(footer,R.drawable.headphones,"استمع للسورة كاملة",()->listen(prefs.getInt("reader",0),q.s(q.page[q.current])));
        foot=button(footer,"",()->show("pages"));
        foot.setLayoutParams(new LinearLayout.LayoutParams(0,dp(32),3.3f));
        GradientDrawable frame=rounded(panel);frame.setStroke(dp(1),border);
        foot.setMinHeight(0);foot.setPadding(0,0,0,0);foot.setBackground(frame);foot.setTextSize(14);foot.setTextColor(accent);
        tool(footer,R.drawable.next,"الصفحة التالية",()->goPage(q.current+1));
        header();
    }
    void header(){
        int first=q.page[q.current];
        topName.setText(name(q.s(first)));part.setText("الجزء "+number(q.row(first).optInt(3)));
        foot.setText(q.footer());
        int target=q.selected>0&&q.p(q.selected)==q.current?q.selected:first;
        ((LinearLayout)top.getChildAt(2)).getChildAt(1).setBackground(q.saved(target)?rounded(highlight):null);
    }
    void goPage(int p){
        if(p<1||p>604||readerView==null)return;
        q.move(p);readerView.preload();header();scroll.scrollTo(0,0);
    }
    void immersive(){
        hidden=!hidden;
        for(View v:new View[]{nav,top,footer})v.setVisibility(hidden?View.GONE:View.VISIBLE);
        sync();
    }
    void bookmark(int id){
        q.mark(id);Toast.makeText(this,q.saved(id)?"حُفظت العلامة":"أزيلت العلامة",Toast.LENGTH_SHORT).show();
        if(readerView!=null)header();
    }
    void verseList(){
        int start=q.page[q.current],end=q.page[q.current+1];
        String[] items=new String[end-start];
        for(int i=start;i<end;i++)items[i-start]=q.label(i);
        new AlertDialog.Builder(this).setTitle("آيات الصفحة").setItems(items,(d,k)->select(start+k))
            .setPositiveButton("انتقال إلى آية", (d,k)->pickVerse(q.s(start))).show();
    }
    void pickVerse(int s){
        NumberPicker picker=new NumberPicker(this);
        picker.setMinValue(1);picker.setMaxValue(q.sura[s+1]-q.sura[s]);picker.setWrapSelectorWheel(false);
        new AlertDialog.Builder(this).setTitle("سورة "+name(s)+"  ·  رقم الآية").setView(picker)
            .setPositiveButton("انتقال",(d,k)->{picker.clearFocus();jump(q.sura[s]+picker.getValue()-1);})
            .setNegativeButton("إلغاء",null).show();
    }
    void jump(int id){
        if(tab!=1){history[tab]=page;positions[tab]=scroll.getScrollY();}
        q.selected=page.equals("pages")?0:id;q.move(q.p(id));tab=1;history[1]="read";show("read");
    }
    void content(){
        switch(page){
            case "home":home();break;
            case "rec":library.readers();break;
            case "downloads":case "favorites":case "audio":library.mount();break;
            case "index":case "marks":case "parts":case "pages":index();break;
            case "settings":case "reading":settingsUi.settings();break;
            case "alerts":settingsUi.alerts();break;
            case "songs":songs();break;
            case "more":
                heading("المزيد");
                button(body,"التنزيلات",()->show("downloads"));
                button(body,"المفضلة",()->show("favorites"));
                button(body,"قائمة التشغيل",player::queue);
                button(body,"العلامات المرجعية",()->show("marks"));
                button(body,"التواشيح والابتهالات",()->show("songs"));
                button(body,"التنبيهات والتذكيرات",()->show("alerts"));
                button(body,"الإعدادات",()->show("settings"));
                button(body,"المصادر والمراجع",()->show("sources"));
                button(body,"حول التطبيق",()->show("about"));
                button(body,"اختيار قارئ الآيات  ·  "+q.rec(),this::chooseVoice);
                button(body,"إعدادات القراءة",()->show("reading"));break;
            case "sources":sources();break;
            case "about":settingsUi.about();break;
            case "zikr":adhkar.grid();break;
            default:adhkar.read();
        }
    }
    public void onBackPressed(){
        if(hidden){immersive();return;}
        if(page.equals(roots[tab])){
            if(tab==0)finish();else switchTab(0);
        }else show(roots[tab]);
    }
    void home(){
        body.addView(new Skyline(this),-1,dp(200));
        TextView t=text(body,Radio.TITLE,26,ink);t.setGravity(Gravity.CENTER);t.setTypeface(Typeface.SERIF,Typeface.BOLD);
        text(body,"من القاهرة  •  بث مباشر",17,accent).setGravity(Gravity.CENTER);
        radio=button(body,"",()->play("",Radio.TITLE,Radio.CITY));
        radio.setBackground(rounded(highlight));radio.setTextColor(accent);
        button(body,"متابعة القراءة  ·  "+name(q.s(q.page[q.current]))+"  |  "+number(q.current),()->{tab=1;show("read");});
        button(body,"فهرس المصحف والتفسير",()->{tab=1;show("index");});
    }

    String clean(String s){return s.replaceAll("[أإآٱ]","ا").replaceAll("[ًٌٍَُِّْـ ]","").replace('ة','ه');}
    EditText search(LinearLayout col,String hint){
        EditText query=new EditText(this);query.setHint(hint);query.setHintTextColor(muted);
        query.setTextColor(ink);query.setSingleLine(true);col.addView(query,-1,-2);return query;
    }
    void filter(EditText field,ArrayList<TextView> items){
        field.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable e){
                for(TextView t:items)t.setVisibility(clean(t.getText().toString()).contains(clean(e.toString()))?View.VISIBLE:View.GONE);
            }
        });
    }
    void index(){
        boolean audio=page.equals("audio");
        heading(audio?rec(reader):"فهرس المصحف");
        if(!audio){
            LinearLayout tabs=line(body);
            String[] keys={"index","parts","pages","marks"},titles={"السور","الأجزاء","الصفحات","العلامات"};
            for(int i=0;i<4;i++){
                int k=i;TextView t=button(tabs,titles[i],()->show(keys[k]));
                t.setPadding(0,0,0,0);t.setTextSize(14);
                if(page.equals(keys[i]))t.setBackground(rounded(highlight));
            }
        }
        if(page.equals("pages")){
            EditText value=search(body,"رقم الصفحة من ١ إلى ٦٠٤");
            value.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            button(body,"انتقال",()->{
                try{int p=Integer.parseInt(value.getText().toString());if(p>=1&&p<=604){jump(q.page[p]);return;}}
                catch(NumberFormatException ignored){}
                value.setError("أدخل رقمًا من ١ إلى ٦٠٤");
            });
            button(body,"آخر صفحة  ·  "+number(q.current),()->jump(q.page[q.current]));return;
        }
        if(page.equals("parts")){
            for(int i=1;i<=30;i++){
                int id=q.juz[i];button(body,"الجزء "+number(i)+"   ·   "+name(q.s(id))+"   ·   ص "+number(q.p(id)),()->jump(id));
            }return;
        }
        if(page.equals("marks")){
            if(q.marks().isEmpty())note("اضغط على علامة الحفظ في المصحف لإضافة أول علامة.");
            ArrayList<Integer> saved=new ArrayList<>();
            for(String key:q.marks())saved.add(Integer.parseInt(key));Collections.sort(saved);
            for(int id:saved){
                LinearLayout row=line(body);
                button(row,q.label(id)+"  ·  ص "+number(q.p(id)),()->jump(id));
                tool(row,R.drawable.close,"إزالة العلامة",()->{bookmark(id);show(page);})
                    .setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(48)));
            }return;
        }
        EditText field=search(body,"ابحث باسم السورة");ArrayList<TextView> items=new ArrayList<>();
        for(int i=1;i<=114;i++){
            int s=i,id=q.sura[i];
            TextView t=button(body,number(i)+"   "+name(i)+"   ·   "+(q.row(id).optInt(6)==1?"مكية":"مدنية")+"   ·   "+
                number(q.sura[i+1]-id)+" آية   ·   ص "+number(q.p(id)),()->{if(audio)listen(reader,s);else jump(id);});
            t.setTextSize(15);t.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);items.add(t);
        }
        filter(field,items);
        field.setText(audio?audioQuery:indexQuery);
        field.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable e){if(audio)audioQuery=e.toString();else indexQuery=e.toString();}
        });
    }
    void sources(){
        heading("المصادر والمراجع");
        note("الأذكار الإضافية من حصن المسلم. ملفات التنزيل الشخصية من MP3Quran.");
        button(body,"حصن المسلم",()->open("https://www.hisnmuslim.com"));
        button(body,"المكتبة الصوتية للقرآن الكريم",()->open("https://www.mp3quran.net/ar"));
        note("نص المصحف من Quran JSON 3.1.2 برخصة CC BY-SA 4.0. التخطيط من Quran.com وحدود الصفحات والتلاوات المفردة من AlQuran Cloud. خط أميري قرآن وخط نوتو نسخ برخصة SIL OFL 1.1.");
        note("المختصر لمركز تفسير وتيسير الكريم الرحمن للسعدي عبر Tafsir API. السور من Quran.com وMP3Quran. إذاعة القاهرة عبر Radiojar.");
        button(body,"مصدر نص القرآن",()->open("https://github.com/risan/quran-json"));
        button(body,"ترخيص النص",()->open("https://creativecommons.org/licenses/by-sa/4.0/"));
        button(body,"مصدر التفاسير",()->open("https://github.com/spa5k/tafsir_api"));
        button(body,"دليل الواجهات",()->open("https://github.com/alihmada/Islamic-APIs"));
    }

    void open(String url){
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
        catch(ActivityNotFoundException e){Toast.makeText(this,"تعذّر فتح الرابط على هذا الجهاز",Toast.LENGTH_LONG).show();}
    }
    void songs(){
        heading("تواشيح وابتهالات");
        note("اختر التسجيل لفتحه على يوتيوب");
        String[][] links={{"مولاي  •  سيد النقشبندي","J5K-9tTy54Y"},{"جل المنادي  •  نصر الدين طوبار","cfYYSPyXzvQ"},
            {"ماشي بنور الله  •  سيد النقشبندي","rRF-QoAAe_Y"},{"يا مالك الملك  •  نصر الدين طوبار","s_iUhn9I_ms"},
            {"ساعة من ابتهالات النقشبندي","euLgHFCx8eQ"}};
        for(String[] link:links)button(body,link[0]+"  ↗",()->{
            if(active())stop();open("https://www.youtube.com/watch?v="+link[1]);
        });
    }
    static class Skyline extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Skyline(Context context) { super(context); }
        protected void onDraw(Canvas c) {
            float scale = Math.min(getWidth()/240f,getHeight()/224f);
            c.translate(getWidth()/2f,getHeight()/2f);
            c.scale(scale,scale);
            p.setColor(GOLD);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1);
            c.drawCircle(0,0,109,p);
            p.setStyle(Paint.Style.FILL);
            Path disk = new Path();
            disk.addCircle(0,0,103,Path.Direction.CW);
            c.clipPath(disk);
            p.setShader(new LinearGradient(0,-103,0,90, new int[]{0xff083837,0xff388879,0xffedb76b},null,Shader.TileMode.CLAMP));
            c.drawPaint(p);
            p.setShader(null);
            p.setColor(GOLD);
            java.util.Random random = new java.util.Random(42);
            for(int i=0;i<64;i++) c.drawCircle(random.nextInt(202)-101,random.nextInt(105)-103,i%5==0?1.2f:.6f,p);
            Path moon = new Path(), shadow = new Path();
            moon.addCircle(-15,-62,18,Path.Direction.CW);
            shadow.addCircle(-8,-69,17,Path.Direction.CW);
            moon.op(shadow,Path.Op.DIFFERENCE);
            c.drawPath(moon,p);
            for(int side : new int[]{-1,1}) {
                c.save();
                c.scale(side,1);
                p.setColor(0xff206056);
                c.drawCircle(76,45,24,p);
                c.drawRect(50,45,105,90,p);
                p.setColor(NIGHT);
                c.drawRect(52,-25,64,85,p);
                c.drawRect(54,-46,62,-25,p);
                c.drawOval(54,-55,62,-42,p);
                c.drawRect(57.4f,-63,58.6f,-45,p);
                c.drawRect(49,-26,67,-22,p);
                c.drawRect(50,-3,66,1,p);
                p.setColor(GOLD);
                c.drawRect(56.8f,-41,59.2f,-32,p);
                c.drawRect(50,0,66,1,p);
                c.restore();
            }
            p.setColor(NIGHT);
            c.drawRect(-105,49,105,105,p);
            Path dome = new Path();
            dome.moveTo(-38,47);
            dome.cubicTo(-46,10,-12,7,0,-15);
            dome.cubicTo(12,7,46,10,38,47);
            c.drawPath(dome,p);
            c.drawRect(-38,45,38,54,p);
            c.drawRect(-1,-29,1,-10,p);
            p.setColor(GOLD);
            c.drawCircle(0,-26,2.3f,p);
            c.drawRect(-38,44,38,45,p);
            for(int x=-60;x<=60;x+=15) {
                c.drawRoundRect(x-3,58,x+3,74,3,3,p);
            }
        }
    }
}
