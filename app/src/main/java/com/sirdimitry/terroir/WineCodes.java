package com.sirdimitry.terroir;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local GS1 product identifier extraction. Does not resolve URLs or retain serials. */
final class WineCodes {
    private static final Pattern AI01=Pattern.compile("^\\(01\\)([0-9]{14})(?=$|\\()");
    private static final Pattern RAW01=Pattern.compile("^01([0-9]{14})(?=$|[\\u001d]|(?:10|11|15|17|21|91|92|93))");
    private static final Pattern LINK01=Pattern.compile("(?:^|/)01/([0-9]{14})(?:/|$)");
    static boolean valid(String code){
        if(code==null||!code.matches("(?:[0-9]{8}|[0-9]{12}|[0-9]{13}|[0-9]{14})"))return false;
        int sum=0,weight=3;
        for(int i=code.length()-2;i>=0;i--){sum+=(code.charAt(i)-'0')*weight;weight=4-weight;}
        return (10-sum%10)%10==code.charAt(code.length()-1)-'0';
    }
    static String parse(String raw){
        if(raw==null)return "";
        String s=raw.trim();
        // AIM symbology identifiers from readers, including GS1 DataMatrix and GS1 QR.
        if(s.startsWith("]d2")||s.startsWith("]Q3")||s.startsWith("]C1"))s=s.substring(3);
        if(valid(s))return s;
        Matcher m=AI01.matcher(s);
        if(m.find()&&valid(m.group(1)))return m.group(1);
        m=RAW01.matcher(s);
        if(m.find()&&valid(m.group(1)))return m.group(1);
        try{
            URI u=URI.create(s);
            if(("https".equalsIgnoreCase(u.getScheme())||"http".equalsIgnoreCase(u.getScheme()))&&u.getHost()!=null){
                m=LINK01.matcher(u.getPath()==null?"":u.getPath());
                if(m.find()&&valid(m.group(1)))return m.group(1);
            }
        }catch(IllegalArgumentException ignored){}
        return "";
    }
    // Verified retail identity only (bottle EAN and public Lenta product page).
    // No serial, year, price or stock are encoded by this crosswalk.
    static String lentaId(String code){
        return variants(code).contains("3770024790009")?"640978":"";
    }
    static String lentaGtin(String id){return "640978".equals(id)?"3770024790009":"";}
    static LinkedHashSet<String> variants(String raw){
        LinkedHashSet<String> set=new LinkedHashSet<>();
        String v=parse(raw);if(v.isEmpty())return set;
        set.add(v);String padded=("00000000000000"+v);padded=padded.substring(padded.length()-14);
        for(int length:new int[]{13,12,8,14}){
            int drop=14-length;
            if(padded.substring(0,drop).matches("0*")){String c=padded.substring(drop);if(valid(c))set.add(c);}
        }
        return set;
    }
}
