package com.sirdimitry.terroir;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import ai.onnxruntime.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.FloatBuffer;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/** Local photo retrieval only. Similarity is not identity or a probability. */
final class VisualMatcher {
    static final String MODEL="pe-core-b16-224-int8.onnx";
    static final String SHA="a3bffe0c7074fe0f37ae3fe9182b41f18fade137e060f6f21c93fbfaac01fc99";
    static final int DIM=1024, SIDE=224, MAX_CACHE=512, MAX_FETCH=8;
    static final long MODEL_SIZE=94459894L, DEADLINE_MS=35000;
    static final float MIN_SIM=.75f, MARGIN=.05f;
    private static OrtSession pooled;
    private static int activeSessions=0;
    private static boolean closeAfterUse=false;
    private static final ScheduledExecutorService cleanup=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"terroir-visual-idle");t.setDaemon(true);return t;});
    private static ScheduledFuture<?> idleClose;
    private static synchronized OrtSession acquire(Context c)throws Exception {
        if(idleClose!=null)idleClose.cancel(false);
        closeAfterUse=false;
        if(pooled==null){try(OrtSession.SessionOptions opt=new OrtSession.SessionOptions()){
            opt.setIntraOpNumThreads(2);opt.setInterOpNumThreads(1);
            pooled=OrtEnvironment.getEnvironment().createSession(model(c).getPath(),opt);
        }}
        activeSessions++;return pooled;
    }
    private static synchronized void closeIdle(){
        if(activeSessions!=0){closeAfterUse=true;return;}
        if(pooled!=null){try{pooled.close();}catch(Exception ignored){}pooled=null;}
    }
    private static synchronized void release(){
        activeSessions=Math.max(0,activeSessions-1);
        if(activeSessions==0){if(closeAfterUse)closeIdle();else idleClose=cleanup.schedule(VisualMatcher::closeIdle,20,TimeUnit.SECONDS);}
    }
    static synchronized void closeWhenIdle(){
        closeAfterUse=true;
        if(idleClose!=null)idleClose.cancel(false);
        if(activeSessions==0)idleClose=cleanup.schedule(VisualMatcher::closeIdle,0,TimeUnit.SECONDS);
    }
    private static File model(Context c)throws Exception {
        File f=new File(c.getFilesDir(),MODEL);
        // Same immutable bundled model; verify on first copy and if file metadata changes.
        android.content.SharedPreferences prefs=c.getSharedPreferences("visual-model",0);
        if(f.isFile()&&f.length()==MODEL_SIZE&&prefs.getLong("verified",0)==f.lastModified())return f;
        if(f.isFile()&&f.length()==MODEL_SIZE&&SHA.equals(hash(f))) {
            prefs.edit().putLong("verified",f.lastModified()).apply();return f;
        }
        File tmp=File.createTempFile("visual-model-",".part",c.getFilesDir());
        try {
            try(InputStream in=c.getAssets().open(MODEL);OutputStream out=new FileOutputStream(tmp)){
                byte[] b=new byte[65536];long size=0;for(int n;(n=in.read(b))!=-1;){size+=n;if(size>MODEL_SIZE)throw new IOException("model size");out.write(b,0,n);}
            }
            if(tmp.length()!=MODEL_SIZE||!SHA.equals(hash(tmp)))throw new IOException("model integrity");
            if(f.exists()&&!f.delete())throw new IOException("model cache");
            if(!tmp.renameTo(f))throw new IOException("model cache");
            prefs.edit().putLong("verified",f.lastModified()).apply();return f;
        }finally{tmp.delete();}
    }
    static String hash(File f)throws Exception {MessageDigest d=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];for(int n;(n=in.read(b))!=-1;)d.update(b,0,n);}StringBuilder out=new StringBuilder();for(byte b:d.digest())out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();}
    static boolean goodUrl(JSONObject r){
        String source=r.optString("source"),id=r.optString("id"),url=r.optString("photo");
        if("lenta".equals(source))return !WineStore.validLentaImage(url,id).isEmpty();
        try{URI u=URI.create(url);
            if(!"https".equals(u.getScheme())||u.getUserInfo()!=null||u.getPort()!=-1)return false;
            if("roskachestvo".equals(source))return "rskrf.ru".equals(u.getHost());
            if("openfoodfacts".equals(source))return "images.openfoodfacts.org".equals(u.getHost());
        }catch(Exception ignored){}
        return false;
    }
    static String cacheKey(JSONObject r)throws Exception {return MainActivity.imageKey(SHA+"|v1|"+r.optString("source")+"|"+r.optString("id")+"|"+r.optString("year")+"|"+r.optString("photo"));}
    static Bitmap readBitmap(File f)throws IOException {BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),o);if(o.outWidth<=0||o.outHeight<=0)throw new IOException("image decode");o.inJustDecodeBounds=false;o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>1600)o.inSampleSize*=2;o.inPreferredConfig=Bitmap.Config.ARGB_8888;Bitmap b=BitmapFactory.decodeFile(f.getPath(),o);if(b==null)throw new IOException("image decode");return b;}
    static Bitmap reference(Context c,JSONObject r,long stop)throws Exception {
        if(!goodUrl(r))return null;
        String u=r.optString("photo");
        File cached=new File(new File(c.getFilesDir(),"photos"),MainActivity.imageKey(u)+".jpg");
        if(cached.isFile())try{return readBitmap(cached);}catch(Exception ignored){}
        if(android.os.SystemClock.elapsedRealtime()>=stop)return null;
        File tmp=File.createTempFile("visual-ref-",".part",c.getCacheDir());
        HttpURLConnection conn=null;
        try{
            conn=(HttpURLConnection)new URL(u).openConnection();
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(3500);conn.setReadTimeout(3500);
            conn.setRequestProperty("User-Agent","Terroir Android");
            // Do not follow unverified redirections or send a label/photo.
            if(conn.getResponseCode()!=200)return null;
            try(InputStream in=conn.getInputStream();OutputStream out=new FileOutputStream(tmp)){
                byte[] b=new byte[32768];long sum=0;for(int n;(n=in.read(b))!=-1;){sum+=n;if(sum>8*1024*1024||android.os.SystemClock.elapsedRealtime()>=stop)throw new IOException("image limit");out.write(b,0,n);}
            }
            return readBitmap(tmp);
        }finally{if(conn!=null)conn.disconnect();tmp.delete();}
    }
    static float[][] vectors(OrtEnvironment env,OrtSession session,Bitmap original)throws Exception {
        int w=original.getWidth(),h=original.getHeight();
        Rect[] crop={new Rect(0,0,w,h),
            h/(float)w>2?new Rect(0,(int)(.4*h),w,(int)(.93*h)):new Rect((int)(.12*w),(int)(.24*h),(int)(.88*w),(int)(.92*h)),
            new Rect((int)(.12*w),(int)(.12*h),(int)(.88*w),(int)(.88*h))};
        float[][] v=new float[crop.length][];
        int pixels=SIDE*SIDE, plane=3*pixels;
        // Export has a fixed batch of two. Pack real crops together; pad the final slot
        // by duplicating the last crop. This is inference batching, not an ensemble.
        for(int i=0;i<crop.length;i+=2){
            float[] t=new float[2*plane];
            for(int slot=0;slot<2;slot++){
                int k=Math.min(i+slot,crop.length-1);Rect r=crop[k];if(r.width()<1||r.height()<1)r=crop[0];
                Bitmap b=Bitmap.createBitmap(SIDE,SIDE,Bitmap.Config.ARGB_8888);
                try{
                    Canvas canvas=new Canvas(b);canvas.drawColor(Color.rgb(224,218,206));Paint p=new Paint(Paint.FILTER_BITMAP_FLAG);
                    canvas.drawBitmap(original,r,new Rect(0,0,SIDE,SIDE),p);
                    int[] rgb=new int[pixels];b.getPixels(rgb,0,SIDE,0,0,SIDE,SIDE);int offset=slot*plane;
                    for(int j=0;j<pixels;j++){int color=rgb[j];t[offset+j]=Color.red(color)/127.5f-1;t[offset+pixels+j]=Color.green(color)/127.5f-1;t[offset+2*pixels+j]=Color.blue(color)/127.5f-1;}
                }finally{b.recycle();}
            }
            try(OnnxTensor tensor=OnnxTensor.createTensor(env,FloatBuffer.wrap(t),new long[]{2,3,SIDE,SIDE});
                OrtSession.Result result=session.run(Collections.singletonMap("pixel_values",tensor),Collections.singleton("image_embeds"))){
                float[][] out=(float[][])result.get("image_embeds").get().getValue();if(out.length!=2)throw new IOException("model batch");
                for(int slot=0;slot<2&&i+slot<crop.length;slot++){
                    float[] z=out[slot];if(z.length!=DIM)throw new IOException("model shape");
                    float sum=0;for(float x:z)sum+=x*x;float den=(float)Math.sqrt(sum);if(!(den>0)||!Float.isFinite(den))throw new IOException("invalid embedding");for(int k=0;k<z.length;k++)z[k]/=den;v[i+slot]=z;
                }
            }
        }return v;
    }
    static float score(float[][] a,float[][] b){float best=-1;for(float[] x:a)for(float[] y:b){float s=0;for(int k=0;k<DIM;k++)s+=x[k]*y[k];best=Math.max(best,s);}return best;}
    static float[][] read(File f){if(f.length()!=3L*DIM*4)return null;try(DataInputStream d=new DataInputStream(new FileInputStream(f))){float[][] v=new float[3][DIM];for(float[] row:v)for(int j=0;j<DIM;j++){row[j]=d.readFloat();if(!Float.isFinite(row[j]))return null;}return v;}catch(Exception e){return null;}}
    static void write(File dir,File f,float[][] v)throws IOException{
        File tmp=File.createTempFile("vector-",".part",dir);try(DataOutputStream d=new DataOutputStream(new FileOutputStream(tmp))){for(float[] a:v)for(float x:a)d.writeFloat(x);}
        try{if(f.exists()&&!f.delete())throw new IOException("vector cache");if(!tmp.renameTo(f))throw new IOException("vector cache");}finally{tmp.delete();}
        File[] entries=dir.listFiles((a,n)->n.matches("[a-f0-9]{64}\\.vec"));if(entries!=null&&entries.length>MAX_CACHE){Arrays.sort(entries,Comparator.comparingLong(File::lastModified));for(int i=0;i<entries.length-MAX_CACHE;i++)entries[i].delete();}
    }
    static JSONObject rank(Context c,String photo,JSONArray rows)throws Exception{return rank(c,photo,rows,()->false);}
    static JSONObject rank(Context c,String photo,JSONArray rows,java.util.function.BooleanSupplier canceled)throws Exception{
        if(canceled.getAsBoolean())throw new IOException("cancelled");if(rows.length()>520)throw new IOException("candidate limit");
        Uri u=Uri.parse(photo);String name=u.getLastPathSegment();
        if(!"https".equals(u.getScheme())||!"terroir.local".equals(u.getHost())||name==null||!name.matches("[0-9a-f-]+\\.jpg")||!("/photo/"+name).equals(u.getPath()))throw new IOException("local image required");
        File query=new File(new File(c.getFilesDir(),"photos"),name);
        Bitmap q=readBitmap(query);File dir=new File(c.getCacheDir(),"visual-index-pe-v1");dir.mkdirs();
        ArrayList<JSONObject> good=new ArrayList<>();int fetch=0,available=0;boolean partial=false;
        OrtSession session=null;
        try{
            OrtEnvironment env=OrtEnvironment.getEnvironment();
            session=acquire(c);
                float[][] queryVectors=vectors(env,session,q);long stop=android.os.SystemClock.elapsedRealtime()+DEADLINE_MS;
                for(int j=0;j<rows.length();j++){
                    if(canceled.getAsBoolean())throw new IOException("cancelled");
                    JSONObject r=rows.optJSONObject(j);if(r==null||!goodUrl(r))continue;
                    File f=new File(dir,cacheKey(r)+".vec");float[][] v=read(f);
                    if(v==null&&r.optBoolean("probe")&&fetch<MAX_FETCH&&android.os.SystemClock.elapsedRealtime()<stop){
                        fetch++;Bitmap ref=null;try{ref=reference(c,r,stop);if(ref!=null){v=vectors(env,session,ref);write(dir,f,v);}}catch(Exception ignored){}finally{if(ref!=null)ref.recycle();}
                    }
                    if(v==null){partial=true;continue;}available++;f.setLastModified(System.currentTimeMillis());
                    float sim=score(queryVectors,v);if(Float.isFinite(sim))good.add(new JSONObject().put("source",r.optString("source")).put("id",r.optString("id")).put("year",r.optString("year")).put("score",sim));
                }
        }finally{if(session!=null)release();q.recycle();}
        good.sort((a,b)->Double.compare(b.optDouble("score"),a.optDouble("score")));
        JSONArray best=new JSONArray();for(int i=0;i<Math.min(3,good.size());i++)best.put(good.get(i));
        // A single visible match or high score cannot identify a bottle from a partial catalogue.
        boolean strong=good.size()>1&&good.get(0).optDouble("score")>=MIN_SIM&&good.get(0).optDouble("score")-good.get(1).optDouble("score")>=MARGIN;
        return new JSONObject().put("items",best).put("indexed",available).put("partial",partial).put("strong",strong);
    }
}
