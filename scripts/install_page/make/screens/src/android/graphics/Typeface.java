package android.graphics;

/** android.graphics.Typeface as a CSS font. */
public class Typeface {
    private final String weight,family;
    private Typeface(String weight,String family){this.weight=weight;this.family=family;}
    String css(float size){return weight+" "+size+"px "+family;}
    private static final String SANS="i30Roboto,Roboto,system-ui,'Apple SD Gothic Neo','Malgun Gothic','Noto Sans KR',sans-serif";
    public static final int NORMAL=0,BOLD=1;
    public static final Typeface DEFAULT=new Typeface("400",SANS),DEFAULT_BOLD=new Typeface("700",SANS),MONOSPACE=new Typeface("400","i30Mono,'Droid Sans Mono',ui-monospace,Menlo,Consolas,monospace");
    private static final Typeface LIGHT=new Typeface("300",SANS);
    public static Typeface create(String family,int style){return style==BOLD?DEFAULT_BOLD:"sans-serif-light".equals(family)?LIGHT:DEFAULT;}
    public static Typeface createFromFile(java.io.File f){return createFromFile(f.getName());}
    /** A face the page loaded with @font-face, by file name. */
    public static Typeface createFromFile(String path){return new Typeface("400",(path.contains("chakra_petch_bold")?"i30ChakraBold":path.contains("chakra")?"i30Chakra":path.contains("Galmuri")?"i30Pixel":"i30Roboto")+","+SANS);}
}
