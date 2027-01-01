package com.sirdimitry.terroir;

import android.content.Context;
import android.graphics.*;
import ai.onnxruntime.*;
import java.io.*;
import java.nio.FloatBuffer;
import java.util.*;

/** PP-OCRv5 mobile detector + Latin/East-Slavic CTC recognition, entirely on device.
 * The compact Android DB postprocessor is deliberately conservative; Tesseract remains
 * available if a frame does not produce meaningful text. Never treats OCR as identity.
 */
final class PaddleOcr {
    static final String DET="ch_PP-OCRv5_det_mobile.onnx",LAT="latin_PP-OCRv5_rec_mobile.onnx",ES="eslav_PP-OCRv5_rec_mobile.onnx";
    static final String[] NAMES={DET,LAT,ES};
    static final long[] SIZES={4819576L,7904513L,7911802L};
    static final String[] HASHES={"4d97c44a20d30a81aad087d6a396b08f786c4635742afc391f6621f5c6ae78ae","b20bd37c168a570f583afbc8cd7925603890efbcdc000a59e22c269d160b5f5a","08705d6721849b1347d26187f15a5e362c431963a2a62bfff4feac578c489aab"};
    static File model(Context c,int k)throws Exception{
        File dir=new File(c.getFilesDir(),"ppocr-v5");dir.mkdirs();File f=new File(dir,NAMES[k]);
        if(f.isFile()&&f.length()==SIZES[k]&&HASHES[k].equals(VisualMatcher.hash(f)))return f;
        File tmp=File.createTempFile("ocr-",".part",dir);
        try{
            try(InputStream in=c.getAssets().open(NAMES[k]);OutputStream out=new FileOutputStream(tmp)){byte[] b=new byte[32768];long count=0;for(int n;(n=in.read(b))!=-1;){count+=n;if(count>SIZES[k])throw new IOException("OCR model size");out.write(b,0,n);}}
            if(tmp.length()!=SIZES[k]||!HASHES[k].equals(VisualMatcher.hash(tmp)))throw new IOException("OCR model integrity");
            if(f.exists()&&!f.delete())throw new IOException("OCR cache");if(!tmp.renameTo(f))throw new IOException("OCR cache");return f;
        }finally{tmp.delete();}
    }
    static List<String> dictionary(Context c,String lang)throws Exception{
        ArrayList<String> out=new ArrayList<>();out.add("");try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getAssets().open("ppocr-"+lang+"-dict.txt"),"UTF-8"))){for(String s;(s=r.readLine())!=null;)out.add(s);}out.add(" ");return out;
    }
    static float[] chw(Bitmap b,int w,int h,boolean pad,int paddedW){
        int[] rgb=new int[w*h];b.getPixels(rgb,0,w,0,0,w,h);int plane=paddedW*h;
        float[] x=new float[3*plane];
        // PP-OCRv5 uses BGR, mean/std .5; padding is zero after normalization.
        for(int y=0;y<h;y++)for(int z=0;z<w;z++){int a=rgb[y*w+z],i=y*paddedW+z;x[i]=Color.blue(a)/127.5f-1;x[plane+i]=Color.green(a)/127.5f-1;x[2*plane+i]=Color.red(a)/127.5f-1;}
        return x;
    }
    static final class Box {
        final float[] corners; final float width,height,quality;
        Box(float[] c,float w,float h,float score){corners=c;width=w;height=h;quality=score;}
        float y(){return (corners[1]+corners[5])/2;}float x(){return (corners[0]+corners[4])/2;}
    }
    // DB probability-map components, morphological dilation and oriented rectangle from
    // pixel covariance. No GPU or OpenCV native dependency is needed. It is not a full
    // RapidOCR polygon implementation; actual Android fixture testing gates deployment.
    static List<Box> boxes(float[][] p,int ow,int oh){
        int h=p.length,w=p[0].length,n=w*h;boolean[] mask=new boolean[n],seen=new boolean[n];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++)if(p[y][x]>.3f){mask[y*w+x]=true;if(x+1<w)mask[y*w+x+1]=true;if(y+1<h)mask[(y+1)*w+x]=true;if(x+1<w&&y+1<h)mask[(y+1)*w+x+1]=true;}
        int[] q=new int[n];ArrayList<Box> out=new ArrayList<>();
        for(int k=0;k<n&&out.size()<1000;k++){
            if(!mask[k]||seen[k])continue;
            int first=0,last=0;q[last++]=k;seen[k]=true;
            double sx=0,sy=0,sxx=0,syy=0,sxy=0,prob=0;
            while(first<last){int j=q[first++],y=j/w,x=j%w;sx+=x;sy+=y;sxx+=(double)x*x;syy+=(double)y*y;sxy+=(double)x*y;prob+=p[y][x];
                for(int yy=Math.max(0,y-1);yy<=Math.min(h-1,y+1);yy++)for(int xx=Math.max(0,x-1);xx<=Math.min(w-1,x+1);xx++){int next=yy*w+xx;if(mask[next]&&!seen[next]){seen[next]=true;q[last++]=next;}}
            }
            if(last<12||prob/last<.40)continue;
            double cx=sx/last,cy=sy/last,xx=sxx/last-cx*cx,yy=syy/last-cy*cy,xy=sxy/last-cx*cy;
            double angle=.5*Math.atan2(2*xy,xx-yy),cs=Math.cos(angle),sn=Math.sin(angle);
            // Normalize to left-to-right orientation.
            if(cs<0){cs=-cs;sn=-sn;}
            double minU=1e12,maxU=-1e12,minV=1e12,maxV=-1e12;
            for(int i=0;i<last;i++){int j=q[i];double dx=j%w-cx,dy=j/w-cy,u=dx*cs+dy*sn,v=-dx*sn+dy*cs;minU=Math.min(minU,u);maxU=Math.max(maxU,u);minV=Math.min(minV,v);maxV=Math.max(maxV,v);}
            double bw=maxU-minU+1,bh=maxV-minV+1;if(bw<5||bh<3)continue;
            double pad=bw*bh*1.6/(2*(bw+bh));minU-=pad;maxU+=pad;minV-=pad;maxV+=pad;
            float[] c=new float[8];double[] us={minU,maxU,maxU,minU},vs={minV,minV,maxV,maxV};
            for(int i=0;i<4;i++){c[2*i]=(float)((cx+us[i]*cs-vs[i]*sn)*ow/w);c[2*i+1]=(float)((cy+us[i]*sn+vs[i]*cs)*oh/h);}
            float ww=(float)Math.hypot(c[2]-c[0],c[3]-c[1]),hh=(float)Math.hypot(c[6]-c[0],c[7]-c[1]);
            if(ww<10||hh<6||ww/hh>40||hh/ww>8)continue;
            out.add(new Box(c,ww,hh,(float)(prob/last)));
        }
        // Keep useful text blocks, not all tiny logo/noise fragments. Bound recognizer cost.
        out.sort((a,b)->Float.compare(b.width*b.height*b.quality,a.width*a.height*a.quality));
        if(out.size()>48)out=new ArrayList<>(out.subList(0,48));
        out.sort(Comparator.comparingInt((Box a)->Math.round(a.y()/24)).thenComparingDouble(a->a.x()));
        return out;
    }
    static Bitmap crop(Bitmap original,Box b){
        int w=Math.max(8,Math.min(1600,Math.round(b.width))),h=Math.max(8,Math.min(800,Math.round(b.height)));
        Bitmap c=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(c);canvas.drawColor(Color.WHITE);
        Matrix m=new Matrix();float[] to={0,0,w,0,w,h,0,h};m.setPolyToPoly(b.corners,0,to,0,4);canvas.drawBitmap(original,m,new Paint(Paint.FILTER_BITMAP_FLAG));return c;
    }
    static final class Line{String text;float confidence;Line(String t,float c){text=t;confidence=c;}}
    static Line decode(float[][] logits,List<String> dict){
        StringBuilder text=new StringBuilder();int prev=-1,count=0;float sum=0;
        for(float[] row:logits){if(row.length!=dict.size())return new Line("",0);int best=0;for(int j=1;j<row.length;j++)if(row[j]>row[best])best=j;if(best!=0&&best!=prev){text.append(dict.get(best));sum+=row[best];count++;}prev=best;}
        return new Line(text.toString().trim(),count==0?0:sum/count);
    }
    static Line recognize(OrtEnvironment env,OrtSession session,Bitmap crop,List<String> dict)throws Exception{
        int h=48,w=Math.min(960,Math.max(1,(int)Math.ceil(h*crop.getWidth()/(double)crop.getHeight()))),pad=Math.max(320,((w+7)/8)*8);
        Bitmap scaled=Bitmap.createScaledBitmap(crop,w,h,true);
        try(OnnxTensor t=OnnxTensor.createTensor(env,FloatBuffer.wrap(chw(scaled,w,h,true,pad)),new long[]{1,3,h,pad});OrtSession.Result r=session.run(Collections.singletonMap("x",t))){
            return decode(((float[][][])r.get(0).getValue())[0],dict);
        }finally{if(scaled!=crop)scaled.recycle();}
    }
    static List<Box> layout(Context c,Bitmap image)throws Exception{
        int ow=image.getWidth(),oh=image.getHeight();
        double scale=Math.min(1,640.0/Math.max(ow,oh));
        int w=Math.max(32,32*(int)Math.round(ow*scale/32)),h=Math.max(32,32*(int)Math.round(oh*scale/32));
        OrtEnvironment env=OrtEnvironment.getEnvironment();
        try(OrtSession.SessionOptions opt=new OrtSession.SessionOptions()){
            opt.setIntraOpNumThreads(2);opt.setInterOpNumThreads(1);
            Bitmap input=Bitmap.createScaledBitmap(image,w,h,true);
            try(OrtSession detector=env.createSession(model(c,0).getPath(),opt);
                OnnxTensor tensor=OnnxTensor.createTensor(env,FloatBuffer.wrap(chw(input,w,h,false,w)),new long[]{1,3,h,w});
                OrtSession.Result result=detector.run(Collections.singletonMap("x",tensor))){
                return boxes(((float[][][][])result.get(0).getValue())[0][0],ow,oh);
            }finally{if(input!=image)input.recycle();}
        }
    }
    static String read(Context c,Bitmap original)throws Exception{
        OrtEnvironment env=OrtEnvironment.getEnvironment();
        try(OrtSession.SessionOptions opt=new OrtSession.SessionOptions()){
            opt.setIntraOpNumThreads(2);opt.setInterOpNumThreads(1);
            try(OrtSession detector=env.createSession(model(c,0).getPath(),opt);
                OrtSession latin=env.createSession(model(c,1).getPath(),opt);
                OrtSession eslav=env.createSession(model(c,2).getPath(),opt)){
                int ow=original.getWidth(),oh=original.getHeight();double scale=Math.min(1.0,1920.0/Math.max(ow,oh));if(Math.min(ow,oh)*scale<736)scale=Math.min(736.0/Math.min(ow,oh),1920.0/Math.max(ow,oh));
                int w=Math.max(32,32*(int)Math.round(ow*scale/32)),h=Math.max(32,32*(int)Math.round(oh*scale/32));
                Bitmap b=Bitmap.createScaledBitmap(original,w,h,true);float[][] pred;
                try(OnnxTensor t=OnnxTensor.createTensor(env,FloatBuffer.wrap(chw(b,w,h,false,w)),new long[]{1,3,h,w});OrtSession.Result r=detector.run(Collections.singletonMap("x",t))){
                    pred=((float[][][][])r.get(0).getValue())[0][0];
                }finally{if(b!=original)b.recycle();}
                List<String> dl=dictionary(c,"latin"),de=dictionary(c,"eslav");
                StringBuilder out=new StringBuilder();long stop=android.os.SystemClock.elapsedRealtime()+18000;
                for(Box box:boxes(pred,ow,oh)){
                    if(android.os.SystemClock.elapsedRealtime()>stop)break;
                    Bitmap line=crop(original,box);
                    try {
                        Line l=recognize(env,latin,line,dl),e=recognize(env,eslav,line,de);
                        // Keep both only for useful distinct evidence. Do not combine to manufacture a string.
                        if(l.confidence>=.50f&&!l.text.isEmpty())out.append(l.text).append('\n');
                        if(e.confidence>=.50f&&!e.text.isEmpty()&&!e.text.equalsIgnoreCase(l.text))out.append(e.text).append('\n');
                    }finally{line.recycle();}
                }
                return out.toString();
            }
        }
    }
}
