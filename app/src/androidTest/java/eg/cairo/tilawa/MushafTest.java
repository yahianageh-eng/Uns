package eg.cairo.tilawa;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.test.ActivityInstrumentationTestCase2;
import android.view.View;

@SuppressWarnings("deprecation")
public class MushafTest extends ActivityInstrumentationTestCase2<MainActivity> {
    public MushafTest(){super(MainActivity.class);}
    public void testPagesAndVerseTargets() throws Throwable {
        MainActivity a=getActivity();
        runTestOnUiThread(()->{
            Quran q=a.q;
            int initial=q.current;
            Mushaf view=new Mushaf(a);
            view.measure(View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1320,View.MeasureSpec.EXACTLY));
            view.layout(0,0,720,view.getMeasuredHeight());
            Bitmap bmp=Bitmap.createBitmap(720,view.getHeight(),Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(bmp);
            try {
                int previous=0;
                for(int p=1;p<=604;p++){
                    q.current=p;
                    Mushaf.Sheet sheet=view.new Sheet(p);
                    if(p==306)view.preload();
                    for(int l=1;l<=15;l++){
                        for(Mushaf.Word w:sheet.lines[l].words){
                            assertTrue(w.x>=0 && w.x+w.w<=720);
                            assertEquals(p,q.p(w.id));
                            if(p==306)assertEquals(w.id,view.hit(w.x+w.w/2,sheet.top+(l-.5f)*sheet.step));
                            assertEquals(previous+1,w.id);
                            if(w.text==null)previous++;
                        }
                    }
                    if(p==306||p==1||p==604){
                        view.preload();view.draw(canvas);
                    }
                }
                assertEquals(6236,previous);
                assertEquals(2262,q.page[306]);assertEquals(2276,q.page[307]);
                for(int id=2262;id<2276;id++){
                    assertEquals(19,q.s(id));
                    assertEquals(id-2250,q.n(id));
                    assertTrue(q.tafsir(id,1).length()>0);
                    assertTrue(q.tafsir(id,2).length()>0);
                    assertTrue(q.url(id).endsWith("/"+id+".mp3"));
                }
            }finally{q.current=initial;bmp.recycle();}
        });
    }
}
