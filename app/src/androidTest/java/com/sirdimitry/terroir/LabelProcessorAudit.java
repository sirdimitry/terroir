package com.sirdimitry.terroir;

import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import java.io.*;
import java.util.Arrays;

final class LabelProcessorAudit {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError("Label "+name);}
    private static void similar(int expected,int actual,int delta){
        for(int shift:new int[]{0,8,16})check(Math.abs(((actual>>shift)&255)-((expected>>shift)&255))<=delta,"color");
    }
    private static Bitmap label(int color,int w,int h){
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);c.drawColor(color);
        Paint ink=new Paint();ink.setColor(Color.green(color)>120?Color.BLACK:Color.WHITE);
        for(int line=0;line<7;line++){
            int top=h/4+line*h/13;
            for(int i=1;i<9;i++)c.drawRect(i*w/10,top,i*w/10+w/15,top+Math.max(1,h/40),ink);
        }
        return b;
    }
    static void run(MainActivity a)throws Exception{
        long start=SystemClock.elapsedRealtime();
        float[] full=LabelProcessor.bounds();
        for(int color:new int[]{Color.WHITE,Color.BLACK,0xffdddddd,0xff5f5f5f,0xffe1b05a,0xff91744c,0xff622710,0xff194885,0xfffefdfc,0xff151515}){
            Bitmap source=label(color,440,280);
            Bitmap raw=LabelProcessor.crop(source,full,false),adjusted=LabelProcessor.crop(source,full,true);
            check(raw.sameAs(source),"identity");
            similar(color,adjusted.getPixel(20,20),15);
            check(adjusted.getPixel(50,72)!=adjusted.getPixel(20,20),"ink contrast");
            if(Color.red(color)==254)check(Color.red(adjusted.getPixel(20,20))<255,"highlight");
            check(source.sameAs(raw),"no mutation");
            raw.recycle();adjusted.recycle();source.recycle();
        }
        Bitmap b=Bitmap.createBitmap(640,480,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(b);canvas.drawColor(Color.WHITE);
        Paint p=new Paint();int[] colors={Color.RED,Color.GREEN,Color.BLUE,Color.BLACK};
        for(int i=0;i<4;i++){p.setColor(colors[i]);float x=(i==1||i==2)?320:0,y=i>=2?240:0;canvas.drawRect(x,y,x+320,y+240,p);}
        float[] q={.11f,.10f,.94f,.03f,.87f,.95f,.06f,.78f};
        Bitmap projected=LabelProcessor.crop(b,q,false);
        for(int i=0;i<4;i++){
            int x=(i==1||i==2)?projected.getWidth()-10:10,y=i>=2?projected.getHeight()-10:10;
            check(projected.getPixel(x,y)==colors[i],"perspective corner "+i);
        }
        projected.recycle();
        for(float[] rect:new float[][]{{0,0,.2f,0,.2f,1,0,1},{0,0,1,0,1,.2f,0,.2f}}){
            Bitmap crop=LabelProcessor.crop(b,rect,false);
            check(crop.getWidth()==(int)(640*rect[2])&&crop.getHeight()==(int)(480*rect[5]),"narrow/wide");crop.recycle();
        }
        for(float[] bad:new float[][]{{0,0,1,1,1,0,0,1},{0,0,0,0,0,0,0,0},{-1,0,1,0,1,1,0,1},{0,0,1,0,1,.001f,0,.001f},{0,0,1,0,Float.NaN,1,0,1}}){
            try{LabelProcessor.crop(b,bad,false);throw new AssertionError("invalid shape accepted");}catch(IllegalArgumentException expected){}
        }
        String src=LabelProcessor.store(a,null,b);File file=LabelProcessor.local(a,src),output=null;
        try{
            ExifInterface exif=new ExifInterface(file.getPath());exif.setAttribute(ExifInterface.TAG_ORIENTATION,"6");exif.saveAttributes();
            byte[] original=java.nio.file.Files.readAllBytes(file.toPath());
            Bitmap rotated=LabelProcessor.decode(a,Uri.fromFile(file));
            check(rotated.getWidth()==480&&rotated.getHeight()==640,"EXIF dimensions");
            similar(Color.BLACK,rotated.getPixel(40,40),4);similar(Color.RED,rotated.getPixel(440,40),4);
            Bitmap copy=LabelProcessor.crop(rotated,full,true);output=LabelProcessor.local(a,LabelProcessor.store(a,null,copy));
            check(!output.equals(file)&&output.length()>0&&Arrays.equals(original,java.nio.file.Files.readAllBytes(file.toPath())),"immutable source");
            copy.recycle();rotated.recycle();
        }finally{file.delete();if(output!=null)output.delete();b.recycle();}
        Bitmap large=label(0xffe1b05a,1800,1320);
        long now=SystemClock.elapsedRealtime();Bitmap proof=LabelProcessor.crop(large,q,true);
        Log.i("TerroirUIQA","LABEL PROCESSOR PASS crop1800ms="+(SystemClock.elapsedRealtime()-now)+" totalMs="+(SystemClock.elapsedRealtime()-start));
        proof.recycle();large.recycle();
    }
}
