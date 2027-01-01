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
    // A witness is a physical scan line, not a crop, direction or threshold.
    private static final class Witness {
        final String code,format;
        final float left,span;
        final int y;
        Witness(Result r,int width,boolean reverse,int offset,int scale,int line){
            code=fromResult(r);format=r.getBarcodeFormat().name();y=line;
            ResultPoint[] pts=r.getResultPoints();
            span=ResultPoint.distance(pts[0],pts[1])/scale;
            left=offset+(reverse?width-1-pts[1].getX():Math.min(pts[0].getX(),pts[1].getX()))/scale;
        }
        boolean agrees(Witness b){
            return code.equals(b.code)&&Math.abs(y-b.y)>=Math.max(3,span*.012f)
                &&Math.abs(left-b.left)<span*.12f&&Math.abs(span-b.span)<span*.12f;
        }
    }
    private static final class Rows {
        final com.google.zxing.oned.MultiFormatUPCEANReader reader=new com.google.zxing.oned.MultiFormatUPCEANReader(null);
        final ArrayList<Witness> votes=new ArrayList<>();
        final Map<String,String[]> confirmed=new LinkedHashMap<>();
        void sample(BitArray bits,boolean reversed,int offset,int scale,int y){
            try{
                Result result=reader.decodeRow(y,bits,null);
                // Short formats are supported on the native rows. Do not mine
                // additional short matches from aggressive contrast hypotheses.
                if(scale>1&&(result.getBarcodeFormat()==BarcodeFormat.UPC_E||result.getBarcodeFormat()==BarcodeFormat.EAN_8))return;
                Witness hit=new Witness(result,bits.getSize(),reversed,offset,scale,y);
                if(hit.code.isEmpty()||hit.span<48)return;
                for(Witness prior:votes){
                    if(prior.agrees(hit)){remember(confirmed,hit.code,hit.format);return;}
                    if(prior.y==y&&prior.code.equals(hit.code))return;
                }
                if(votes.size()<64)votes.add(hit);
            }catch(ReaderException ignored){}
        }
    }
    private static void straight(LuminanceSource axis,Rows rows,long end){
        int w=axis.getWidth(),h=axis.getHeight();
        for(int part=0;part<3;part++){
            int left=part==2?w*2/5:0,size=part==0?w:w*3/5;
            if(size<60)continue;
            LuminanceSource stripe=part==0?axis:new LuminanceSource(size,h){
                byte[] whole;
                public byte[] getRow(int y,byte[] row){
                    whole=axis.getRow(y,whole);
                    if(row==null||row.length<size)row=new byte[size];
                    System.arraycopy(whole,left,row,0,size);return row;
                }
                public byte[] getMatrix(){throw new UnsupportedOperationException();}
            };
            GlobalHistogramBinarizer bin=new GlobalHistogramBinarizer(stripe);
            BitArray bits=null;
            for(int y=1;y<h;y+=Math.max(2,h/240)){
                if(android.os.SystemClock.elapsedRealtime()>=end||rows.confirmed.size()>1)return;
                try{bits=bin.getBlackRow(y,bits);}catch(NotFoundException e){continue;}
                rows.sample(bits,false,left,1,y);bits.reverse();rows.sample(bits,true,left,1,y);
            }
        }
    }
    // Estimate a likely band of parallel bars by comparing transverse and
    // longitudinal gradients. Only static photos pay for this fallback.
    private static final class Band {
        int x,y,score;
        boolean vertical;
        void locate(byte[] data,int w,int h,boolean transpose){
            int width=transpose?h:w,height=transpose?w:h,dx=transpose?w:1,dy=transpose?1:w;
            if(width<224||height<80)return;
            int[] sums=new int[width+1];
            for(int j=6;j<height-6;j+=6){
                int sum=0;
                for(int i=1;i<width-1;i+=2){
                    int k=j*dy+i*dx;
                    int cross=Math.abs((data[k+dx]&255)-(data[k-dx]&255));
                    int along=Math.abs((data[k+dy*4]&255)-(data[k-dy*4]&255));
                    sum+=Math.min(120,cross)-Math.min(120,along);
                    sums[i]=sum;
                    if(i>=161&&sum-sums[i-160]>score){
                        score=sum-sums[i-160];x=i-80;y=j;vertical=transpose;
                    }
                }
            }
        }
    }
    private static void refine(byte[] data,int w,int h,Rows rows,long end){
        Band b=new Band();b.locate(data,w,h,false);b.locate(data,w,h,true);
        if(b.score<1800)return;
        int width=b.vertical?h:w,height=b.vertical?w:h,dx=b.vertical?w:1,dy=b.vertical?1:w;
        // For each slope, keep votes separate so intersecting lines cannot confirm each other.
        // Interpolate around the local threshold for fractional bar widths.
        // Narrower symbols need a tighter window to avoid unrelated guard patterns.
        int[] line=new int[420],range=new int[420],minimum=new int[420];
        BitArray wide=new BitArray(4*360),narrow=new BitArray(4*300);
        for(int tilt:new int[]{0,-3,3,-1,1,-2,2}){
            for(int sign:new int[]{1,-1}){
                rows.votes.clear();
                for(int step=0;step<150;step++){
                    if(android.os.SystemClock.elapsedRealtime()>=end)return;
                    int y=b.y+(step%2==0?1:-1)*((step+1)/2);
                    int first=line.length,last=-1;
                    for(int i=0;i<line.length;i++){
                        int x=b.x+(i-210)*sign,j=y+(x-b.x)*tilt/10;
                        if(x<0||x>=width||j<0||j>=height)continue;
                        first=Math.min(first,i);last=i;line[i]=data[j*dy+x*dx]&255;
                    }
                    if(last-first<100)continue;
                    for(int radius:new int[]{12,10}){
                        BitArray bits=radius==12?wide:narrow;
                        // Keep the far quiet zone when suppressing leading print.
                        int limit=390,start=limit-bits.getSize()/4;
                        for(int i=start;i<limit;i++){
                            int lo=255,hi=0;
                            for(int j=Math.max(first,i-radius);j<=Math.min(last,i+radius);j++){
                                lo=Math.min(lo,line[j]);hi=Math.max(hi,line[j]);
                            }
                            minimum[i]=lo;range[i]=hi-lo;
                        }
                        for(int level:new int[]{55,50}){
                            bits.clear();
                            // Never extend a cropped guard with invented white pixels.
                            if(first>start)bits.setRange(0,4*(first-start));
                            if(last<limit)bits.setRange(4*(last-start),bits.getSize());
                            for(int i=Math.max(first,start);i<Math.min(last,limit);i++){
                                if(range[i]<18)continue;
                                int threshold=4*(minimum[i]+range[i]*level/100);
                                for(int k=0;k<4;k++)if((4-k)*line[i]+k*line[i+1]<threshold)bits.set(4*(i-start)+k);
                            }
                            rows.sample(bits,false,0,4,y);
                            if(!rows.confirmed.isEmpty())return;
                        }
                    }
                }
            }
        }
    }
    static final String AMBIGUOUS="AMBIGUOUS";
    private static String[] linearPhoto(byte[] gray,int w,int h){
        long end=android.os.SystemClock.elapsedRealtime()+1800;
        Rows rows=new Rows();
        straight(new PlanarYUVLuminanceSource(gray,w,h,0,0,w,h,false),rows,end);
        rows.votes.clear();straight(new Columns(gray,w,h),rows,end);
        if(rows.confirmed.isEmpty())refine(gray,w,h,rows,end);
        if(rows.confirmed.size()>1)return new String[]{"",AMBIGUOUS};
        return rows.confirmed.size()==1?rows.confirmed.values().iterator().next():null;
    }
    static String[] read(Bitmap bitmap){
        int w=bitmap.getWidth(),h=bitmap.getHeight();
        byte[] gray=new byte[w*h];int[] row=new int[w];
        for(int y=0;y<h;y++){bitmap.getPixels(row,0,w,0,y,w,1);for(int x=0;x<w;x++){int c=row[x];gray[y*w+x]=(byte)(((((c>>16)&255)*306)+(((c>>8)&255)*601)+((c&255)*117))>>10);}}
        String other="";String[] matrix=null;
        long stop=android.os.SystemClock.elapsedRealtime()+8000;
        matrixSearch: {
            byte[] data=gray;int cw=w,ch=h;
            for(int angle=0;angle<4;angle++){
                LuminanceSource full=new PlanarYUVLuminanceSource(data,cw,ch,0,0,cw,ch,false);
                for(float[] g:REGIONS){
                    int left=(int)(cw*g[0]),top=(int)(ch*g[1]),right=(int)(cw*g[2]),bottom=(int)(ch*g[3]);
                    if(right-left<32||bottom-top<32)continue;
                    LuminanceSource crop=full.crop(left,top,right-left,bottom-top);
                    Result r=tryDecode(crop,MATRIX,false,false);
                    if(r==null)r=tryDecode(crop,MATRIX,false,true);
                    if(r!=null){
                        if(excise(r))return new String[]{"",EGAIS};
                        String product=fromResult(r);
                        other=r.getBarcodeFormat().name();
                        if(!product.isEmpty()){matrix=new String[]{product,other};break matrixSearch;}
                    }
                    if(android.os.SystemClock.elapsedRealtime()>stop&&angle>0)break;
                }
                if(android.os.SystemClock.elapsedRealtime()>stop&&angle>0)break;
                if(angle<3){byte[] next=new byte[data.length];for(int y=0;y<ch;y++)for(int x=0;x<cw;x++)next[x*ch+ch-1-y]=data[y*cw+x];data=next;int t=cw;cw=ch;ch=t;}
            }
        }
        String[] result=linearPhoto(gray,w,h);
        if(matrix!=null){
            if(result!=null&&!WineCodes.variants(matrix[0]).contains(result[0]))return new String[]{"",AMBIGUOUS};
            return matrix;
        }
        return result==null?new String[]{"",other}:result;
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
        byte[] rows=new byte[Math.max(w,h)*5],buffer=new byte[Math.max(w,h)];
        for(int center:new int[]{50,35,65,20,80,43,57,10,90}){
            for(LuminanceSource axis:new LuminanceSource[]{vertical,full}){
                if(android.os.SystemClock.elapsedRealtime()>=until||found.size()>=4)return new ArrayList<>(found.values());
                int mid=axis.getHeight()*center/100;
                for(int k=0;k<5;k++)System.arraycopy(axis.getRow(mid+k-2,buffer),0,rows,k*axis.getWidth(),axis.getWidth());
                LuminanceSource strip=new PlanarYUVLuminanceSource(rows,axis.getWidth(),5,0,0,axis.getWidth(),5,false);
                Result hit=tryDecode(strip,LINEAR,true,false);
                if(hit!=null&&(hit.getBarcodeFormat()==BarcodeFormat.UPC_E||hit.getBarcodeFormat()==BarcodeFormat.EAN_8)
                        &&!checkShort(hit,axis,mid-2)){rejected[0]++;continue;}
                collect(hit,strip,found,rejected);
            }
        }
        for(float[] g:new float[][]{{.24f,.15f,.52f,.70f},{0,0,1,1},{0,0,.58f,1},{.42f,0,.58f,1},{0,0,1,.58f},{0,.42f,1,.58f}}){
            if(android.os.SystemClock.elapsedRealtime()>=until||found.size()>=4)break;
            LuminanceSource crop=full.crop((int)(g[0]*w),(int)(g[1]*h),(int)(g[2]*w),(int)(g[3]*h));
            collect(tryDecode(crop,MATRIX,false,false),crop,found,rejected);
        }
        return new ArrayList<>(found.values());
    }
    // A stationary partial EAN can repeatedly look like a short symbol.
    // Probe nearby rows only on a short hit. Frame confirmation stays separate.
    private static boolean checkShort(Result hit,LuminanceSource axis,int top){
        int y=top+Math.round(hit.getResultPoints()[0].getY());
        boolean reverse=hit.getResultPoints()[0].getX()>hit.getResultPoints()[1].getX();
        com.google.zxing.oned.MultiFormatUPCEANReader reader=new com.google.zxing.oned.MultiFormatUPCEANReader(null);
        Witness first=new Witness(hit,axis.getWidth(),false,0,1,y);
        GlobalHistogramBinarizer bin=new GlobalHistogramBinarizer(axis);
        int delta=Math.max(4,(int)Math.ceil(first.span*.012));
        for(int k:new int[]{delta,-delta,delta*2,-delta*2}){
            if(y+k<0||y+k>=axis.getHeight())continue;
            try{
                BitArray bits=bin.getBlackRow(y+k,null);
                if(reverse)bits.reverse();
                Result nearby=reader.decodeRow(y+k,bits,null);
                if(first.agrees(new Witness(nearby,axis.getWidth(),reverse,0,1,y+k)))return true;
            }catch(ReaderException ignored){}
        }
        return false;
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
