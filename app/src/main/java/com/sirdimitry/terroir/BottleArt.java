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
            int transparent=0;for(int pixel:p)if((pixel>>>24)<24)transparent++;boolean alphaPackshot=transparent>n/100;
            boolean[] bg=new boolean[n];int[] queue=new int[n];int head=0,tail=0;
            for(int y=0;y<h;y++)for(int x=0;x<w;x++)if(x==0||x==w-1||y==0||y==h-1){int i=y*w+x;if(!bg[i]&&(alphaPackshot?(p[i]>>>24)<24:background(p[i]))){bg[i]=true;queue[tail++]=i;}}
            while(head<tail){int i=queue[head++],x=i%w,y=i/w;for(int j:new int[]{x>0?i-1:-1,x<w-1?i+1:-1,y>0?i-w:-1,y<h-1?i+w:-1})if(j>=0&&!bg[j]&&(alphaPackshot?(p[j]>>>24)<24:background(p[j]))){bg[j]=true;queue[tail++]=j;}}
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
    static Bitmap label(Bitmap input){
        int w=input.getWidth(),h=input.getHeight();if(w<80||h<80)return null;
        int edge=Math.max(w,h);Bitmap sample=edge>600?Bitmap.createScaledBitmap(input,Math.max(1,w*600/edge),Math.max(1,h*600/edge),true):input;
        try{
            int sw=sample.getWidth(),sh=sample.getHeight(),n=sw*sh;int[] rgba=new int[n],queue=new int[n];boolean[] seen=new boolean[n];sample.getPixels(rgba,0,sw,0,0,sw,sh);
            int best=0,bl=0,br=0,bt=0,bb=0;
            for(int y=sh/5;y<sh*4/5;y++)for(int x=sw/5;x<sw*4/5;x++){
                int k=y*sw+x;if(seen[k]||!lightLabel(rgba[k]))continue;int head=0,tail=0,l=x,r=x,t=y,b=y;seen[k]=true;queue[tail++]=k;
                while(head<tail){int q=queue[head++],qx=q%sw,qy=q/sw;l=Math.min(l,qx);r=Math.max(r,qx);t=Math.min(t,qy);b=Math.max(b,qy);
                    for(int j:new int[]{qx>0?q-1:-1,qx<sw-1?q+1:-1,qy>0?q-sw:-1,qy<sh-1?q+sw:-1})if(j>=0&&!seen[j]&&lightLabel(rgba[j])){seen[j]=true;queue[tail++]=j;}}
                double aspect=(r-l+1)/(double)(b-t+1);if(tail>best&&tail>n*.10&&aspect>=.38&&aspect<=2.5&&l>sw*.04&&r<sw*.96&&t>sh*.02&&b<sh*.98){best=tail;bl=l;br=r;bt=t;bb=b;}
            }
            if(best>0){int l=bl*w/sw,t=bt*h/sh,r=Math.min(w,(br+1)*w/sw),b=Math.min(h,(bb+1)*h/sh);if(r-l>=30&&b-t>=30)return Bitmap.createBitmap(input,l,t,r-l,b-t);}
            if(w/(double)h>=.95&&w/(double)h<=2.2)return Bitmap.createBitmap(input,w/12,h/12,w-w/6,h-h/6);
            return null;
        }finally{if(sample!=input)sample.recycle();}
    }
    private static boolean lightLabel(int p){int r=(p>>16)&255,g=(p>>8)&255,b=p&255;return p>>>24>100&&Math.min(r,Math.min(g,b))>125&&Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<55;}
    private static boolean background(int p){int a=p>>>24,r=(p>>16)&255,g=(p>>8)&255,b=p&255;return a<24||(r>=224&&g>=224&&b>=224&&Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<14);}
    private static int width(int[] p,int w,int y,int l,int r){int a=r+1,b=l-1;for(int x=l;x<=r;x++)if((p[y*w+x]>>>24)>=24){a=Math.min(a,x);b=Math.max(b,x);}return Math.max(0,b-a+1);}
}
