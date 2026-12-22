package com.sirdimitry.terroir;

import android.graphics.Bitmap;
import java.util.ArrayDeque;

/** A conservative bottle packshot crop; reject ordinary rectangular photographs. */
final class BottleArt {
    static Bitmap cutout(Bitmap input){
        int iw=input.getWidth(),ih=input.getHeight(),edge=Math.max(iw,ih);
        Bitmap sample=edge>800?Bitmap.createScaledBitmap(input,Math.max(1,iw*800/edge),Math.max(1,ih*800/edge),true):input;
        try{
            int w=sample.getWidth(),h=sample.getHeight(),n=w*h;
            if(w<20||h<50)return null;
            int[] p=new int[n];sample.getPixels(p,0,w,0,0,w,h);
            boolean[] bg=new boolean[n];int[] queue=new int[n];int head=0,tail=0;
            for(int y=0;y<h;y++)for(int x=0;x<w;x++)if(x==0||x==w-1||y==0||y==h-1){int i=y*w+x;if(!bg[i]&&background(p[i])){bg[i]=true;queue[tail++]=i;}}
            while(head<tail){int i=queue[head++],x=i%w,y=i/w;for(int j:new int[]{x>0?i-1:-1,x<w-1?i+1:-1,y>0?i-w:-1,y<h-1?i+w:-1})if(j>=0&&!bg[j]&&background(p[j])){bg[j]=true;queue[tail++]=j;}}
            int l=w,r=-1,t=h,b=-1;
            for(int i=0;i<n;i++){if(bg[i]||(p[i]>>>24)<24){p[i]=0;continue;}int x=i%w,y=i/w;l=Math.min(l,x);r=Math.max(r,x);t=Math.min(t,y);b=Math.max(b,y);}
            if(r<l||b<t)return null;
            int bw=r-l+1,bh=b-t+1;
            if(bh<60||bw<12||bh/(double)bw<2.1||bh/(double)bw>7)return null;
            // Top neck must be narrower than the label/body; reject cropped labels and arbitrary images.
            int neck=width(p,w,t+(int)(bh*.13),l,r),body=width(p,w,t+(int)(bh*.57),l,r);
            if(neck<3||body<bw*.55||neck>body*.72)return null;
            Bitmap out=Bitmap.createBitmap(bw,bh,Bitmap.Config.ARGB_8888);
            out.setPixels(p,t*w+l,w,0,0,bw,bh);return out;
        }finally{if(sample!=input)sample.recycle();}
    }
    private static boolean background(int p){int a=p>>>24,r=(p>>16)&255,g=(p>>8)&255,b=p&255;return a<24||(r>=240&&g>=240&&b>=240&&Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<14);}
    private static int width(int[] p,int w,int y,int l,int r){int a=r+1,b=l-1;for(int x=l;x<=r;x++)if((p[y*w+x]>>>24)>=24){a=Math.min(a,x);b=Math.max(b,x);}return Math.max(0,b-a+1);}
}
