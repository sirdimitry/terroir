package com.sirdimitry.terroir;
import android.graphics.Bitmap;
import android.util.Log;
import org.json.*;
import java.util.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
final class MarketAudit {
    static void ensure(boolean test,String text){if(!test)throw new AssertionError(text);}
    static Bitmap image(String value,BarcodeFormat format)throws Exception{
        BitMatrix m=new MultiFormatWriter().encode(value,format,480,format==BarcodeFormat.EAN_13?180:480);
        int[] pixels=new int[m.getWidth()*m.getHeight()];
        for(int y=0;y<m.getHeight();y++)for(int x=0;x<m.getWidth();x++)pixels[y*m.getWidth()+x]=m.get(x,y)?0xff000000:0xffffffff;
        return Bitmap.createBitmap(pixels,m.getWidth(),m.getHeight(),Bitmap.Config.ARGB_8888);
    }
    static void run(MainActivity a)throws Exception {
        String ean="9521101530001",gtin="09521101530001";
        ensure(WineCodes.valid(ean),"GS1 example EAN");
        ensure(WineCodes.variants(gtin).contains(ean),"padded EAN");
        ensure(WineCodes.parse("(01)"+gtin+"(21)DEMO").equals(gtin),"printed GS1");
        ensure(WineCodes.parse("]d201"+gtin+"21DEMO").equals(gtin),"GS1 Data Matrix");
        ensure(WineCodes.parse("https://id.gs1.org/01/"+gtin+"/21/DEMO").equals(gtin),"GS1 Digital Link");
        ensure(WineCodes.parse("https://example.com/wine").isEmpty(),"plain QR not product");
        ensure(WineCodes.parse("9521101530002").isEmpty(),"checksum");
        ensure(WineCodes.parse("12345678901234567890123").isEmpty(),"foreign serial");
        String[] payload={ean,"(01)"+gtin+"(21)DEMO","https://id.gs1.org/01/"+gtin+"/21/DEMO","https://example.com/wine"};
        BarcodeFormat[] formats={BarcodeFormat.EAN_13,BarcodeFormat.DATA_MATRIX,BarcodeFormat.QR_CODE,BarcodeFormat.QR_CODE};
        String[] expected={ean,gtin,gtin,""};
        for(int i=0;i<payload.length;i++){Bitmap b=image(payload[i],formats[i]);String[] decoded=a.decode(b);b.recycle();ensure(decoded[0].equals(expected[i]),"Decode "+formats[i]+" got "+Arrays.toString(decoded));}
        for (int i=0;i<3;i++){Bitmap b=image(i==0?"8410702019323":payload[i],formats[i]); int w=b.getWidth(),h=b.getHeight();int[] pix=new int[w*h];b.getPixels(pix,0,w,0,0,w,h);byte[] y=new byte[w*h];for(int yy=0;yy<h;yy++)for(int x=0;x<w;x++)y[x*h+h-1-yy]=(byte)(pix[yy*w+x]&255);String[] live=BottleReader.readFrame(y,h,w);b.recycle();ensure(live[0].equals(i==0?"8410702019323":expected[i]),"Preview "+formats[i]+" got "+Arrays.toString(live));}
        ensure(!BottleReader.meaningful("q ES si"),"OCR noise");
        ensure(BottleReader.printedGtin("8 410702 019323").equals("8410702019323"),"printed product code");
        Log.i("TerroirUIQA","GS1 17 checks PASS (bitmap and rotated live preview)");
        a.db.lenta("3043",(n,t)->Log.i("TerroirUIQA","Lenta "+n+" "+t));
        JSONObject filters=new JSONObject(); filters.put("kind","Sparkling");filters.put("shop","3043");filters.put("inStock",true);
        JSONArray result=a.db.tasteAdvanced(filters);
        int live=0;
        for(int i=0;i<result.length();i++){
           JSONObject x=result.getJSONObject(i);
           ensure("lenta".equals(x.optString("source"))&&"Sparkling".equals(x.optString("kind"))&&"3043".equals(x.optString("shop")),"incorrect shop/type");
           ensure(x.optDouble("price")>0&&x.optDouble("stock")>0,"not buyable");
           live++;
        }
        ensure(live>0,"sparkling store catalog empty");
        Log.i("TerroirUIQA","MARKET PASS sparkling in-stock with price "+live+"; total store "+a.db.count(a.db.getReadableDatabase(),"lenta"));
    }
}
