package com.sirdimitry.terroir;

import android.app.*;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.util.Log;
import org.json.*;
import java.util.*;
import java.io.*;
import java.nio.file.Files;
import static com.sirdimitry.terroir.LabelFlowAudit.*;

final class LightingAudit {
    static byte[] asset(UiAuditRunner r,String name)throws Exception{
        try(InputStream in=r.getContext().getAssets().open("lighting/"+name);
            ByteArrayOutputStream buf=new ByteArrayOutputStream()){
            byte[] chunk=new byte[8192];
            for(int n;(n=in.read(chunk))!=-1;)buf.write(chunk,0,n);
            return buf.toByteArray();
        }
    }
    static int[] median(Bitmap b){
        int[] rgb=new int[3];
        for(int k=0;k<3;k++){
            int[] hist=new int[256];int n=0;
            for(int y=0;y<b.getHeight();y+=3)for(int x=0;x<b.getWidth();x+=3){
                hist[b.getPixel(x,y)>>(16-8*k)&255]++;n++;
            }
            int sum=0;
            while((sum+=hist[rgb[k]])<n/2)rgb[k]++;
        }
        return rgb;
    }
    static int error(int[] a,int[] b){
        return Math.abs(a[0]-b[0])+Math.abs(a[1]-b[1])+Math.abs(a[2]-b[2]);
    }
    static void run(UiAuditRunner r,MainActivity a)throws Exception{
        JSONArray cases=new JSONArray(new String(asset(r,"manifest.json"),"UTF-8"));
        check(cases.length()==8,"fixture count");
        String warm=null;
        for(int i=0;i<cases.length();i++){
            JSONObject row=cases.getJSONObject(i);
            String name=row.getString("id");
            byte[] jpeg=asset(r,row.getString("photo")),ref=asset(r,row.getString("reference"));
            String url=LabelProcessor.store(a,jpeg,null);
            File file=LabelProcessor.local(a,url);
            Bitmap input=LabelProcessor.decode(a,Uri.fromFile(file));
            Bitmap base=BitmapFactory.decodeByteArray(ref,0,ref.length);
            float[] q=new float[8];
            for(int k=0;k<8;k++)q[k]=(float)row.getJSONArray("corner_points_native_900x1200").getJSONArray(k/2).getDouble(k%2)/(k%2==0?900:1200);
            Bitmap raw=LabelProcessor.crop(input,q,false);
            Bitmap auto=LabelProcessor.crop(input,q,true);
            boolean yellow=name.equals("white-warm"),dim=name.equals("white-dim");
            Bitmap tuned=LabelProcessor.crop(input,q,true,yellow?-4:0,yellow?4:dim?8:0);
            int[] target=median(base),camera=median(raw),normal=median(auto),after=median(tuned);
            Log.i("TerroirUIQA","LIGHT "+name+" ref="+Arrays.toString(target)+" input="+Arrays.toString(camera)+" auto="+Arrays.toString(normal)+" adjusted="+Arrays.toString(after));
            check(tuned.getWidth()==raw.getWidth()&&tuned.getHeight()==raw.getHeight(),"geometry");
            check(error(normal,camera)<50,"default color "+name);
            if(yellow){
                check(error(after,target)<30&&Math.abs(after[2]-after[0])<15,"warm correction");
                warm=LabelProcessor.store(a,null,raw);
            }else if(dim)check(error(after,target)<error(normal,target)/2,"dim exposure");
            else check(tuned.sameAs(auto),"default identity");
            if(name.equals("gold-real"))check(error(normal,target)<12,"gold");
            check(Arrays.equals(jpeg,Files.readAllBytes(file.toPath())),"immutable source");
            file.delete();input.recycle();base.recycle();raw.recycle();auto.recycle();tuned.recycle();
        }
        check(warm!=null,"missing warm");
        Intent intent=new Intent(a,LabelCameraActivity.class).putExtra("original",warm).putExtra("lang","ru")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity editor=r.startActivitySync(intent);
        try{
            press(r,editor,"preview");shot(r,"light-before");
            for(String tag:new String[]{"tempDown","lightUp"})for(int n=0;n<4;n++){
                press(r,editor,tag);Thread.sleep(150);
            }
            shot(r,"light-after");
            press(r,editor,"compare");shot(r,"light-compare");
            press(r,editor,"compare");Thread.sleep(450);press(r,editor,"reset");shot(r,"light-reset");
        }finally{r.runOnMainSync(editor::finish);}
    }
}
