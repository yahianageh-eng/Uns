package eg.cairo.tilawa;

import android.animation.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

final class Mushaf extends View {
    private final MainActivity a;
    private final Quran q;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Map<Integer,Sheet> cache=new HashMap<>();
    private float downX,downY,offset;
    private boolean dragging;
    private ValueAnimator motion;
    private int width,height;
    static final class Word {
        int id;
        String text;
        float x,w;
        Word(int i,String t){id=i;text=t;}
    }
    static final class Line {
        List<Word> words=new ArrayList<>();
        int title;
        boolean basmala;
        float scale,gap;
    }
    final class Sheet {
        Line[] lines=new Line[16];
        float step,top,em;
        Sheet(int page){
            for(int j=0;j<16;j++)lines[j]=new Line();
            int count=page<=2?8:15;
            step=Math.min((height-a.dp(6))/(float)count,width*.151f);
            top=(height-step*count)/2;
            em=Math.min(width*(a.size==30?.083f:.074f),step*(a.size==20?.485f:.535f));
            for(int id=q.page[page];id<q.page[page+1];id++){
                JSONArray slots=q.row(id).optJSONArray(7);
                int start=slots.optInt(0);
                if(q.n(id)==1){
                    if(q.s(id)==1||q.s(id)==9)lines[start-1].title=q.s(id);
                    else{
                        lines[start-1].basmala=true;
                        if(start>2)lines[start-2].title=q.s(id);
                    }
                }
                String[] tokens=q.text(id).split(" ",-1);
                for(int j=0;j<tokens.length;j++)lines[slots.optInt(j)].words.add(new Word(id,tokens[j]));
                lines[slots.optInt(tokens.length)].words.add(new Word(id,null));
            }
            if(page<604 && lines[15].words.isEmpty() && q.n(q.page[page+1])==1)
                lines[15].title=q.s(q.page[page+1]);
            pen.setTextScaleX(1);pen.setTypeface(q.font);pen.setTextSize(em);
            for(Line l:lines){
                int k=l.words.size();if(k==0)continue;
                float sum=0,available=width*.943f;
                for(Word w:l.words){if(w.text!=null)pen.setTypeface(q.face(w.text));w.w=w.text==null?em*.94f:pen.measureText(w.text);sum+=w.w;}
                float gap=em*.16f;
                boolean shortLine=sum+gap*(k-1)<available*.70f;
                l.scale=shortLine?1:Math.min(1.18f,available/(sum+gap*(k-1)));
                l.gap=shortLine?gap:(available-sum*l.scale)/Math.max(1,k-1);
                float x=(width+sum*l.scale+l.gap*(k-1))*.5f;
                for(Word w:l.words){w.w*=l.scale;x-=w.w;w.x=x;x-=l.gap;}
            }
        }
    }
    Mushaf(MainActivity host){
        super(host);a=host;q=a.q;
        setClickable(true);setFocusable(true);
        setContentDescription("صفحة المصحف. افتح فهرس الآيات للقراءة والاستماع");
        setOnClickListener(v->a.immersive());
    }
    protected void onMeasure(int w,int h){
        int x=MeasureSpec.getSize(w);
        int minH=Math.min(x,a.dp(560))*a.size/16;
        setMeasuredDimension(x,Math.max(minH,MeasureSpec.getSize(h)));
    }
    protected void onSizeChanged(int w,int h,int ow,int oh){width=w;height=h;cache.clear();preload();}
    void preload(){
        if(width==0)return;
        cache.keySet().removeIf(i->Math.abs(q.current-i)>1);
        for(int i=Math.max(1,q.current-1);i<=Math.min(604,q.current+1);i++)
            if(!cache.containsKey(i))cache.put(i,new Sheet(i));
        invalidate();
    }
    protected void onDraw(Canvas canvas){
        if(width==0)return;
        for(Map.Entry<Integer,Sheet> entry:cache.entrySet()){
            float dx=offset+(q.current-entry.getKey())*width;
            if(Math.abs(dx)>=width)continue;
            canvas.save();canvas.translate(dx,0);canvas.clipRect(0,0,width,height);
            drawSheet(canvas,entry.getValue());canvas.restore();
        }
    }
    void drawSheet(Canvas c,Sheet sheet){
        float em=sheet.em;
        for(int i=1;i<=15;i++){
            Line l=sheet.lines[i];
            float y=sheet.top+sheet.step*(i-.5f);
            pen.setStyle(Paint.Style.FILL);pen.setTextAlign(Paint.Align.CENTER);pen.setTextScaleX(1);
            if(l.title>0||l.basmala){
                if(l.title>0){
                    pen.setStyle(Paint.Style.STROKE);pen.setColor(a.border);pen.setStrokeWidth(a.dp(1));
                    for(int b=0;b<=1;b++){
                        float inset=em*(.45f+.1f*b),dy=sheet.step*.43f-b*em*.10f;
                        c.drawRoundRect(inset,y-dy,width-inset,y+dy,em,em,pen);
                    }
                    pen.setStyle(Paint.Style.FILL);
                    for(int side:new int[]{1,-1})rose(c,width*.5f+width*.36f*side,y,em*.23f);
                }
                pen.setTypeface(q.font);pen.setTextSize(em);pen.setColor(l.basmala?a.ink:a.accent);
                c.drawText(l.basmala?q.text(1):"سورة "+a.name(l.title),width/2f,y+em*.23f,pen);
            }
            for(Word w:l.words){
                if(q.selected==w.id){
                    pen.setColor(a.highlight);
                    c.drawRoundRect(w.x-l.gap*.53f,y-sheet.step*.48f,w.x+w.w+l.gap*.53f,y+sheet.step*.48f,em*.12f,em*.12f,pen);
                }
            }
            for(Word w:l.words){
                if(w.text!=null){
                    pen.setTypeface(q.face(w.text));pen.setTextSize(em);pen.setTextScaleX(l.scale);
                    pen.setColor(a.ink);pen.setTextAlign(Paint.Align.LEFT);
                    c.drawText(w.text,w.x,y+em*.26f,pen);
                }else{
                    pen.setTextScaleX(1);
                    float x=w.x+w.w*.5f,r=Math.min(w.w*.49f,em*.435f);
                    rose(c,x,y,r);pen.setColor(a.ink);pen.setTypeface(Typeface.DEFAULT);
                    pen.setTextSize(r*(q.n(w.id)>99?.79f:1f));pen.setTextAlign(Paint.Align.CENTER);
                    c.drawText(a.number(q.n(w.id)),x,y-(pen.ascent()+pen.descent())*.5f,pen);
                }
            }
        }
    }
    private void rose(Canvas c,float x,float y,float r){
        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(Math.max(1f,r*.04f));pen.setColor(a.gold);
        c.drawCircle(x,y,r*.81f,pen);
        c.save();
        for(int k=0;k<12;k++){
            c.drawArc(x-r*.245f,y-r,x+r*.245f,y-r*.55f,198,144,false,pen);
            c.rotate(30,x,y);
        }
        c.restore();pen.setStyle(Paint.Style.FILL);
    }
    int hit(float x,float y){
        Sheet s=cache.get(q.current);
        int i=(int)Math.floor((y-s.top)/s.step)+1;
        if(i>=1 && i<=15){
            Line l=s.lines[i];
            for(Word w:l.words)if(x>=w.x-l.gap/2 && x<=w.x+w.w+l.gap/2)return w.id;
        }
        return 0;
    }
    private void tap(float x,float y){
        int id=hit(x,y);
        if(id==0)performClick();else a.select(id);
    }
    public boolean onTouchEvent(MotionEvent e){
        if(motion!=null && motion.isRunning())return true;
        float dx=e.getX()-downX,dy=e.getY()-downY;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:downX=e.getX();downY=e.getY();dragging=false;return true;
            case MotionEvent.ACTION_MOVE:
                if(Math.abs(dx)>a.dp(7)&&Math.abs(dx)>Math.abs(dy)){
                    dragging=true;getParent().requestDisallowInterceptTouchEvent(true);
                }
                if(dragging){offset=Math.max(-width,Math.min(width,dx));invalidate();}return true;
            case MotionEvent.ACTION_UP:
                if(!dragging && Math.abs(dx)<a.dp(9)&&Math.abs(dy)<a.dp(9)){tap(e.getX(),e.getY());return true;}
                settle(Math.abs(offset)>width*.16f?(offset>0?1:-1):0);return true;
            case MotionEvent.ACTION_CANCEL:settle(0);return true;
        }
        return true;
    }
    void settle(int dir){
        int next=Math.min(604,Math.max(1,q.current+dir));
        motion=ValueAnimator.ofFloat(offset,(next-q.current)*width);
        motion.setDuration(190);
        motion.addUpdateListener(v->{offset=(float)v.getAnimatedValue();invalidate();});
        motion.addListener(new AnimatorListenerAdapter(){
            public void onAnimationEnd(Animator anim){offset=0;a.goPage(next);}
        });motion.start();
    }
    protected void onDetachedFromWindow(){
        if(motion!=null){motion.removeAllListeners();motion.cancel();}
        super.onDetachedFromWindow();
    }
}
