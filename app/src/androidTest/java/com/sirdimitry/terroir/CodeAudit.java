package com.sirdimitry.terroir;

import android.graphics.Bitmap;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import java.util.*;
import static com.sirdimitry.terroir.LabelFlowAudit.check;

/** Synthetic printed rows only. The same row seen through several crops has one vote. */
final class CodeAudit {
    static final int W=600,H=180;
    static byte[] bars(BarcodeFormat format,String text)throws Exception{
        return bars(format,text,20);
    }
    static byte[] bars(BarcodeFormat format,String text,int margin)throws Exception{
        BitMatrix bits=new MultiFormatWriter().encode(text,format,W,H,
                Collections.singletonMap(com.google.zxing.EncodeHintType.MARGIN,margin));
        byte[] image=new byte[W*H];
        for(int i=0;i<image.length;i++)image[i]=(byte)(bits.get(i%W,i/W)?0:255);
        return image;
    }
    static String[] read(byte[] image){
        int[] p=new int[image.length];
        for(int i=0;i<p.length;i++)p[i]=0xff000000|(image[i]&255)*0x10101;
        Bitmap b=Bitmap.createBitmap(p,W,H,Bitmap.Config.ARGB_8888);
        try{return BottleReader.read(b);}finally{b.recycle();}
    }
    static void verified(BarcodeFormat format,String raw,String expected)throws Exception{
        byte[] image=bars(format,raw);
        check(expected.equals(read(image)[0]),"photo "+format);
        for(int i=0;i<2;i++){
            int width=i==0?W:H;
            List<String[]> found=BottleReader.readFrameAll(image,width,image.length/width);
            check(found.size()==1&&expected.equals(found.get(0)[0]),"live "+format);
            if(i==0){
                byte[] rotated=new byte[image.length];
                for(int y=0;y<H;y++)for(int x=0;x<W;x++)rotated[(W-1-x)*H+y]=image[y*W+x];
                image=rotated;
            }
        }
    }
    static void run()throws Exception{
        verified(BarcodeFormat.UPC_E,"04252614","042100005264");
        verified(BarcodeFormat.EAN_8,"12345670","12345670");
        verified(BarcodeFormat.UPC_A,"036000291452","036000291452");
        verified(BarcodeFormat.EAN_13,"8410702019323","8410702019323");
        check(read(bars(BarcodeFormat.UPC_E,"04252614",0))[0].isEmpty(),"missing quiet zone");
        byte[] shortCode=bars(BarcodeFormat.UPC_E,"04252614");
        byte[] image=new byte[W*H];Arrays.fill(image,(byte)255);
        System.arraycopy(shortCode,0,image,W*(H/2-1),W*2);
        check(read(image)[0].isEmpty(),"overlapping crop aliases");
        check(BottleReader.readFrameAll(image,W,H).isEmpty(),"short streak");
        // A different product repeated above and below a short streak must
        // never supply evidence for the streak itself.
        byte[] surround=bars(BarcodeFormat.EAN_13,"8410702019323");
        System.arraycopy(shortCode,0,surround,W*(H/2-1),W*2);
        List<String[]> stable=BottleReader.readFrameAll(surround,W,H);
        check(stable.size()==1&&stable.get(0)[0].equals("8410702019323"),"unrelated neighbours");
        byte[] first=bars(BarcodeFormat.EAN_13,"8410702019323");
        byte[] second=bars(BarcodeFormat.EAN_13,"3770024790009");
        System.arraycopy(first,0,image,0,W*65);
        System.arraycopy(second,0,image,W*115,W*65);
        String[] result=read(image);
        check(result[0].isEmpty()&&BottleReader.AMBIGUOUS.equals(result[1]),"conflicting photo");
        check(BottleReader.readFrameAll(image,W,H).size()==2,"live chooser");
        for(int y=0;y<H;y++)Arrays.fill(first,y*W,y*W+180,(byte)255);
        check(read(first)[0].isEmpty(),"truncated photo");
    }
}
