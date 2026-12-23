package com.sirdimitry.terroir;

import android.graphics.Bitmap;
import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.oned.UPCEReader;
import java.util.*;

/** Multi-region local barcode reader. No network, no serial numbers retained. */
final class BottleReader {
    private static final List<BarcodeFormat> LINEAR=Arrays.asList(BarcodeFormat.EAN_13,BarcodeFormat.EAN_8,BarcodeFormat.UPC_A,BarcodeFormat.UPC_E);
    private static final List<BarcodeFormat> MATRIX=Arrays.asList(BarcodeFormat.DATA_MATRIX,BarcodeFormat.QR_CODE);
    private static final float[][] REGIONS={
        {0,0,1,1},{.12f,.10f,.88f,.95f},{0,.40f,1,1},{.12f,.38f,.88f,.98f},
        {0,.18f,1,.75f},{.18f,.18f,.82f,.82f},{0,0,1,.55f},
        {0,.28f,.72f,.98f},{.28f,.28f,1,.98f}
    };
    static Result tryDecode(LuminanceSource source,List<BarcodeFormat> formats,boolean global,boolean inverted){
        try {
            MultiFormatReader r=new MultiFormatReader();
            Map<DecodeHintType,Object> hints=new EnumMap<>(DecodeHintType.class);
            hints.put(DecodeHintType.TRY_HARDER,true);hints.put(DecodeHintType.POSSIBLE_FORMATS,formats);
            LuminanceSource input=inverted?source.invert():source;
            Binarizer bin=global?new GlobalHistogramBinarizer(input):new HybridBinarizer(input);
            return r.decode(new BinaryBitmap(bin),hints);
        }catch(ReaderException|IllegalArgumentException ignored){return null;}
    }
    static final String EGAIS="EGAIS_FSM";
    static boolean excise(Result r){
        String c=r.getText();
        // FNS format: EGAIS 3.0 ASCII 150-character Data Matrix. Never export payload.
        return r.getBarcodeFormat()==BarcodeFormat.DATA_MATRIX && c!=null && c.length()==150 && c.matches("[\\x20-\\x7e]{150}");
    }
    static String fromResult(Result r){
        String c=r.getText(); BarcodeFormat f=r.getBarcodeFormat();
        if(excise(r)||c==null)return "";
        if(f==BarcodeFormat.UPC_E){
            if(!c.matches("[01][0-9]{7}"))return "";
            try{c=UPCEReader.convertUPCEtoUPCA(c);}catch(Exception e){return "";}
            return WineCodes.valid(c)?c:"";
        }
        if(LINEAR.contains(f))return WineCodes.valid(c)&&c.length()==(f==BarcodeFormat.EAN_13?13:f==BarcodeFormat.UPC_A?12:8)?c:"";
        // An arbitrary numeric 2D serial is not a GTIN. Require AI 01 or digital link.
        if(WineCodes.valid(c.trim()))return "";
        return WineCodes.parse(c);
    }
    static boolean geometry(Result r,LuminanceSource crop){
        if(!LINEAR.contains(r.getBarcodeFormat()))return true;
        ResultPoint[] pts=r.getResultPoints();
        if(pts==null||pts.length<2)return false;
        float span=ResultPoint.distance(pts[0],pts[1]);
        // Reject tiny barcode-like streaks (e.g. print/security pattern).
        return span>=Math.max(48,crop.getWidth()*.12f);
    }
    static String[] read(Bitmap bitmap){
        int w=bitmap.getWidth(),h=bitmap.getHeight();
        byte[] gray=new byte[w*h];int[] row=new int[w];
        for(int y=0;y<h;y++){bitmap.getPixels(row,0,w,0,y,w,1);for(int x=0;x<w;x++){int c=row[x];gray[y*w+x]=(byte)(((((c>>16)&255)*306)+(((c>>8)&255)*601)+((c&255)*117))>>10);}}
        String other="";
        long stop=android.os.SystemClock.elapsedRealtime()+8000;
        // First pass: linear barcode, all orientations and crops. Prefer verified product code over arbitrary QR.
        for(int phase=0;phase<2;phase++){
            byte[] data=gray;int cw=w,ch=h;
            for(int angle=0;angle<4;angle++){
                LuminanceSource full=new PlanarYUVLuminanceSource(data,cw,ch,0,0,cw,ch,false);
                for(float[] g:REGIONS){
                    int left=(int)(cw*g[0]),top=(int)(ch*g[1]),right=(int)(cw*g[2]),bottom=(int)(ch*g[3]);
                    if(right-left<32||bottom-top<32)continue;
                    LuminanceSource crop=full.crop(left,top,right-left,bottom-top);
                    Result r=tryDecode(crop,phase==0?MATRIX:LINEAR,false,false);
                    if(r==null&&phase==1)r=tryDecode(crop,LINEAR,true,false);
                    if(r==null&&phase==0)r=tryDecode(crop,MATRIX,false,true);
                    if(r!=null&&geometry(r,crop)){String product=fromResult(r);if(!product.isEmpty())return new String[]{product,r.getBarcodeFormat().name()};if(excise(r))return new String[]{"",EGAIS};else if(!EGAIS.equals(other))other=r.getBarcodeFormat().name();}
                    if(android.os.SystemClock.elapsedRealtime()>stop&&angle>0)break;
                }
                if(android.os.SystemClock.elapsedRealtime()>stop&&angle>0)break;
                if(angle<3){byte[] next=new byte[data.length];for(int y=0;y<ch;y++)for(int x=0;x<cw;x++)next[x*ch+ch-1-y]=data[y*cw+x];data=next;int t=cw;cw=ch;ch=t;}
            }
        }
        return new String[]{"",other};
    }
    /** Fast preview-frame pass; frames remain in memory. */
    static String[] readFrame(byte[] nv21,int w,int h){
        if(nv21==null||w<32||h<32||nv21.length<w*h)return new String[]{"",""};
        byte[] data=Arrays.copyOf(nv21,w*h);int cw=w,ch=h;
        for(int angle=0;angle<4;angle++){
            LuminanceSource full=new PlanarYUVLuminanceSource(data,cw,ch,0,0,cw,ch,false);
            for(float[] g:new float[][]{{.08f,.24f,.92f,.76f},{.08f,.08f,.92f,.92f},{0,0,1,1}}){
                int left=(int)(cw*g[0]),top=(int)(ch*g[1]),right=(int)(cw*g[2]),bottom=(int)(ch*g[3]);
                LuminanceSource crop=full.crop(left,top,right-left,bottom-top);
                for(List<BarcodeFormat> formats:Arrays.asList(MATRIX,LINEAR)){
                    Result r=tryDecode(crop,formats,false,false);

                    if(r!=null&&geometry(r,crop)){String product=fromResult(r);if(!product.isEmpty())return new String[]{product,r.getBarcodeFormat().name()};if(excise(r))return new String[]{"",EGAIS};}
                }
            }
            if(angle<3){byte[] next=new byte[data.length];for(int y=0;y<ch;y++)for(int x=0;x<cw;x++)next[x*ch+ch-1-y]=data[y*cw+x];data=next;int t=cw;cw=ch;ch=t;}
        }
        return new String[]{"",""};
    }
    /** First find a product quickly; then scan overlapping regions for other codes in the same frame. */
    static List<String[]> readFrameAll(byte[] frame,int w,int h){
        LinkedHashMap<String,String[]> found=new LinkedHashMap<>();String[] first=readFrame(frame,w,h);if(first[0].isEmpty()&&!EGAIS.equals(first[1]))return new ArrayList<>();if(EGAIS.equals(first[1]))found.put(EGAIS,first);else remember(found,first[0],first[1]);
        byte[] data=Arrays.copyOf(frame,w*h);int cw=w,ch=h;long deadline=android.os.SystemClock.elapsedRealtime()+850;
        float[][] regions={{0,0,1,1},{0,0,1,.62f},{0,.38f,1,1},{0,0,.62f,1},{.38f,0,1,1},{0,0,.64f,.64f},{.36f,0,1,.64f},{0,.36f,.64f,1},{.36f,.36f,1,1}};
        for(int angle=0;angle<4;angle++){
            PlanarYUVLuminanceSource full=new PlanarYUVLuminanceSource(data,cw,ch,0,0,cw,ch,false);
            for(float[] g:regions){int l=(int)(cw*g[0]),t=(int)(ch*g[1]),r=(int)(cw*g[2]),b=(int)(ch*g[3]);if(r-l<32||b-t<32)continue;
                LuminanceSource crop=full.crop(l,t,r-l,b-t);for(List<BarcodeFormat> formats:Arrays.asList(MATRIX,LINEAR)){Result result=tryDecode(crop,formats,false,false);if(result!=null&&geometry(result,crop)){String product=fromResult(result);if(!product.isEmpty())remember(found,product,result.getBarcodeFormat().name());else if(excise(result))found.put(EGAIS,new String[]{"",EGAIS});}}
                if(found.size()>=4||android.os.SystemClock.elapsedRealtime()>deadline)return new ArrayList<>(found.values());
            }
            if(angle<3){byte[] next=new byte[data.length];for(int y=0;y<ch;y++)for(int x=0;x<cw;x++)next[x*ch+ch-1-y]=data[y*cw+x];data=next;int t=cw;cw=ch;ch=t;}
        }return new ArrayList<>(found.values());
    }
    static void remember(Map<String,String[]> out,String code,String format){
        String key=String.format(Locale.ROOT,"%14s",code).replace(' ','0');String[] prior=out.get(key);if(prior==null)out.put(key,new String[]{code,format});else if(!Arrays.asList(prior[1].split(" / ")).contains(format))prior[1]+=" / "+format;
    }
    static String contextVintage(String text){
        if(text==null)return "";
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?:vintage|mill[eé]sime|annata|a[ñn]ada|harvest year|год урожая винограда|год урожая|урожай винограда|урожай)\\s*[:\\-]?\\s*((?:19|20)\\d{2})",java.util.regex.Pattern.CASE_INSENSITIVE|java.util.regex.Pattern.UNICODE_CASE).matcher(text);
        java.util.Set<String> y=new java.util.HashSet<>();int max=java.util.Calendar.getInstance().get(java.util.Calendar.YEAR);
        while(m.find()){String x=m.group(1);if(Integer.parseInt(x)<=max)y.add(x);}
        return y.size()==1?y.iterator().next():"";
    }
    static String safeLabelQuery(String text){
        if(text==null)return "";
        ArrayList<String> lines=new ArrayList<>();
        for(String line:text.split("\\r?\\n")){
            String clean=line.replaceAll("[^\\p{L} &'-]", " ").replaceAll("\\s+"," ").trim();
            if(clean.length()<4||clean.length()>100||!meaningful(clean))continue;
            // Do not retain opaque machine-readable chunks or numeric serials.
            if(line.matches(".*[0-9]{5,}.*")||line.matches(".*[A-Za-z0-9]{25,}.*"))continue;
            if(!lines.contains(clean))lines.add(clean);
        }
        return String.join("\n",lines);
    }
    static boolean meaningful(String s){
        if(s==null)return false;
        int useful=0;
        for(String word:s.split("[^\\p{L}]+")){
            if(word.length()<4)continue;
            String k=word.toLowerCase(Locale.ROOT);
            if(Arrays.asList("вино","wine","vino","bottle","алкоголь","alc","vol","contains","contains","produit","produced","product","объем","объём","литр","produced").contains(k))continue;
            useful++;
        }
        return useful>0;
    }
    /** Only an unambiguous checksum-valid printed 12–14 digit number; never automatic confirmation. */
    static String printedGtin(String text){
        if(text==null)return "";
        LinkedHashSet<String> found=new LinkedHashSet<>();
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?<![0-9])(?:[0-9][ \\t-]?){11,13}[0-9](?![0-9])").matcher(text);
        while(m.find()){String s=m.group().replaceAll("[^0-9]","");if(WineCodes.valid(s))found.add(s);}
        return found.size()==1?found.iterator().next():"";
    }
}
