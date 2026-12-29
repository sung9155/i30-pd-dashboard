package android.graphics;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayDeque;

/** Preview-only Java2D stand-in for the android.graphics.Canvas calls the dashboard renderers make. */
public class Canvas {
    /** Test hook: draw calls so far (FloatCostTest: canvas operations per frame). */
    public static long ops;
    private final Graphics2D g;
    private final ArrayDeque<Object[]> stack=new ArrayDeque<>();
    public Canvas(Graphics2D g){this.g=g;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);}
    /** A gradient's colour at the paint's alpha: the device multiplies the two. */
    private static Color al(int c,Paint p){return new Color(c&0xffffff|(c>>>24)*(p.color>>>24)/255<<24,true);}
    private void apply(Paint p){
        if(p.shader instanceof LinearGradient){LinearGradient s=(LinearGradient)p.shader;
            if(s.colors!=null){Color[] cs=new Color[s.colors.length];for(int i=0;i<cs.length;i++)cs[i]=al(s.colors[i],p);
                g.setPaint(new java.awt.LinearGradientPaint(s.x0,s.y0,s.x1,s.y1,s.pos,cs));}
            else g.setPaint(new java.awt.GradientPaint(s.x0,s.y0,al(s.c0,p),s.x1,s.y1,al(s.c1,p)));}
        else if(p.shader instanceof RadialGradient){RadialGradient s=(RadialGradient)p.shader;Color[] cs=new Color[s.colors.length];for(int i=0;i<cs.length;i++)cs[i]=al(s.colors[i],p);
            g.setPaint(new java.awt.RadialGradientPaint(s.x,s.y,s.r,s.pos,cs));}
        else g.setColor(new Color(p.color,true));
        g.setStroke(new BasicStroke(Math.max(p.width,1),p.cap==Paint.Cap.ROUND?BasicStroke.CAP_ROUND:BasicStroke.CAP_BUTT,BasicStroke.JOIN_ROUND));
    }
    private void shape(Shape s,Paint p){apply(p);if(p.style==Paint.Style.STROKE)g.draw(s);else g.fill(s);}
    public int save(){stack.push(new Object[]{g.getTransform(),g.getClip()});return stack.size();}
    public void restore(){Object[] s=stack.pop();g.setTransform((AffineTransform)s[0]);g.setClip((Shape)s[1]);}
    public void restoreToCount(int n){while(stack.size()>=n)restore();}
    public void scale(float x,float y){g.scale(x,y);}
    public void translate(float x,float y){g.translate(x,y);}
    public void rotate(float deg){g.rotate(Math.toRadians(deg));}
    public void rotate(float deg,float px,float py){g.rotate(Math.toRadians(deg),px,py);}
    public void drawBitmap(Bitmap b,float x,float y,Paint p){ops++;if(b!=null&&b.isRecycled())throw new RuntimeException("Canvas: trying to use a recycled bitmap");if(b==null||b.img==null)return;
        java.awt.Composite cw=g.getComposite();int a=p==null?255:p.color>>>24;if(a<255)g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER,a/255f));
        g.drawImage(b.img,Math.round(x),Math.round(y),null);g.setComposite(cw);}
    public boolean clipRect(float l,float t,float r,float b){g.clip(new Rectangle2D.Float(l,t,r-l,b-t));return true;}
    public boolean clipPath(Path p){g.clip(p.shape);return true;}
    public void drawColor(int color){ops++;AffineTransform t=g.getTransform();g.setTransform(new AffineTransform());g.setColor(new Color(color,true));
        g.fillRect(0,0,10000,10000);g.setTransform(t);}
    public void drawRect(float l,float t,float r,float b,Paint p){ops++;shape(new Rectangle2D.Float(l,t,r-l,b-t),p);}
    public void drawRoundRect(RectF r,float rx,float ry,Paint p){ops++;shape(new RoundRectangle2D.Float(r.left,r.top,r.right-r.left,r.bottom-r.top,rx*2,ry*2),p);}
    public void drawCircle(float x,float y,float radius,Paint p){ops++;shape(new Ellipse2D.Float(x-radius,y-radius,radius*2,radius*2),p);}
    public void drawLine(float x,float y,float x2,float y2,Paint p){ops++;apply(p);g.draw(new Line2D.Float(x,y,x2,y2));}
    public void drawLines(float[] pts,int off,int n,Paint p){long o=ops;for(int i=off;i+3<off+n;i+=4)drawLine(pts[i],pts[i+1],pts[i+2],pts[i+3],p);ops=o+1;}   // one batch on the device
    public void drawPoints(float[] pts,int off,int n,Paint p){for(int i=off;i+1<off+n;i+=2)drawCircle(pts[i],pts[i+1],Math.max(.5f,p.width/2),p);}
    /** Draw the meshes too (CassetteDeckTest); off, the tube picture of 레트로 is left out as ever. */
    public static boolean mesh;
    public void drawBitmapMesh(Bitmap b,int cols,int rows,float[] v,int vo,int[] colors,int co,Paint p){ops++;if(!mesh)return;
        if(b.isRecycled())throw new RuntimeException("Canvas: trying to use a recycled bitmap");
        double w=b.img.getWidth()/(double)cols,h=b.img.getHeight()/(double)rows;java.awt.Shape was=g.getClip();
        for(int y=0;y<rows;y++)for(int x=0;x<cols;x++)for(int k=0;k<2;k++){   // two triangles a cell: (0,0)(1,0)(0,1) and (1,1)(0,1)(1,0)
            int a=vo+2*((y+k)*(cols+1)+x+k),q=vo+2*((y+k)*(cols+1)+x+1-k),d=vo+2*((y+1-k)*(cols+1)+x+k);double s=k==0?1:-1;
            AffineTransform t=new AffineTransform((v[q]-v[a])/w*s,(v[q+1]-v[a+1])/w*s,(v[d]-v[a])/h*s,(v[d+1]-v[a+1])/h*s,0,0);t.translate(-(x+k)*w,-(y+k)*h);
            t.preConcatenate(AffineTransform.getTranslateInstance(v[a],v[a+1]));
            java.awt.geom.Path2D.Float o=new java.awt.geom.Path2D.Float();o.moveTo(v[a],v[a+1]);o.lineTo(v[q],v[q+1]);o.lineTo(v[d],v[d+1]);o.closePath();g.clip(o);g.drawImage(b.img,t,null);g.setClip(was);}}
    public void drawPath(Path path,Paint p){ops++;shape(path.shape,p);}
    // Android sweeps clockwise from 3 o'clock; Java2D counter-clockwise, hence the negated angles.
    /** Test hook: each drawArc as {width, height, start, sweep, stroke} (FloatCostTest: 4.2 bakes every new arc shape into a texture). */
    public static java.util.function.Consumer<float[]> arcHook;
    public void drawArc(RectF r,float start,float sweep,boolean center,Paint p){ops++;if(arcHook!=null)arcHook.accept(new float[]{r.right-r.left,r.bottom-r.top,start,sweep,p.width});
        shape(new Arc2D.Float(r.left,r.top,r.right-r.left,r.bottom-r.top,-start,-sweep,center?Arc2D.PIE:Arc2D.OPEN),p);}
    /** Draws into a Bitmap (the layouts' pixel-art caches). */
    /** Canvases made over a bitmap (a cache baked): FadeBakeTest counts them. */
    public static int bitmapCanvases;
    public Canvas(Bitmap b){this(b.img.createGraphics());bitmapCanvases++;on=b;}
    // Pixel art: nearest neighbour unless the paint asks for filtering. Album art (no image) draws nothing.
    public void drawBitmap(Bitmap b,Object src,RectF dst,Paint p){ops++;if(b!=null&&b.isRecycled())throw new RuntimeException("Canvas: trying to use a recycled bitmap");
        if(b==null||b.img==null)return;
        Rect s=src instanceof Rect?(Rect)src:null;
        int sx=s==null?0:s.left,sy=s==null?0:s.top,sw=s==null?b.img.getWidth():s.right-s.left,sh=s==null?b.img.getHeight():s.bottom-s.top;
        if(p!=null&&p.flags==6){smooth(b.img.getSubimage(sx,sy,sw,sh),dst,p);return;}   // the baked dial: turned, tinted, at a fraction of a pixel
        Object was=g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,p!=null&&(p.flags&2)!=0?RenderingHints.VALUE_INTERPOLATION_BILINEAR:RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        java.awt.Composite cw=g.getComposite();int a=p==null?255:p.color>>>24;   // the paint's alpha (the 음악 screen's crossfades)
        if(a<255)g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER,a/255f));
        g.drawImage(b.img,Math.round(dst.left),Math.round(dst.top),Math.round(dst.right),Math.round(dst.bottom),sx,sy,sx+sw,sy+sh,null);
        g.setComposite(cw);
        if(was!=null)g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,was);
    }
    private void smooth(java.awt.image.BufferedImage i,RectF dst,Paint p){
        int w=i.getWidth(),h=i.getHeight(),m=p.light==null?0xffffff:p.light.mul;int[] px=i.getRGB(0,0,w,h,null,0,w);
        if(p.light!=null)for(int k=0;k<px.length;k++){int v=px[k];px[k]=v&0xff000000|((v>>16&255)*(m>>16&255)/255)<<16|((v>>8&255)*(m>>8&255)/255)<<8|(v&255)*(m&255)/255;}
        // a clear margin, so a turned picture's edge is smoothed (as the GPU does)
        java.awt.image.BufferedImage e=new java.awt.image.BufferedImage(w+2,h+2,java.awt.image.BufferedImage.TYPE_INT_ARGB);e.setRGB(1,1,w,h,px,0,w);
        java.awt.image.BufferedImage q=new java.awt.image.BufferedImage(w+2,h+2,java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);q.createGraphics().drawImage(e,0,0,null);
        java.awt.Composite cw=g.getComposite();g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER,(p.color>>>24)/255f));
        Object was=g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        AffineTransform t=new AffineTransform();t.translate(dst.left,dst.top);t.scale((dst.right-dst.left)/w,(dst.bottom-dst.top)/h);t.translate(-1,-1);
        g.drawImage(q,t,null);
        g.setComposite(cw);if(was!=null)g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,was);}
    // Like Android's font fallback: Roboto for the glyphs it has, the CJK base font for the rest (Hangul).
    public void drawText(String s,int start,int end,float x,float y,Paint p){drawText(s.substring(start,end),x,y,p);}
    /** Test hook: each drawText as (text, {left, right, baseline, size, rgb}) in the target's pixels (FloatFitTest; rgb: the
     *  paint's colour without alpha, exact in a float, LyricSizeTest). */
    public static java.util.function.BiConsumer<String,float[]> textHook;
    /** The canvas of the text textHook hears, and the bitmap it draws into (null: the picture itself; SecondDisplayFillTest). */
    public static Canvas drawing;public Bitmap on;
    /** Turned: textHook's box does not hold for a word along a turned line. */
    public boolean turned(){return Math.abs(g.getTransform().getShearX())>1e-3;}
    public void drawText(String s,float x,float y,Paint p){ops++;
        apply(p);
        float w=measure(p,s),at=p.align==Paint.Align.CENTER?x-w/2:p.align==Paint.Align.RIGHT?x-w:x;
        if(textHook!=null&&!s.isEmpty()){drawing=this;AffineTransform t=g.getTransform();double sx=t.getScaleX();
            textHook.accept(s,new float[]{(float)(at*sx+t.getTranslateX()),(float)((at+w)*sx+t.getTranslateX()),(float)(y*t.getScaleY()+t.getTranslateY()),(float)(p.size*sx),(float)(p.color&0xffffff)});}
        if(p.shR>0){shadow(s,at,y,p);apply(p);}
        for(int i=0,j;i<s.length();i=j){Font f=fontFor(p,s.charAt(i));
            for(j=i+1;j<s.length()&&fontFor(p,s.charAt(j)).equals(f);j++);
            g.setFont(f);if(p.style!=Paint.Style.FILL)outline(f.createGlyphVector(g.getFontRenderContext(),s.substring(i,j)).getOutline(at,y),p);if(p.style!=Paint.Style.STROKE)g.drawString(s.substring(i,j),at,y);at+=width(f,s.substring(i,j));}
    }
    /** A text's outline; with the fill also at narrower ones, as Java leaves a gap in a wide stroke round a dot. */
    private void outline(java.awt.Shape o,Paint p){
        g.draw(o);if(p.style==Paint.Style.STROKE)return;
        java.awt.Stroke was=g.getStroke();for(int i=1;i<4;i++){g.setStroke(new BasicStroke(p.width*i/4,BasicStroke.CAP_BUTT,BasicStroke.JOIN_ROUND));g.draw(o);}g.setStroke(was);}
    /** Paint.setShadowLayer: the text blurred under itself (sigma = radius * .57735 + .5, as Skia), in device pixels. */
    private void shadow(String s,float x,float y,Paint p){
        AffineTransform t=g.getTransform();float k=(float)t.getScaleX();int pad=Math.round(p.shR*k*3)+4,w=Math.round(measure(p,s)*k)+2*pad,h=Math.round(p.size*k*1.6f)+2*pad;double[] o={x,y};t.transform(o,0,o,0,1);
        java.awt.image.BufferedImage m=new java.awt.image.BufferedImage(w,h,java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);Graphics2D q=m.createGraphics();q.setRenderingHints(g.getRenderingHints());
        int ox=(int)Math.floor(o[0])-pad,oy=(int)Math.floor(o[1]-p.size*k*1.2)-pad;q.translate(o[0]-ox,o[1]-oy);q.scale(k,k);q.setColor(new Color(p.shC,true));float at=0;
        for(int i=0,j;i<s.length();i=j){Font f=fontFor(p,s.charAt(i));for(j=i+1;j<s.length()&&fontFor(p,s.charAt(j)).equals(f);j++);q.setFont(f);q.drawString(s.substring(i,j),at,0);at+=width(f,s.substring(i,j));}
        float sg=p.shR*k*.57735f+.5f;int R=(int)Math.ceil(sg*3);float[] kr=new float[2*R+1];float sum=0;for(int i=-R;i<=R;i++)sum+=kr[i+R]=(float)Math.exp(-i*i/(2*sg*sg));for(int i=0;i<kr.length;i++)kr[i]/=sum;
        m=new java.awt.image.ConvolveOp(new java.awt.image.Kernel(kr.length,1,kr)).filter(m,null);m=new java.awt.image.ConvolveOp(new java.awt.image.Kernel(1,kr.length,kr)).filter(m,null);
        g.setTransform(new AffineTransform());g.drawImage(m,ox+Math.round(p.shX*k),oy+Math.round(p.shY*k),null);g.setTransform(t);}
    static float measure(Paint p,String s){
        float w=0;
        for(int i=0,j;i<s.length();i=j){Font f=fontFor(p,s.charAt(i));
            for(j=i+1;j<s.length()&&fontFor(p,s.charAt(j)).equals(f);j++);
            w+=width(f,s.substring(i,j));}
        return w;
    }
    private static final java.awt.font.FontRenderContext FRC=new java.awt.font.FontRenderContext(null,true,true);
    private static float width(Font f,String s){return (float)f.getStringBounds(s,FRC).getWidth();}
    private static Font fontFor(Paint p,char ch){Font r=p.latin();return r!=null&&r.canDisplay(ch)?r:p.font();}
    static final Font[] ROBOTO=roboto();
    private static Font[] roboto(){
        String dir=System.getProperty("preview.fonts","");
        try{return new Font[]{Font.createFont(Font.TRUETYPE_FONT,new java.io.File(dir,"Roboto-Regular.ttf")),
            Font.createFont(Font.TRUETYPE_FONT,new java.io.File(dir,"Roboto-Bold.ttf"))};}
        catch(Exception e){return null;}
    }
    static Font base(){
        // -Dpreview.base=<…-Regular.ttf> (its -Bold.ttf beside it): that file on every PC, for a test whose result hangs on a
        // dp of text width (PhoneBarTest). Else what the PC has, which differs by OS and, on Windows, by the PC's language
        // (getFamily() below is 맑은 고딕 on a Korean one: SansSerif there, Malgun Gothic on an English one).
        String file=System.getProperty("preview.base");
        if(file!=null)try{java.awt.GraphicsEnvironment ge=java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment();
            Font f=Font.createFont(Font.TRUETYPE_FONT,new java.io.File(file));ge.registerFont(f);
            ge.registerFont(Font.createFont(Font.TRUETYPE_FONT,new java.io.File(file.replace("-Regular","-Bold"))));
            return new Font(f.getFamily(java.util.Locale.ROOT),Font.PLAIN,1);}
        catch(Exception e){throw new RuntimeException("preview.base "+file,e);}
        for(String name:new String[]{"Malgun Gothic","Noto Sans CJK KR","NanumGothic"})
            if(new Font(name,Font.PLAIN,12).getFamily().equals(name))return new Font(name,Font.PLAIN,1);
        return new Font(Font.SANS_SERIF,Font.PLAIN,1);
    }
}
