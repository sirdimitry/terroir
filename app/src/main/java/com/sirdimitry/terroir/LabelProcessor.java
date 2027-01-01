package com.sirdimitry.terroir;

import android.content.Context;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import java.io.*;
import java.util.UUID;

/** All processing uses working copies. Neither EXIF nor a manual adjustment mutates the source. */
final class LabelProcessor {
    static final String PREFIX="https://terroir.local/photo/";
    static File local(Context c,String url)throws IOException{
        if(url==null||!url.startsWith(PREFIX)||!url.substring(PREFIX.length()).matches("[0-9a-f-]{36}\\.jpg"))throw new IOException();
        return new File(new File(c.getFilesDir(),"photos"),url.substring(PREFIX.length()));
    }
    static String store(Context c,byte[] jpeg,Bitmap rendered)throws IOException{
        String key=PREFIX+UUID.randomUUID()+".jpg";
        File file=local(c,key);
        if(!file.getParentFile().isDirectory()&&!file.getParentFile().mkdirs()&&!file.getParentFile().isDirectory())throw new IOException();
        try(FileOutputStream stream=new FileOutputStream(file)){
            if(jpeg!=null)stream.write(jpeg);
            else if(!rendered.compress(Bitmap.CompressFormat.JPEG,96,stream))throw new IOException();
        }catch(IOException e){file.delete();throw e;}
        return key;
    }
    static Bitmap decode(Context c,Uri uri)throws IOException{
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        try(InputStream in=c.getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,opts);}
        if(Math.min(opts.outWidth,opts.outHeight)<2)throw new IOException();
        int mode=1;
        try(InputStream in=c.getContentResolver().openInputStream(uri)){
            mode=new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);
        }catch(IOException|IllegalArgumentException ignored){/* no EXIF, keep encoded axes */}
        opts.inJustDecodeBounds=false;opts.inSampleSize=1;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
        while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>2400)opts.inSampleSize*=2;
        Bitmap raw;
        try(InputStream in=c.getContentResolver().openInputStream(uri)){raw=BitmapFactory.decodeStream(in,null,opts);}
        if(raw==null)throw new IOException();
        Matrix m=new Matrix();
        switch(mode){
            case 2:m.setScale(-1,1);break;
            case 3:m.setRotate(180);break;
            case 4:m.setScale(1,-1);break;
            case 5:m.setRotate(90);m.postScale(-1,1);break;
            case 6:m.setRotate(90);break;
            case 7:m.setRotate(-90);m.postScale(-1,1);break;
            case 8:m.setRotate(-90);break;
            default:return raw;
        }
        Bitmap b=Bitmap.createBitmap(raw,0,0,raw.getWidth(),raw.getHeight(),m,true);
        if(b!=raw)raw.recycle();return b;
    }
    static float[] bounds(){return new float[]{0,0,1,0,1,1,0,1};}
    static boolean valid(float[] q){
        if(q==null||q.length!=8)return false;
        for(float v:q)if(!Float.isFinite(v)||v<0||v>1)return false;
        for(int i=0;i<8;i+=2){
            int b=(i+2)%8,c=(i+4)%8;
            float dx=q[b]-q[i],dy=q[b+1]-q[i+1],ex=q[c]-q[b],ey=q[c+1]-q[b+1];
            double d=Math.hypot(dx,dy),e=Math.hypot(ex,ey);
            if(d<.045||dx*ey-dy*ex<Math.max(.009,.18*d*e))return false;
        }
        return true;
    }
    static double edge(float[] p,int i,int j){return Math.hypot(p[i]-p[j],p[i+1]-p[j+1]);}
    static Bitmap crop(Bitmap b,float[] q,boolean adjust){
        return crop(b,q,adjust,0,0);
    }
    static Bitmap crop(Bitmap b,float[] q,boolean adjust,int warmth,int brightness){
        return crop(b,q,adjust,warmth,brightness,0,0);
    }
    static Bitmap crop(Bitmap b,float[] q,boolean adjust,int warmth,int brightness,float top,float bottom){
        if(!valid(q))throw new IllegalArgumentException();
        float[] p=q.clone();
        for(int i=0;i<8;i++)p[i]*=(i%2==0?b.getWidth():b.getHeight());
        double width=(edge(p,0,2)+edge(p,6,4))/2,height=(edge(p,2,4)+edge(p,0,6))/2;
        if(Math.min(width,height)<12)throw new IllegalArgumentException();
        double scale=Math.min(1,1800/Math.max(width,height));
        int w=(int)Math.round(scale*width),h=(int)Math.round(scale*height);
        Matrix m=new Matrix();
        if(!m.setPolyToPoly(p,0,new float[]{0,0,w,0,w,h,0,h},0,4)||!m.invert(new Matrix()))throw new IllegalArgumentException();
        Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(out);canvas.drawColor(Color.WHITE);
        canvas.drawBitmap(b,m,new Paint(Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG));
        if(top+bottom>0){
            Bitmap flat=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            Canvas target=new Canvas(flat);
            Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
            Rect src=new Rect(),dst=new Rect();
            for(int x=0;x<w;x++){
                float bend=PaperOutline.bend((x+.5f)/w);
                src.set(x,Math.round(h*top*bend),x+1,h-Math.round(h*bottom*bend));
                dst.set(x,0,x+1,h);
                target.drawBitmap(out,src,dst,paint);
            }
            out.recycle();out=flat;
        }
        if(adjust||warmth!=0||brightness!=0)enhance(out,adjust,warmth,brightness);
        return out;
    }
    // A conservative monotone lift for shadows. Fade both corrections at either end of the range.
    static void enhance(Bitmap out,boolean auto,int warmth,int brightness){
        int w=out.getWidth(),h=out.getHeight(),count=0,neutral=0;long sum=0;
        double[] rgb=new double[3];
        int[] row=new int[w];
        for(int y=0;y<h;y+=6){
            out.getPixels(row,0,w,0,y,w,1);
            for(int x=0;x<w;x+=6){
                int r=Color.red(row[x]),g=Color.green(row[x]),b=Color.blue(row[x]);
                int value=(r+2*g+b)/4;
                count++;sum+=value;
                if(value>158&&value<235&&Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<=12){
                    neutral++;rgb[0]+=r;rgb[1]+=g;rgb[2]+=b;
                }
            }
        }
        double lift=Math.max(0,Math.min(14,(148-sum/(double)count)*.18));
        double average=(rgb[0]+rgb[1]+rgb[2])/3;
        int[][] lut=new int[3][256];
        // Manual temperature works in stops. Keep green anchored. The wider blue
        // range compensates a tungsten cast without guessing which paper is white.
        double temp=Math.max(-6,Math.min(6,warmth));
        double exposure=Math.max(-8,Math.min(8,brightness))*.11;
        for(int k=0;k<3;k++){
            double gain=Math.pow(2,exposure+temp*(k==0?.08:k==2?-.17:0));
            double balance=neutral>=Math.max(32,count*.22)?Math.max(-3,Math.min(3,(average-rgb[k])/neutral)):0;
            for(int v=0;v<256;v++){
                double t=v/255.;
                double value=v+(auto?(lift*(1-t)*1.6+balance)*4*t*(1-t):0);
                if(gain>1){
                    // Monotone shoulder rolls off highlights instead of clipping the ink.
                    double knee=215/gain;
                    if(value>knee){
                        double u=(value-knee)/(255-knee),slope=gain*(255-knee)/40;
                        value=215+40*slope*u/(1+(slope-1)*u);
                    }else value*=gain;
                }else value*=gain;
                lut[k][v]=(int)Math.max(0,Math.min(v==255?255:254,Math.round(value)));
            }
        }
        for(int y=0;y<h;y++){
            out.getPixels(row,0,w,0,y,w,1);
            for(int x=0;x<w;x++)row[x]=Color.rgb(lut[0][Color.red(row[x])],lut[1][Color.green(row[x])],lut[2][Color.blue(row[x])]);
            out.setPixels(row,0,w,0,y,w,1);
        }
    }
    static int quality(Bitmap b){
        int w=b.getWidth(),h=b.getHeight(),count=0,edges=0,total=0;
        for(int y=h/5;y<h*4/5;y+=5)for(int x=w/5;x<Math.min(w-1,w*4/5);x+=4){
            int v=Color.green(b.getPixel(x,y));total+=v;count++;
            if(Math.abs(v-Color.green(b.getPixel(x+1,y)))>17)edges++;
        }
        return total<count*62?1:edges*150<count?2:0;
    }
}
