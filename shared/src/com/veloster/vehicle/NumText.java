package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

/**
 * Canvas.drawText for readouts, with every digit centred in a cell as wide as the widest digit of the paint's face and
 * every sign (+ and -) in one cell as wide as the wider of the two: a narrow "1" (the unit's Mobis Bold has one) or a "-" turning
 * into "+" no longer moves the rest of the number. The same idea as HeaderClock (PR #9) for every screen: the text()
 * helpers of the renderers call draw() instead of c.drawText().
 * Only the leading numeric run is laid out this way ("88", "-0.52", "1:23.456", "12.5" of "12.5 bar"); what follows it ("km/h") is
 * drawn as one string after it, and a text that does not start with a number is drawn as before.
 * Cost: a glyph that already fills its cell (every digit of a tabular face, every digit but "1" in Mobis Bold) needs no cell,
 * so a number without a narrow glyph is the one drawText it always was, and one with them is drawn in runs: the narrow glyphs
 * each in the middle of their cell, what lies between in one drawText. Widths are cached per face / size / scaleX (no
 * measureText for digits in a frame). Honours the paint's align (set LEFT while drawing, restored). Host-tested (NumTextTest).
 */
public final class NumText {
    private NumText(){}
    private static final int SLOTS=48;
    private static final String[] CH=new String[128];
    static{for(int i=0;i<128;i++)CH[i]=String.valueOf((char)i);}
    /** Widths of one (face, size, scaleX): the digit cell and each digit's own width, the sign cell, other glyphs measured on first use. */
    private static final class Cell{Typeface face;float size,sx,digit,sign;final float[] dw=new float[10],w=new float[128],xw=new float[8];final char[] xc=new char[8];int xn;}   // xc/xw: the first 8 non-ASCII glyphs (—, −, °)
    private static final Cell[] CELLS=new Cell[SLOTS];
    private static int next;
    private static synchronized Cell cell(Paint p){
        Typeface f=p.getTypeface();float sz=p.getTextSize(),sx=p.getTextScaleX();
        for(Cell c:CELLS)if(c!=null&&c.size==sz&&c.sx==sx&&c.face==f)return c;
        Cell c=new Cell();c.face=f;c.size=sz;c.sx=sx;
        for(int d=0;d<10;d++){c.dw[d]=p.measureText(CH['0'+d]);c.digit=Math.max(c.digit,c.dw[d]);}
        c.sign=Math.max(p.measureText("+"),p.measureText("-"));
        java.util.Arrays.fill(c.w,-1);
        CELLS[next]=c;next=(next+1)%SLOTS;return c;
    }
    private static boolean sign(char ch){return ch=='+'||ch=='-';}
    private static boolean glyph(char ch){return ch>='0'&&ch<='9'||sign(ch)||ch=='−'||ch=='.'||ch==','||ch==':'||ch=='/'||ch=='%'||ch=='°'||ch==' ';}
    /** Length of the leading numeric run: glyphs only, holding a digit, without spaces at its end (those stay with the unit); else 0. */
    static int run(String s){
        int n=0;boolean digit=false;
        while(n<s.length()&&glyph(s.charAt(n))){if(s.charAt(n)>='0'&&s.charAt(n)<='9')digit=true;n++;}
        if(!digit)return 0;
        while(n>0&&s.charAt(n-1)==' ')n--;
        return n;
    }
    /** The glyph's own advance. */
    private static float own(Cell c,Paint p,char ch){
        if(ch>='0'&&ch<='9')return c.dw[ch-'0'];
        if(ch>=128)synchronized(c){for(int i=0;i<c.xn;i++)if(c.xc[i]==ch)return c.xw[i];
            float w=p.measureText(String.valueOf(ch));if(c.xn<c.xc.length){c.xc[c.xn]=ch;c.xw[c.xn++]=w;}return w;}   // locked: the floating window and the dashboard draw on two threads
        float w=c.w[ch];if(w<0)c.w[ch]=w=p.measureText(CH[ch]);return w;
    }
    /** One glyph's own advance at p's face / size, cached like the digits (fittedNumber's '.', '-', ' '). */
    static float advance(Paint p,char ch){return own(cell(p),p,ch);}
    /** The one-char String, shared for ASCII (no allocation in a frame). */
    static String str(char ch){return ch<128?CH[ch]:String.valueOf(ch);}
    /** The width the glyph takes in the layout: the digit or sign cell, else its own advance. */
    private static float slot(Cell c,Paint p,char ch){return ch>='0'&&ch<='9'?c.digit:sign(ch)?c.sign:own(c,p,ch);}
    /** width() of the last 32 (text, face, size, scaleX) one renderer asked for: names, titles and units are the same words
     *  each frame (the capsule floating window measured 11 a frame, 전체 조망 15). One per drawing thread. */
    static final class Memo{
        private final String[] s=new String[32];private final Typeface[] f=new Typeface[32];private final float[] sz=new float[32],sx=new float[32],w=new float[32];private int next;
        float width(String t,Paint p){Typeface pf=p.getTypeface();float ps=p.getTextSize(),px=p.getTextScaleX();
            for(int i=0;i<32;i++)if(f[i]==pf&&sz[i]==ps&&sx[i]==px&&t.equals(s[i]))return w[i];
            float r=NumText.width(t,p);int i=next;next=(i+1)&31;s[i]=t;f[i]=pf;sz[i]=ps;sx[i]=px;w[i]=r;return r;}
    }
    /** Width draw() gives s: the run in cells, the rest as measured. */
    public static float width(String s,Paint p){
        int n=run(s);if(n==0)return p.measureText(s);
        Cell c=cell(p);float t=0;for(int i=0;i<n;i++)t+=slot(c,p,s.charAt(i));
        return n==s.length()?t:t+p.measureText(s,n,s.length());
    }
    // ---- the phone's smallest text (owner 12-26: read at arm's length). The car's screens are drawn there in pieces, each at its own
    // scale, so a 13 px caption came out at 6 to 9 dp. Every renderer's words pass here: one that would be smaller is drawn at LEAST_DP.
    // The car sets no pieces: nothing changes there.
    /** dp: a capital of 1.2 mm on a Mi A1 (0.166 mm a dp), 6.8 arc minutes at 60 cm: read with an eyesight of 0.75. */
    public static final float LEAST_DP=10;
    /** {l, t, r, b, dp a car px} of each piece of the page being drawn, 5 numbers each; null: not on the phone. */
    private static float[] pieces;
    static void pieces(float[] p){pieces=p;}
    static float[] pieces(){return pieces;}
    /** The widest the next word may get (fitText's box), 0: no box. */
    static float room;
    /** A unit beside its number may be this small: read with the number, known by its place. */
    public static final float UNIT_DP=8;
    /** A value to be read while driving: a digit of 1.4 mm, 8.2 arc minutes at 60 cm. */
    public static final float VALUE_DP=12;
    private static final java.util.Set<String> UNITS=new java.util.HashSet<String>(java.util.Arrays.asList("rpm","RPM","km/h","KM/H","°C","°","%","bar","BAR","psi","V","v","°/s","Nm","N·m","PS","G","g","km","kPa","L/h","km/L","s","m"));
    public static boolean unit(String s){return UNITS.contains(s.trim());}
    /** size at (x, y), or the size that is dp there; where two pieces show it, on the larger one. */
    static float least(float size,float x,float y,float dp){
        float[] q=pieces;if(q==null)return size;float yy=y-size*.3f,k=0;
        for(int i=0;i<q.length;i+=5)if(x>=q[i]-1&&x<=q[i+2]+1&&yy>=q[i+1]&&yy<=q[i+3])k=Math.max(k,q[i+4]);
        return k>0?Math.max(size,dp/k):size;
    }
    public static void draw(Canvas c,String s,float x,float y,Paint p){
        if(pieces==null){put(c,s,x,y,p);return;}
        float size=p.getTextSize(),z=least(size,x,y,unit(s)?UNIT_DP:LEAST_DP);
        if(z>size&&room>0){float w=width(s,p);if(w>0)z=Math.max(size,Math.min(z,size*room/w));}
        if(z<=size){put(c,s,x,y,p);return;}
        p.setTextSize(z);try{put(c,s,x,y,p);}finally{p.setTextSize(size);}
    }
    private static void put(Canvas c,String s,float x,float y,Paint p){
        int n=run(s);if(n==0){c.drawText(s,x,y,p);return;}
        Cell k=cell(p);
        float t=0;boolean odd=false;
        for(int i=0;i<n;i++){char ch=s.charAt(i);float sl=slot(k,p,ch);t+=sl;if(sl!=own(k,p,ch))odd=true;}
        if(!odd){c.drawText(s,x,y,p);return;}   // every glyph fills its cell: nothing to centre
        Paint.Align a=p.getTextAlign();
        float left=x;
        if(a!=Paint.Align.LEFT){
            float all=n<s.length()?t+p.measureText(s,n,s.length()):t;
            left=a==Paint.Align.CENTER?x-all/2:x-all;
            p.setTextAlign(Paint.Align.LEFT);
        }
        int from=0;float at=left,runW=0;   // [from, i) is drawn in one piece: glyphs that fill their cell, at `at`
        for(int i=0;i<n;i++){
            char ch=s.charAt(i);float sl=slot(k,p,ch),o=own(k,p,ch);
            if(sl==o){runW+=sl;continue;}
            if(i>from)c.drawText(s,from,i,at,y,p);
            at+=runW;
            if(ch!=' ')c.drawText(s,i,i+1,at+(sl-o)/2,y,p);
            at+=sl;from=i+1;runW=0;
        }
        if(from<s.length())c.drawText(s,from,s.length(),at,y,p);   // the last run and the unit
        if(a!=Paint.Align.LEFT)p.setTextAlign(a);
    }
}
