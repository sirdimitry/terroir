package com.sirdimitry.terroir;

import android.app.*;
import android.graphics.*;
import android.os.*;
import android.util.Log;
import org.json.*;
import java.io.File;
import static com.sirdimitry.terroir.LabelFlowAudit.*;

final class PaperAudit {
    static float[] mask(PaperOutline outline,int w,int h){
        Matrix m=new Matrix();
        m.setPolyToPoly(new float[]{0,0,1,0,1,1,0,1},0,outline.corners,0,4);
        Matrix inverse=new Matrix();check(m.invert(inverse),"inverse");
        float[] points=new float[2*w*h];
        for(int i=0;i<w*h;i++){points[2*i]=(i%w+.5f)/w;points[2*i+1]=(i/w+.5f)/h;}
        inverse.mapPoints(points);return points;
    }
    static boolean inside(float[] p,int i,boolean oval){
        float x=p[i]-.5f,y=p[i+1]-.5f;
        return oval?x*x+y*y<=.25f:Math.abs(x)<=.5&&Math.abs(y)<=.5;
    }
    static double measure(MainActivity a,String name,Bitmap input,PaperOutline truth){
        long start=SystemClock.elapsedRealtime();
        PaperOutline found=PaperOutline.detect(a,input,-1,-1);
        long ms=SystemClock.elapsedRealtime()-start;
        if(found==null){Log.i("PaperQA",name+" manual "+ms+" ms");return 0;}
        float[] pred=mask(found,240,320),actual=mask(truth,240,320);
        int hit=0,all=0,spill=0,core=0,cut=0;
        for(int i=0;i<pred.length;i+=2){
            boolean x=inside(pred,i,found.oval),y=inside(actual,i,truth.oval);
            if(x&&y)hit++;if(x||y)all++;if(x&&!y)spill++;
            if(y&&Math.abs(actual[i]-.5)<.39&&Math.abs(actual[i+1]-.5)<.36){core++;if(!x)cut++;}
        }
        double score=hit/(double)all;
        Log.i("PaperQA",name+" IoU="+score+" spill="+spill/(double)(spill+hit)+" coreLost="+cut/(double)core+" oval="+found.oval+" ms="+ms+" heapMB="+Debug.getNativeHeapAllocatedSize()/1048576+" appPssKiB="+Debug.getPss());
        check(spill<=hit*.008&&cut<core*.003,name+" outside paper or missing central detail");
        return score;
    }
    static Bitmap scene(String id){
        Bitmap b=Bitmap.createBitmap(900,1200,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);Paint p=new Paint(3);c.drawColor(0xff9f8c7c);
        p.setColor(0xff19251a);c.drawRoundRect(190,230,710,1170,130,130,p);c.drawRect(376,0,524,420,p);
        p.setColor(0xffd19a7e);c.drawRoundRect(-50,680,239,850,75,75,p);
        if(id.equals("blank"))return b;
        p.setColor(0xffe6c574);
        if(id.equals("oval"))c.drawOval(230,485,670,815,p);
        else if(id.equals("tall"))c.drawRect(300,370,600,930,p);
        else c.drawRect(230,485,670,815,p);
        p.setColor(0xff331728);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(51);p.setTypeface(Typeface.SERIF);
        c.drawText("AMBRE",450,632,p);p.setTextSize(30);c.drawText("2024",450,705,p);
        if(id.equals("glare")){p.setColor(0x99ffffff);c.drawRoundRect(322,518,344,719,11,11,p);}
        if(id.equals("finger")){p.setColor(0xffd19a7e);c.drawRoundRect(0,600,420,754,76,76,p);}
        if(id.equals("partial"))return Bitmap.createBitmap(b,360,0,540,1200);
        return b;
    }
    static void wrapTest(int width){
        Bitmap b=Bitmap.createBitmap(900,1200,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);Paint p=new Paint(3);c.drawColor(0xff402810);
        int height=width*2;
        for(int i=0;i<width;i++){
            double x=(i+.5)*2/width-1;
            float sag=(float)(width*.15*(1-Math.sqrt(1-x*x)));
            float start=600-height/2+sag,end=600+height/2-sag;
            p.setColor(0xffede1bd);c.drawRect(450-width/2+i,start,451-width/2+i,end,p);
            p.setColor(0xffb57e26);c.drawRect(450-width/2+i,end-width*.09f,451-width/2+i,end-width*.045f,p);
        }
        p.setColor(0xff441122);p.setTextSize(width/6f);p.setTextAlign(Paint.Align.CENTER);
        c.drawText("TEST",450,550,p);c.drawText("2024",450,670,p);
        PaperOutline found=PaperOutline.detect(null,b,.5f,.5f);
        check(found!=null&&found.topArc>0&&found.bottomArc>0,"curved paper "+width);
        Bitmap flat=LabelProcessor.crop(b,found.corners,false,0,0,found.topArc,found.bottomArc);
        for(int x=5;x<flat.getWidth()-5;x+=5){
            int gold=0;
            for(int y=flat.getHeight()*9/10;y<flat.getHeight();y++){
                int color=flat.getPixel(x,y);
                if(Color.red(color)>140&&Color.blue(color)<80)gold++;
            }
            check(gold>width*.02,"foil band");
        }
        flat.recycle();b.recycle();
    }
    static void run(UiAuditRunner r,MainActivity a,String stage)throws Exception{
        if(stage.equals("paperUI")){entry(r,a);return;}
        if(stage.equals("paperRestore")){
            r.js("prefs.lang='ru';window.reopened=shelf.find(x=>x.uid==='paper-qa');true");
            waitFor(r,"reopened?.frontPaper==='oval'&&reopened.frontOriginal!==reopened.photo&&reopened.labelArtKey===labelKey(reopened)");
            JSONObject original=new JSONObject(r.js("reopened"));
            Bitmap full=BitmapFactory.decodeFile(LabelProcessor.local(a,original.getString("frontOriginal")).getPath());
            check(full!=null&&full.getWidth()==900&&full.getHeight()==1200,"source retained");
            full.recycle();
            File png=new File(new File(a.getFilesDir(),"bottle-art"),android.net.Uri.parse(original.getString("labelArt")).getLastPathSegment());
            Bitmap paper=BitmapFactory.decodeFile(png.getPath());
            check(paper!=null&&Color.alpha(paper.getPixel(12,12))==0&&Color.alpha(paper.getPixel(paper.getWidth()/2,paper.getHeight()/2))==255,"ellipse mask");
            paper.recycle();
            r.js("shelf=[reopened];setTab('shelf');$('[data-act=shelf-detail]').click();true");
            waitFor(r,"$('.hero .paper')&&$('.hero .paper').getAttribute('href')===reopened.labelArt");
            shot(r,"saved-detail");return;
        }
        wrapTest(260);wrapTest(450);
        int count=0;double sum=0;
        JSONArray cases=new JSONArray(new String(LightingAudit.asset(r,"manifest.json"),"UTF-8"));
        for(int i=0;i<cases.length();i++){
            JSONObject row=cases.getJSONObject(i);
            byte[] jpeg=LightingAudit.asset(r,row.getString("photo"));
            Bitmap input=BitmapFactory.decodeByteArray(jpeg,0,jpeg.length);
            float[] q=new float[8];
            for(int k=0;k<8;k++)q[k]=(float)row.getJSONArray("corner_points_native_900x1200").getJSONArray(k/2).getDouble(k%2)/(k%2==0?900:1200);
            double result=measure(a,row.getString("id"),input,new PaperOutline(q,false,0));
            check(result>.95,row.getString("id"));sum+=result;count++;input.recycle();
        }
        check(count==8&&sum/count>.97,"mask average");
        Log.i("PaperQA","accepted="+count+" mean="+sum/count);
        for(String id:new String[]{"oval","glare","tall","finger","partial","blank"}){
            Bitmap input=scene(id);
            float[] q=id.equals("tall")?new float[]{300,370,600,370,600,930,300,930}:new float[]{230,485,670,485,670,815,230,815};
            for(int i=0;i<8;i++)q[i]/=i%2==0?900:1200;
            boolean reject=id.equals("finger")||id.equals("partial")||id.equals("blank");
            double overlap=measure(a,id,input,new PaperOutline(q,id.equals("oval"),0));
            check(reject?overlap==0:overlap>.95,id);
            if(id.equals("tall")){
                check(PaperOutline.detect(null,input,.5f,.5f)!=null,"tap on paper");
                check(PaperOutline.detect(null,input,.1f,.1f)==null,"tap outside");
            }
            input.recycle();
        }
    }
    static boolean ready(UiAuditRunner runner,Activity activity,String tag){
        boolean[] ready={false};
        runner.runOnMainSync(()->{
        android.view.View v=activity.getWindow().getDecorView().findViewWithTag(tag);
        ready[0]=v!=null&&v.isShown()&&v.isEnabled();
        });
        return ready[0];
    }
    static void entry(UiAuditRunner r,MainActivity a)throws Exception{
        String photo=LabelProcessor.store(a,null,scene("oval"));
        r.js("prefs.lang='ru';window.shelfForeground=false;window.qaSource='"+photo+"';window.qaItem={uid:'paper-qa',name:'Ambre',year:'2024',kind:'Sparkling',photo:qaSource,frontOriginal:qaSource,photoRole:'front'};commitShelfDraft(qaItem,'seed'+Date.now(),!shelf.some(x=>x.uid===qaItem.uid));shelf=[qaItem];prefs.capacity='all';setTab('shelf');$('[data-act=shelf-detail]').click();true");
        waitFor(r,"$('.lost-label')&&!$('.paper')");
        Instrumentation.ActivityMonitor m=r.addMonitor(LabelCameraActivity.class.getName(),null,false);
        r.js("$('[data-act=paper-repair]').click();true");
        Activity editor=r.waitForMonitorWithTimeout(m,6000);r.removeMonitor(m);check(editor!=null,"entry");
        for(int i=0;i<120&&!ready(r,editor,"shape");i++)Thread.sleep(150);
        check(ready(r,editor,"shape"),"outline ready");shot(r,"outline");
        press(r,editor,"accept");
        for(int i=0;i<80&&!ready(r,editor,"compare");i++)Thread.sleep(150);
        check(ready(r,editor,"compare"),"review ready");shot(r,"contour");press(r,editor,"accept");
        waitFor(r,"pendingForm.frontPaper==='oval'&&pendingForm.photo!==qaSource&&pendingForm.frontOriginal===qaSource");
        r.js("window.shelfForeground=true;$('[data-act=save-bottle]').click();true");
        waitFor(r,"tab==='shelf'&&shelf.some(x=>x.frontOriginal===qaSource&&x.frontPaper==='oval'&&x.labelArtKey===labelKey(x))");
        r.js("window.qaEdit=shelf.find(x=>x.frontOriginal===qaSource);window.testRows=[qaEdit];true");
        for(String id:new String[]{"tall","glare"}){
            Bitmap b=scene(id);
            float[] q=id.equals("tall")?new float[]{300,370,600,370,600,930,300,930}:new float[]{230,485,670,485,670,815,230,815};
            for(int i=0;i<8;i++)q[i]/=i%2==0?900:1200;
            String img=LabelProcessor.store(a,null,LabelProcessor.crop(b,q,false));
            String source=LabelProcessor.store(a,null,b);
            r.js("testRows.push({...qaEdit,uid:'"+id+"',frontOriginal:'"+source+"',kind:'White',photo:'"+img+"',frontPaper:'rect'});true");
        }
        r.js("window.painted=false;Promise.all(testRows.map(async x=>{let result=await call('bottleArt',JSON.stringify({...x,labelPhoto:x.photo}));x.labelArt=result.labelArt;x.labelArtKey=labelKey(x)})).then(()=>{shelf=testRows;prefs.capacity=10;setTab('shelf');painted=true});true");
        waitFor(r,"painted&&document.querySelectorAll('.paper').length===3");
        for(int n:new int[]{50,30,20,10}){
            r.js("prefs.capacity="+n+";renderShelf();true");
            waitFor(r,"document.querySelectorAll('.paper[data-fit=ready]').length===3");
            check("true".equals(r.js("Array.from(document.querySelectorAll('.paper')).every(x=>x.getAttribute('preserveAspectRatio')==='xMidYMid meet'&&x.getAttribute('height')===(x.dataset.uid==='tall'?'74':'55')&&x.getAttribute('width')===(x.dataset.uid==='tall'?'32':x.dataset.uid==='glare'?'36':'42'))")),"proportional fit "+n);
            waitFor(r,"document.querySelectorAll('.paper').length===3&&Array.from(document.querySelectorAll('.paper')).every(x=>x.getBoundingClientRect().width>12&&x.getAttribute('href')!==qaSource)");
        }
        Thread.sleep(4200);shot(r,"new-shelf");
        r.js("$('[data-act=shelf-detail]').click();true");shot(r,"new-detail");
    }
}
