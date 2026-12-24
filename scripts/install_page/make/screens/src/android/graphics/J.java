package android.graphics;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSByRef;
import org.teavm.jso.JSObject;

/** The browser calls behind the android.graphics stand-in (Canvas 2D). */
final class J {
    @JSBody(params={"w","h","opaque"},script="var _c=document.createElement('canvas');_c.width=w;_c.height=h;_c._v=0;if(opaque){var _g=_c.getContext('2d');_g.fillRect(0,0,w,h);}return _c;")
    static native JSObject canvas(int w,int h,boolean opaque);
    /** A new Canvas over a bitmap starts clean (one browser context serves every Canvas made over it). */
    @JSBody(params={"c"},script="c._v++;var _g=c.getContext('2d');if(c._s)_g.restore();_g.save();c._s=1;_g.setTransform(1,0,0,1,0,0);return _g;") static native JSObject ctx(JSObject c);
    /** The same context as it stands: a Canvas kept over this bitmap keeps its transform. */
    @JSBody(params={"c"},script="c._v++;return c.getContext('2d');") static native JSObject raw(JSObject c);
    @JSBody(params={"g"},script="g.save();") static native void save(JSObject g);
    @JSBody(params={"g"},script="g.restore();") static native void restore(JSObject g);
    @JSBody(params={"g","x","y"},script="g.scale(x,y);") static native void scale(JSObject g,float x,float y);
    @JSBody(params={"g","x","y"},script="g.translate(x,y);") static native void translate(JSObject g,float x,float y);
    @JSBody(params={"g","r"},script="g.rotate(r);") static native void rotate(JSObject g,double r);
    @JSBody(params={"g","l","t","w","h"},script="g.beginPath();g.rect(l,t,w,h);g.clip();") static native void clipRect(JSObject g,float l,float t,float w,float h);
    @JSBody(params={"g","p"},script="g.clip(p);") static native void clipPath(JSObject g,JSObject p);
    // --- paint
    @JSBody(params={"c"},script="var _a=c>>>24;return _a===255?'#'+(c&0xffffff|0x1000000).toString(16).slice(1):'rgba('+(c>>16&255)+','+(c>>8&255)+','+(c&255)+','+_a/255+')';") static native JSObject css(int c);
    @JSBody(params={"g","s","a"},script="g.fillStyle=s;g.globalAlpha=a;") static native void fill(JSObject g,JSObject s,double a);
    @JSBody(params={"g","s","a","w","round"},script="g.strokeStyle=s;g.globalAlpha=a;g.lineWidth=w;g.lineCap=round?'round':'butt';g.lineJoin='round';") static native void stroke(JSObject g,JSObject s,double a,float w,boolean round);
    @JSBody(params={"g","x0","y0","x1","y1"},script="return g.createLinearGradient(x0,y0,x1,y1);") static native JSObject linear(JSObject g,float x0,float y0,float x1,float y1);
    @JSBody(params={"g","x","y","r"},script="return g.createRadialGradient(x,y,0,x,y,Math.max(r,.001));") static native JSObject radial(JSObject g,float x,float y,float r);
    @JSBody(params={"h","at","c"},script="h.addColorStop(Math.max(0,Math.min(1,at)),c);") static native void stop(JSObject h,float at,JSObject c);
    @JSBody(params={"g","c","mx","my"},script="return g.createPattern(c,'repeat');") static native JSObject pattern(JSObject g,JSObject c,int mx,int my);
    // --- shapes
    @JSBody(params={"g","l","t","w","h","s"},script="if(s)g.strokeRect(l,t,w,h);else g.fillRect(l,t,w,h);") static native void rect(JSObject g,float l,float t,float w,float h,boolean s);
    @JSBody(params={"g","l","t","w","h","rx","ry","s"},script="g.beginPath();rx=Math.min(rx,w/2);ry=Math.min(ry,h/2);if(rx>0&&ry>0){var _P=Math.PI,_r=l+w,_b=t+h;g.moveTo(l+rx,t);g.lineTo(_r-rx,t);g.ellipse(_r-rx,t+ry,rx,ry,0,-_P/2,0);g.lineTo(_r,_b-ry);g.ellipse(_r-rx,_b-ry,rx,ry,0,0,_P/2);g.lineTo(l+rx,_b);g.ellipse(l+rx,_b-ry,rx,ry,0,_P/2,_P);g.lineTo(l,t+ry);g.ellipse(l+rx,t+ry,rx,ry,0,_P,_P*1.5);g.closePath();}else g.rect(l,t,w,h);if(s)g.stroke();else g.fill();")
    static native void round(JSObject g,float l,float t,float w,float h,float rx,float ry,boolean s);
    @JSBody(params={"g","x","y","r","s"},script="if(!(r>0))return;g.beginPath();g.arc(x,y,r,0,6.283185307179586);if(s)g.stroke();else g.fill();") static native void circle(JSObject g,float x,float y,float r,boolean s);
    @JSBody(params={"g","x","y","x2","y2"},script="g.beginPath();g.moveTo(x,y);g.lineTo(x2,y2);g.stroke();") static native void line(JSObject g,float x,float y,float x2,float y2);
    @JSBody(params={"g","p","o","n"},script="g.beginPath();for(var _i=o;_i+3<o+n;_i+=4){g.moveTo(p[_i],p[_i+1]);g.lineTo(p[_i+2],p[_i+3]);}g.stroke();") static native void lines(JSObject g,@JSByRef float[] p,int o,int n);
    @JSBody(params={"g","p","o","n","r"},script="g.beginPath();for(var _i=o;_i+1<o+n;_i+=2){g.moveTo(p[_i]+r,p[_i+1]);g.arc(p[_i],p[_i+1],r,0,6.283185307179586);}g.fill();") static native void points(JSObject g,@JSByRef float[] p,int o,int n,float r);
    @JSBody(params={"g","x","y","rx","ry","a","b","ccw","pie","s"},script="if(!(rx>0)||!(ry>0))return;g.beginPath();if(pie)g.moveTo(x,y);g.ellipse(x,y,rx,ry,0,a,b,ccw);if(pie)g.closePath();if(s)g.stroke();else g.fill();")
    static native void arc(JSObject g,float x,float y,float rx,float ry,double a,double b,boolean ccw,boolean pie,boolean s);
    @JSBody(params={"g","p","s"},script="if(s)g.stroke(p);else g.fill(p);") static native void path(JSObject g,JSObject p,boolean s);
    @JSBody(params={},script="return new Path2D();") static native JSObject path();
    @JSBody(params={"p"},script="return new Path2D(p);") static native JSObject path(JSObject p);
    @JSBody(params={"p","x","y"},script="p.moveTo(x,y);") static native void moveTo(JSObject p,float x,float y);
    @JSBody(params={"p","x","y"},script="p.lineTo(x,y);") static native void lineTo(JSObject p,float x,float y);
    @JSBody(params={"p"},script="p.closePath();") static native void close(JSObject p);
    @JSBody(params={"p","x","y","rx","ry","a","b","ccw"},script="if(rx>=0&&ry>=0)p.ellipse(x,y,rx,ry,0,a,b,ccw);") static native void arcTo(JSObject p,float x,float y,float rx,float ry,double a,double b,boolean ccw);
    @JSBody(params={"p","a","b","c","d"},script="p.quadraticCurveTo(a,b,c,d);") static native void quad(JSObject p,float a,float b,float c,float d);
    @JSBody(params={"p","a","b","c","d","e","f"},script="p.bezierCurveTo(a,b,c,d,e,f);") static native void cubic(JSObject p,float a,float b,float c,float d,float e,float f);
    @JSBody(params={"p","q"},script="p.addPath(q);") static native void add(JSObject p,JSObject q);
    // --- pictures
    @JSBody(params={"g","c","sx","sy","sw","sh","l","t","w","h","a","smooth"},script="g.globalAlpha=a;g.imageSmoothingEnabled=smooth;if(sw>0&&sh>0)g.drawImage(c,sx,sy,sw,sh,l,t,w,h);") static native void image(JSObject g,JSObject c,int sx,int sy,int sw,int sh,float l,float t,float w,float h,double a,boolean smooth);
    @JSBody(params={"c"},script="return c.width;") static native int width(JSObject c);
    @JSBody(params={"c"},script="return c.height;") static native int height(JSObject c);
    /** A picture times a colour, kept until the picture is drawn on again. */
    @JSBody(params={"c","m"},script="var _k=c._t||(c._t={});if(_k.v!==c._v){_k={v:c._v};c._t=_k;}if(!_k[m]){var _t=document.createElement('canvas');_t.width=c.width;_t.height=c.height;var _g=_t.getContext('2d');_g.drawImage(c,0,0);_g.globalCompositeOperation='multiply';_g.fillStyle='#'+(m&0xffffff|0x1000000).toString(16).slice(1);_g.fillRect(0,0,_t.width,_t.height);_g.globalCompositeOperation='destination-in';_g.drawImage(c,0,0);_k[m]=_t;}return _k[m];")
    static native JSObject tint(JSObject c,int m);
    @JSBody(params={"g","c"},script="var _a=c>>>24;g.save();g.setTransform(1,0,0,1,0,0);g.globalAlpha=1;if(_a===0)g.clearRect(0,0,1e4,1e4);else{if(_a<255)g.clearRect(0,0,1e4,1e4);g.fillStyle='rgba('+(c>>16&255)+','+(c>>8&255)+','+(c&255)+','+_a/255+')';g.fillRect(0,0,1e4,1e4);}g.restore();") static native void erase(JSObject g,int c);
    @JSBody(params={"g","c"},script="var _a=c>>>24;g.save();g.setTransform(1,0,0,1,0,0);g.globalAlpha=1;g.fillStyle='rgba('+(c>>16&255)+','+(c>>8&255)+','+(c&255)+','+_a/255+')';g.fillRect(0,0,1e4,1e4);g.restore();") static native void color(JSObject g,int c);
    @JSBody(params={"c","px","off","stride","x","y","w","h"},script="var _d=c.getContext('2d').getImageData(x,y,w,h).data;for(var _j=0,_i=0;_j<h;_j++)for(var _k=0;_k<w;_k++,_i+=4)px[off+_j*stride+_k]=_d[_i+3]<<24|_d[_i]<<16|_d[_i+1]<<8|_d[_i+2];") static native void read(JSObject c,@JSByRef int[] px,int off,int stride,int x,int y,int w,int h);
    @JSBody(params={"c","px","off","stride","x","y","w","h"},script="var _g=c.getContext('2d'),_m=_g.createImageData(w,h),_d=_m.data;for(var _j=0,_i=0;_j<h;_j++)for(var _k=0;_k<w;_k++,_i+=4){var _v=px[off+_j*stride+_k];_d[_i]=_v>>16&255;_d[_i+1]=_v>>8&255;_d[_i+2]=_v&255;_d[_i+3]=_v>>>24;}_g.putImageData(_m,x,y);c._v++;") static native void write(JSObject c,@JSByRef int[] px,int off,int stride,int x,int y,int w,int h);
    // --- text
    @JSBody(params={"css"},script="return css;") static native JSObject key(String css);
    @JSBody(params={"f","s"},script="var _m=window.$i30w||(window.$i30w={n:0,g:document.createElement('canvas').getContext('2d'),t:new Map()}),_k=f+'|'+s,_w=_m.t.get(_k);if(_w===undefined){if(_m.t.size>6000)_m.t.clear();_m.g.font=f;_w=_m.g.measureText(s).width;_m.t.set(_k,_w);}return _w;") static native double measure(JSObject f,String s);
    @JSBody(params={"g","f","s","x","y","fill","stroke"},script="g.font=f;g.textBaseline='alphabetic';g.textAlign='left';if(stroke)g.strokeText(s,x,y);if(fill)g.fillText(s,x,y);") static native void text(JSObject g,JSObject f,String s,float x,float y,boolean fill,boolean stroke);
    @JSBody(params={"g","a","c"},script="g.transform(a,0,c,1,0,0);") static native void shape(JSObject g,float a,float c);
    @JSBody(params={"g","r","x","y","c"},script="var _k=g.getTransform().a;g.shadowBlur=2*(r*_k*.57735+.5);g.shadowOffsetX=x*_k;g.shadowOffsetY=y*_k;g.shadowColor=c;") static native void shadow(JSObject g,float r,float x,float y,JSObject c);
    @JSBody(params={"g"},script="g.shadowColor='transparent';g.shadowBlur=0;g.shadowOffsetX=g.shadowOffsetY=0;") static native void noShadow(JSObject g);
    /** A picture the page loaded before the screen that needs it (null: not there). */
    @JSBody(params={"p"},script="var _a=window.I30_ART;return _a&&_a[p]||null;") static native JSObject art(String p);
}
