package eg.cairo.tilawa;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.util.*;

final class Library extends Ui {
    final Set<Integer> selected=new LinkedHashSet<>();
    int group,filter=-1,sort;
    boolean manage;
    String query="";
    long seen=-1;
    ListView list;
    TextView stats,selectBtn;
    final Map<Integer,Downloads.Row> rows=new HashMap<>();
    final ArrayList<Integer> ids=new ArrayList<>();
    Library(MainActivity a){super(a);}
    boolean downloads(){return a.page.equals("downloads");}
    boolean favorites(){return a.page.equals("favorites");}
    void add(Collection<Integer> request){
        ArrayList<Integer> jobs=new ArrayList<>(request);if(jobs.isEmpty())return;
        Downloads.add(t,jobs);notifyPermission(70);
        toast("أُضيفت التلاوات إلى قائمة التنزيل");selected.clear();manage=false;
        if(list!=null)reload();
    }
    void remove(Collection<Integer> request){
        ArrayList<Integer> jobs=new ArrayList<>(request);if(jobs.isEmpty())return;
        new AlertDialog.Builder(a).setTitle("حذف التنزيلات؟").setMessage("سيتم حذف "+a.number(jobs.size())+" من التلاوات المحفوظة وملفاتها الجزئية.")
            .setNegativeButton("إلغاء",null).setPositiveButton("حذف",(d,i)->{
                if(jobs.contains(Radio.song)&&a.active()&&Radio.track.startsWith("/"))a.stop();
                Downloads.io.execute(()->{for(int id:jobs)Downloads.change(t,id,Downloads.NONE);});
                selected.clear();manage=false;seen=-1;
            }).show();
    }
    void action(int id){
        Downloads.Row r=new Downloads.Row(a,id);
        if(r.state==Downloads.NONE){add(Collections.singleton(id));return;}
        if(r.state==Downloads.DONE){options(id);return;}
        boolean paused=r.state==Downloads.PAUSE||r.state==Downloads.FAIL;
        menu(t.label(id),new String[]{r.state==Downloads.FAIL?"إعادة المحاولة":paused?"استئناف":"إيقاف مؤقت","إلغاء التنزيل"},i->{
            if(i==1)Downloads.change(t,id,Downloads.NONE);
            else if(paused)add(Collections.singleton(id));
            else Downloads.change(t,id,Downloads.PAUSE);
        });
    }
    void options(int id){
        Downloads.Row r=new Downloads.Row(a,id);
        menu(t.label(id),new String[]{"تشغيل","تشغيل التالي","إضافة إلى قائمة التشغيل",
            r.state==Downloads.DONE?"حذف التنزيل":"إدارة التنزيل","تفاصيل الملف",
            t.list("liked").contains(id)?"إزالة من المفضلة":"إضافة إلى المفضلة"},i->{
            if(i==0)a.listen(Tracks.r(id),Tracks.s(id));
            if(i==1||i==2){t.enqueue(id,i==1);toast("أُضيفت إلى قائمة التشغيل");}
            if(i==3){if(r.state==Downloads.DONE)remove(Collections.singleton(id));else action(id);}
            if(i==4)new AlertDialog.Builder(a).setTitle(t.label(id)).setMessage(r.progress()+"\n"+(r.date>0?new Date(r.date)+"\n"+t.file(id)+"\n":"")+t.url(id)).setPositiveButton("حسنًا",null).show();
            if(i==5){a.player.favorite(id);if(list!=null)reload();}
        });
    }
    void tabs(){
        String[] labels={"القراء","السور","التنزيلات"},routes={"rec","audio","downloads"};
        LinearLayout row=a.line(a.body);
        for(int i=0;i<3;i++){
            int k=i;TextView b=a.button(row,labels[i],()->{a.tab=2;query="";go(routes[k]);});
            b.setPadding(0,0,0,0);b.setTextSize(15);b.setMinHeight(a.dp(43));
            if(a.page.equals(routes[i]))b.setBackground(a.rounded(a.highlight));
        }
    }
    void readers(){
        a.heading("التلاوات");tabs();
        int last=p.getInt("lastSong",0);
        if(last>0)btn("متابعة  ·  "+t.label(last),()->a.listen(Tracks.r(last),Tracks.s(last)));
        for(int i=0;i<a.readers.length();i++){
            int r=i;TextView b=btn(a.rec(i),()->{a.reader=r;query="";go("audio");});
            a.icon(b,R.drawable.headphones,a.gold,false);
        }
    }
    void mount(){
        selected.clear();manage=false;
        a.base.removeView(a.scroll);a.scroll.removeView(a.body);
        list=new ListView(a);list.setDivider(null);list.setVerticalScrollBarEnabled(false);
        a.base.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        list.addHeaderView(a.body,null,false);
        a.heading(downloads()?"التنزيلات":favorites()?"المفضلة":"التلاوات");
        if(!favorites()&&a.tab==2)tabs();
        stats=center(a.body,"",15,a.muted);
        if(downloads()){
            LinearLayout l=a.line(a.body);
            String[] g={"جميع التنزيلات","القراء","قيد التنزيل"};
            for(int i=0;i<3;i++){
                int k=i;TextView b=a.button(l,g[i],()->{
                    if(k==1)reader(r->{filter=r;group=1;go("downloads");});
                    else{filter=-1;group=k;go("downloads");}
                });
                b.setTextSize(14);b.setMinHeight(a.dp(44));b.setPadding(0,0,0,0);if(i==group)b.setBackground(a.rounded(a.highlight));
            }
            if(filter>=0)btn("حذف كل تنزيلات "+a.rec(filter),()->{
                List<Integer> matches=new ArrayList<>();for(int id:rows.keySet())if(Tracks.r(id)==filter)matches.add(id);remove(matches);
            });
        }else if(!favorites())btn("القارئ  ·  "+a.rec(a.reader),()->reader(r->{a.reader=r;go("audio");}));
        EditText field=a.search(a.body,"ابحث باسم السورة");a.icon(field,R.drawable.search,a.gold,false);
        field.setText(query);
        field.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable e){query=e.toString();reload();}
        });
        if(!favorites()){
            LinearLayout controls=a.line(a.body);
            selectBtn=a.button(controls,"",()->{
                if(manage&&!selected.isEmpty()){
                    if(downloads())remove(selected);else add(selected);return;
                }
                manage=!manage;selected.clear();reload();
            });
            if(downloads())a.button(controls,"ترتيب",()->menu("ترتيب حسب",new String[]{"تاريخ التنزيل","ترتيب السور","حجم الملف"},i->{sort=i;reload();}));
            else a.button(controls,"المصحف كاملًا",()->new AlertDialog.Builder(a).setTitle("تنزيل ١١٤ سورة بصوت "+a.rec(a.reader)+"؟")
                .setMessage("قد تستهلك التنزيلات مساحة كبيرة وبيانات الهاتف.").setNegativeButton("إلغاء",null)
                .setPositiveButton("تنزيل",(d,j)->{List<Integer> all=new ArrayList<>();for(int s=1;s<=114;s++)all.add(Tracks.id(a.reader,s));add(all);}).show());
        }
        list.setAdapter(adapter);reload();
    }
    void refreshDownloads(){if(list!=null&&seen!=Downloads.revision)reload();}
    void reload(){
        if(list==null)return;
        seen=Downloads.revision;rows.clear();ids.clear();
        int count=0;long used=0;
        for(Downloads.Row row:Downloads.rows(a)){
            rows.put(row.id,row);used+=row.bytes;
            if(row.state==Downloads.DONE)count++;
        }
        if(downloads()){
            stats.setText(a.number(count)+" سورة مكتملة  ·  "+Tracks.bytes(used)+(filter>=0?"  ·  "+a.rec(filter):""));
            for(Downloads.Row r:rows.values())if((filter<0||Tracks.r(r.id)==filter)&&(group!=2||r.state!=Downloads.DONE))ids.add(r.id);
            ids.sort((x,y)->sort==1?Integer.compare(Tracks.s(x),Tracks.s(y)):Long.compare(sort==2?rows.get(y).bytes:rows.get(y).date,sort==2?rows.get(x).bytes:rows.get(x).date));
        }else{
            stats.setVisibility(View.GONE);
            if(favorites())ids.addAll(t.list("liked"));
            else for(int i=1;i<=114;i++)ids.add(Tracks.id(a.reader,i));
        }
        ids.removeIf(id->!a.clean(t.label(id)).contains(a.clean(query)));
        if(!favorites())selectBtn.setText(!manage?(downloads()?"إدارة التنزيلات":"تحديد سور"):selected.isEmpty()?"إلغاء التحديد":(downloads()?"حذف ":"تنزيل ")+a.number(selected.size()));
        adapter.notifyDataSetChanged();
    }
    final class Cell extends LinearLayout {
        TextView play,details,down,more,cancel;
        Ring ring;
        Cell(){
            super(a);setGravity(Gravity.CENTER_VERTICAL);setPadding(a.dp(6),a.dp(4),a.dp(6),a.dp(4));
            play=icon(this,R.drawable.play,"تشغيل",()->{});
            details=a.text(this,"",16,a.ink);details.setPadding(0,a.dp(8),0,a.dp(8));
            ring=new Ring();addView(ring,a.dp(44),a.dp(44));
            down=icon(this,R.drawable.download,"تنزيل",()->{});
            cancel=icon(this,R.drawable.close,"إلغاء التنزيل",()->{});
            more=icon(this,R.drawable.dots,"خيارات",()->{});
        }
        void bind(int id){
            Downloads.Row r=rows.get(id);int state=r==null?0:r.state;
            boolean chosen=selected.contains(id);
            setBackground(chosen?a.rounded(a.highlight):null);
            a.icon(play,manage?(chosen?R.drawable.check:R.drawable.bookmark):R.drawable.play,a.accent,true);
            String title=a.number(Tracks.s(id))+"  "+a.name(Tracks.s(id));
            details.setTextSize(state==Downloads.BUSY||state==Downloads.WAIT||state==Downloads.PAUSE?14:16);
            details.setText(title+(!a.page.equals("audio")?"\n"+t.artist(id):"")+(state!=0?"\n"+r.progress():""));
            OnClickListener clicked=v->{
                if(!manage)a.listen(Tracks.r(id),Tracks.s(id));
                else{if(!selected.add(id))selected.remove(id);reload();}
            };
            play.setOnClickListener(clicked);details.setOnClickListener(clicked);setOnClickListener(clicked);
            ring.setVisibility(state==Downloads.BUSY?VISIBLE:GONE);ring.percent=r==null?0:r.percent();ring.invalidate();
            ring.setOnClickListener(v->Downloads.change(t,id,Downloads.PAUSE));
            down.setVisibility(state==Downloads.BUSY?GONE:VISIBLE);
            a.icon(down,state==Downloads.DONE?R.drawable.check:state==Downloads.PAUSE?R.drawable.play:state==Downloads.WAIT?R.drawable.pause:state==Downloads.FAIL?R.drawable.repeat:R.drawable.download,a.gold,true);
            down.setContentDescription(Downloads.labels[state]);down.setOnClickListener(v->action(id));
            cancel.setVisibility(state==Downloads.BUSY||state==Downloads.WAIT?VISIBLE:GONE);
            cancel.setOnClickListener(v->Downloads.change(t,id,Downloads.NONE));
            more.setOnClickListener(v->options(id));
        }
    }
    final class Ring extends View {
        int percent;Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        Ring(){super(a);setContentDescription("إيقاف مؤقت");}
        protected void onDraw(Canvas c){
            float d=getWidth()/2f,r=d*.74f;
            pen.setStrokeWidth(a.dp(2));pen.setStyle(Paint.Style.STROKE);pen.setColor(a.highlight);c.drawCircle(d,d,r,pen);
            pen.setColor(a.gold);c.drawArc(d-r,d-r,d+r,d+r,-90,percent*3.6f,false,pen);
            for(int x:new int[]{-1,1})c.drawLine(d+x*d*.15f,d*.73f,d+x*d*.15f,d*1.27f,pen);
        }
    }
    final BaseAdapter adapter=new BaseAdapter(){
        public int getCount(){return Math.max(1,ids.size());}
        public Object getItem(int i){return ids.isEmpty()?null:ids.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View v,ViewGroup parent){
            if(ids.isEmpty()){
                LinearLayout box=a.column();box.setPadding(0,a.dp(40),0,a.dp(32));
                boolean empty=downloads()&&rows.isEmpty();
                TextView title=center(box,empty?"لا توجد تلاوات محملة بعد":favorites()?"لا توجد تلاوات مفضلة":"لا توجد نتائج",20,a.accent);
                a.icon(title,R.drawable.headphones,a.gold,true);
                if(empty)center(box,"يمكنك تحميل التلاوات للاستماع إليها دون اتصال بالإنترنت",16,a.muted);
                a.button(box,"تصفح التلاوات",()->{a.tab=2;query="";go("rec");});return box;
            }
            Cell c=v instanceof Cell?(Cell)v:new Cell();c.bind(ids.get(i));return c;
        }
    };
}
