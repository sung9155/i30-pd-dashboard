package com.veloster.vehicle;

/** Plain Java: host-tested (SecondDisplayReviewTest). */
public final class PhoneText {
    private PhoneText(){}
    /** The phone app's words in the app language (UiText, translations/en.json): the whole text, else its parts: a mark in
     *  front, "name: value", " · " pieces, a number word before or after. Korean: unchanged. */
    public static String tr(String s){
        if(s==null||s.isEmpty()||"ko".equals(com.veloster.i18n.UiText.language()))return s;
        String w=com.veloster.i18n.UiText.t(s);if(!w.equals(s))return w;
        java.util.regex.Matcher over=OVER_ODO.matcher(s);   // the car's refusal comes with its numbers in (RemoteEdits): before ": " cuts it
        if(over.matches())return tr(over.group(1))+com.veloster.i18n.UiText.t(OVER_ODO_KEY).replace("%2$,d",over.group(2)).replace("%1$,d",over.group(3));
        int n=s.indexOf('\n');if(n>0)return tr(s.substring(0,n))+"\n"+tr(s.substring(n+1));   // a row's second line (Sheet): each line on its own
        for(String p:MARKS)if(s.startsWith(p)&&s.length()>p.length())return p+tr(s.substring(p.length()));
        int i=s.indexOf(": ");if(i>0)return tr(s.substring(0,i))+": "+tr(s.substring(i+2));
        if(s.endsWith(":"))return tr(s.substring(0,s.length()-1))+":";
        i=s.indexOf(" · ");if(i>0)return tr(s.substring(0,i))+" · "+tr(s.substring(i+3));
        i=s.indexOf(' ');if(i>0&&!korean(s.substring(0,i)))return s.substring(0,i+1)+tr(s.substring(i+1));
        i=s.lastIndexOf(' ');if(i>0&&!korean(s.substring(i+1)))return tr(s.substring(0,i))+s.substring(i);
        java.util.regex.Matcher m=NUM_UNIT.matcher(s);   // "15초" → "15 s"
        if(m.matches()){String u=com.veloster.i18n.UiText.t(m.group(2));if(!u.equals(m.group(2)))return m.group(1)+" "+u;}
        if(s.indexOf(' ')>0){StringBuilder b=new StringBuilder();   // "1분 15초" → "1 min 15 s": only when every word turns
            for(String x:s.split(" ",-1)){String t=tr(x);if(t.equals(x)&&korean(x))return s;if(b.length()>0)b.append(' ');b.append(t);}
            return b.toString();}
        return s;
    }
    private static final String OVER_ODO_KEY="계기판(%2$,d km)보다 큼: %1$,d km";
    private static final java.util.regex.Pattern OVER_ODO=java.util.regex.Pattern.compile("(.*?)\\Q"+OVER_ODO_KEY.replace("%2$,d","\\E([0-9,]+)\\Q").replace("%1$,d","\\E([0-9,]+)\\Q")+"\\E",java.util.regex.Pattern.DOTALL);
    private static final java.util.regex.Pattern NUM_UNIT=java.util.regex.Pattern.compile("([0-9]+)([\\x{ac00}-\\x{d7a3}]+)");
    private static final String[] MARKS={"## ","▶ ","⊘ ","! ","· ","ⓘ ","＋ ","   ","\n"};
    private static boolean korean(String s){for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c>=0xac00&&c<=0xd7a3)return true;}return false;}
}
