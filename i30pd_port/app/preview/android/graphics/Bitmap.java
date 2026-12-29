package android.graphics;

import java.awt.image.BufferedImage;

/** Preview-only Bitmap over a BufferedImage: enough for the layouts' pixel-art caches (album art stays empty). */
public class Bitmap {
    public enum Config{ARGB_8888,RGB_565}
    /** RGB_565 as Java2D's 16-bit image: no alpha, 5-6-5 bits (Java2D does not dither, so a gradient here shows the worst banding). */
    public Config getConfig(){return img!=null&&img.getType()==BufferedImage.TYPE_USHORT_565_RGB?Config.RGB_565:Config.ARGB_8888;}
    final BufferedImage img;
    Bitmap(BufferedImage img){this.img=img;}
    public Bitmap(){img=null;}
    public static Bitmap createBitmap(int w,int h,Config c){return new Bitmap(new BufferedImage(w,h,c==Config.RGB_565?BufferedImage.TYPE_USHORT_565_RGB:BufferedImage.TYPE_INT_ARGB));}
    public static Bitmap createBitmap(Bitmap src,int x,int y,int w,int h){return of(src.img.getSubimage(x,y,w,h));}
    public void eraseColor(int c){if(img==null)return;for(int y=0;y<img.getHeight();y++)for(int x=0;x<img.getWidth();x++)img.setRGB(x,y,c);}
    public int getWidth(){return img==null?0:img.getWidth();}
    public int getHeight(){return img==null?0:img.getHeight();}
    public static Bitmap createScaledBitmap(Bitmap src,int w,int h,boolean filter){Bitmap b=createBitmap(w,h,Config.ARGB_8888);java.awt.Graphics2D g=b.img.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,filter?java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR:java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.drawImage(src.img,0,0,w,h,null);g.dispose();return b;}
    private boolean recycled;
    public void recycle(){recycled=true;}
    public boolean isRecycled(){return recycled;}
    public void setHasAlpha(boolean a){}   // preview: drawn the same either way
    public int getPixel(int x,int y){return img.getRGB(x,y);}
    public void getPixels(int[] px,int off,int stride,int x,int y,int w,int h){img.getRGB(x,y,w,h,px,off,stride);}
    public void setPixels(int[] px,int off,int stride,int x,int y,int w,int h){img.setRGB(x,y,w,h,px,off,stride);}
    public int getRowBytes(){return img==null?0:img.getWidth()*(getConfig()==Config.RGB_565?2:4);}
    public int getByteCount(){return getRowBytes()*getHeight();}
    /** Raw pixels: 16-bit for RGB_565, else ints (the unit's byte order differs, but both ways are the same here). */
    public void copyPixelsToBuffer(java.nio.Buffer b){if(getConfig()!=Config.RGB_565){((java.nio.ByteBuffer)b).asIntBuffer().put(((java.awt.image.DataBufferInt)img.getRaster().getDataBuffer()).getData());return;}
        short[] d=((java.awt.image.DataBufferUShort)img.getRaster().getDataBuffer()).getData();((java.nio.ByteBuffer)b).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(d);}
    public void copyPixelsFromBuffer(java.nio.Buffer b){if(getConfig()!=Config.RGB_565){((java.nio.ByteBuffer)b).asIntBuffer().get(((java.awt.image.DataBufferInt)img.getRaster().getDataBuffer()).getData());return;}
        short[] d=((java.awt.image.DataBufferUShort)img.getRaster().getDataBuffer()).getData();((java.nio.ByteBuffer)b).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(d);}
    /** Preview only: a PNG the renderer reads as an app resource. */
    public static Bitmap of(BufferedImage i){BufferedImage a=new BufferedImage(i.getWidth(),i.getHeight(),BufferedImage.TYPE_INT_ARGB);a.getGraphics().drawImage(i,0,0,null);return new Bitmap(a);}
}
