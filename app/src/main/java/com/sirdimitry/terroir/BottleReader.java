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
        if(WineCodes.valid(c.trim().replaceFirst("^\\](d2|Q3|C1)","")))return "";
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
    // ZXing samples rows in both directions. Transpose only requested rows for portrait.
    static final class Columns extends LuminanceSource {
        final byte[] y;
        Columns(byte[] y,int w,int h){super(h,w);this.y=y;}
        public byte[] getRow(int col,byte[] row){
            if(row==null||row.length<getWidth())row=new byte[getWidth()];
            for(int i=0;i<getWidth();i++)row[i]=y[i*getHeight()+col];
            return row;
        }
        public byte[] getMatrix(){throw new UnsupportedOperationException();}
    }
    static String[] readFrame(byte[] frame,int w,int h){
        List<String[]> codes=readFrameAll(frame,w,h);
        return codes.isEmpty()?new String[]{"",""}:codes.get(0);
    }
    static List<String[]> readFrameAll(byte[] frame,int w,int h){
        return readFrameAll(frame,w,h,new int[1]);
    }
    static List<String[]> readFrameAll(byte[] frame,int w,int h,int[] rejected){
        if(frame==null||w<32||h<32||w>4096||h>4096||frame.length<w*h)throw new IllegalArgumentException();
        long until=android.os.SystemClock.elapsedRealtime()+180;
        Map<String,String[]> found=new LinkedHashMap<>();
        LuminanceSource full=new PlanarYUVLuminanceSource(frame,w,h,0,0,w,h,false);
        LuminanceSource vertical=new Columns(frame,w,h);
        for(int center:new int[]{50,35,65,20,80,43,57,10,90}){
            for(LuminanceSource axis:new LuminanceSource[]{vertical,full}){
                if(android.os.SystemClock.elapsedRealtime()>=until||found.size()>=4)return new ArrayList<>(found.values());
                int mid=axis.getHeight()*center/100;
                byte[] rows=new byte[axis.getWidth()*5];
                for(int k=0;k<5;k++)System.arraycopy(axis.getRow(mid+k-2,null),0,rows,k*axis.getWidth(),axis.getWidth());
                LuminanceSource strip=new PlanarYUVLuminanceSource(rows,axis.getWidth(),5,0,0,axis.getWidth(),5,false);
                collect(tryDecode(strip,LINEAR,true,false),strip,found,rejected);
            }
        }
        for(float[] g:new float[][]{{.24f,.15f,.52f,.70f},{0,0,1,1},{0,0,.58f,1},{.42f,0,.58f,1},{0,0,1,.58f},{0,.42f,1,.58f}}){
            if(android.os.SystemClock.elapsedRealtime()>=until||found.size()>=4)break;
            LuminanceSource crop=full.crop((int)(g[0]*w),(int)(g[1]*h),(int)(g[2]*w),(int)(g[3]*h));
            collect(tryDecode(crop,MATRIX,false,false),crop,found,rejected);
        }
        return new ArrayList<>(found.values());
    }
    private static void collect(Result r,LuminanceSource src,Map<String,String[]> found,int[] rejected){
        if(r==null)return;
        String code=fromResult(r);
        if(!code.isEmpty()&&geometry(r,src))remember(found,code,r.getBarcodeFormat().name());
        else if(excise(r))found.put(EGAIS,new String[]{"",EGAIS});
        else rejected[0]++;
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
