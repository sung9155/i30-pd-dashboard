package com.veloster.diagnostics;

import java.util.Arrays;

/** A QR code made on the car, without a network or a library (ISO/IEC 18004): byte mode, versions 1-22, levels M and L.
 *  22 is where a module of 4 px still fits the 480 px high screen with its quiet zone. dark[y][x]: true is a black module.
 *  Plain Java 7, host-tested against its own reader and against pictures other readers read (tests/QrTest.java). */
public final class Qr {
    public static final int MAX_VERSION=22,QUIET=4;
    public final int version,size,mask;public final boolean m;public final boolean[][] dark;
    private final boolean[][] fixed;

    // per version 1..22: error correction bytes in a block, and blocks
    private static final int[][] ECC={{7,10,15,20,26,18,20,24,30,18,20,24,26,30,22,24,28,30,28,28,28,28},{10,16,26,18,24,16,18,22,22,26,30,22,22,24,24,28,28,26,26,26,26,28}},
        BLOCKS={{1,1,1,1,1,2,2,2,2,4,4,4,4,4,6,6,6,6,7,8,8,9},{1,1,1,2,2,4,4,4,5,5,5,8,9,9,10,10,11,13,14,16,17,17}};

    /** The largest whole module (px) the bytes fit in within room px, quiet zone included; level M when it costs no size,
     *  else L. null: too long even at least px a module. */
    public static Qr fit(byte[] data,int room,int least){
        for(int px=room/(21+2*QUIET);px>=least;px--){
            int v=Math.min(MAX_VERSION,(room/px-2*QUIET-17)/4);if(v<1)continue;
            for(int l=1;l>=0;l--)if(data.length<=capacity(v,l==1)){while(v>1&&data.length<=capacity(v-1,l==1))v--;return new Qr(data,v,l==1);}
        }
        return null;
    }
    /** The bytes a version holds. */
    public static int capacity(int v,boolean m){return (dataBytes(v,m)*8-4-(v<10?8:16))/8;}
    private static int dataBytes(int v,boolean m){int l=m?1:0;return modules(v)/8-ECC[l][v-1]*BLOCKS[l][v-1];}
    /** Modules left for data and error correction. */
    private static int modules(int v){int r=(16*v+128)*v+64;if(v>=2){int n=v/7+2;r-=(25*n-10)*n-55;if(v>=7)r-=36;}return r;}

    public Qr(byte[] data,int version,boolean m){
        if(version<1||version>MAX_VERSION||data.length>capacity(version,m))throw new IllegalArgumentException("too long: "+data.length);
        this.version=version;this.m=m;size=17+4*version;dark=new boolean[size][size];fixed=new boolean[size][size];
        patterns();place(codewords(data));
        int best=0,low=Integer.MAX_VALUE;
        for(int k=0;k<8;k++){flip(k);format(k);int p=penalty();if(p<low){low=p;best=k;}flip(k);}
        mask=best;flip(best);format(best);
    }

    // ---- the data ----
    private byte[] codewords(byte[] data){
        int l=m?1:0,n=dataBytes(version,m),head=version<10?8:16,at=0;byte[] d=new byte[n];
        at=put(d,at,4,4);at=put(d,at,data.length,head);for(byte b:data)at=put(d,at,b&255,8);
        at=(at+4+7)/8;   // the end mark (4 zero bits; always room: capacity leaves them or the array ends) to a whole byte
        for(int k=0;at<n;k++)d[at++]=(byte)(k%2==0?0xEC:0x11);
        int blocks=BLOCKS[l][version-1],ecc=ECC[l][version-1],all=modules(version)/8,shorts=blocks-all%blocks,len=all/blocks-ecc;
        byte[] div=divisor(ecc),out=new byte[all];byte[][] part=new byte[blocks][],fix=new byte[blocks][];
        for(int i=0,o=0;i<blocks;i++){int k=len+(i<shorts?0:1);part[i]=Arrays.copyOfRange(d,o,o+k);o+=k;fix[i]=remainder(part[i],div);}
        int o=0;for(int i=0;i<=len;i++)for(byte[] p:part)if(i<p.length)out[o++]=p[i];
        for(int i=0;i<ecc;i++)for(byte[] f:fix)out[o++]=f[i];
        return out;
    }
    private static int put(byte[] d,int at,int v,int bits){for(int i=bits-1;i>=0;i--,at++)if((v>>i&1)!=0)d[at>>3]|=1<<(7-(at&7));return at;}
    /** Multiplication in GF(2^8) mod 0x11D. */
    static int mul(int a,int b){int z=0;for(int i=7;i>=0;i--){z=z<<1^(z>>7)*0x11D;z^=(b>>i&1)*a;}return z;}
    private static byte[] divisor(int n){byte[] r=new byte[n];r[n-1]=1;int root=1;
        for(int i=0;i<n;i++){for(int j=0;j<n;j++){r[j]=(byte)mul(r[j]&255,root);if(j+1<n)r[j]^=r[j+1];}root=mul(root,2);}return r;}
    private static byte[] remainder(byte[] d,byte[] div){byte[] r=new byte[div.length];
        for(byte b:d){int f=(b^r[0])&255;System.arraycopy(r,1,r,0,r.length-1);r[r.length-1]=0;for(int i=0;i<r.length;i++)r[i]^=mul(div[i]&255,f);}return r;}

    // ---- the picture ----
    private void set(int x,int y,boolean on){dark[y][x]=on;fixed[y][x]=true;}
    private void patterns(){
        for(int i=0;i<size;i++){set(6,i,i%2==0);set(i,6,i%2==0);}
        int[][] eyes={{3,3},{size-4,3},{3,size-4}};
        for(int[] e:eyes)for(int y=-4;y<=4;y++)for(int x=-4;x<=4;x++){int d=Math.max(Math.abs(x),Math.abs(y)),px=e[0]+x,py=e[1]+y;
            if(px>=0&&px<size&&py>=0&&py<size)set(px,py,d!=2&&d!=4);}
        if(version>1){int n=version/7+2,step=(version*8+n*3+5)/(n*4-4)*2;int[] p=new int[n];p[0]=6;for(int i=n-1,q=size-7;i>0;i--,q-=step)p[i]=q;
            for(int i=0;i<n;i++)for(int j=0;j<n;j++)if(!(i==0&&j==0||i==0&&j==n-1||i==n-1&&j==0))
                for(int y=-2;y<=2;y++)for(int x=-2;x<=2;x++)set(p[i]+x,p[j]+y,Math.max(Math.abs(x),Math.abs(y))!=1);}
        format(0);
        if(version>=7){int r=version;for(int i=0;i<12;i++)r=r<<1^(r>>11)*0x1F25;int b=version<<12|r;
            for(int i=0;i<18;i++){boolean on=(b>>i&1)!=0;int a=size-11+i%3,c=i/3;set(a,c,on);set(c,a,on);}}
    }
    private void format(int k){
        int d=(m?0:1)<<3|k,r=d;for(int i=0;i<10;i++)r=r<<1^(r>>9)*0x537;int b=(d<<10|r)^0x5412;
        for(int i=0;i<15;i++){boolean on=(b>>i&1)!=0;
            if(i<6)set(8,i,on);else if(i<8)set(8,i+1,on);else if(i==8)set(7,8,on);else set(14-i,8,on);
            if(i<8)set(size-1-i,8,on);else set(8,size-15+i,on);}
        set(8,size-8,true);
    }
    private void place(byte[] d){
        int i=0;for(int r=size-1;r>=1;r-=2){if(r==6)r=5;
            for(int v=0;v<size;v++)for(int j=0;j<2;j++){int x=r-j,y=(r+1&2)==0?size-1-v:v;
                if(!fixed[y][x]&&i<d.length*8){dark[y][x]=(d[i>>3]>>(7-(i&7))&1)!=0;i++;}}}
    }
    static boolean masked(int k,int x,int y){switch(k){case 0:return (x+y)%2==0;case 1:return y%2==0;case 2:return x%3==0;case 3:return (x+y)%3==0;
        case 4:return (x/3+y/2)%2==0;case 5:return x*y%2+x*y%3==0;case 6:return (x*y%2+x*y%3)%2==0;default:return ((x+y)%2+x*y%3)%2==0;}}
    private void flip(int k){for(int y=0;y<size;y++)for(int x=0;x<size;x++)if(!fixed[y][x]&&masked(k,x,y))dark[y][x]^=true;}
    /** How hard the picture is to read (the four rules): the mask with the least is taken. */
    private int penalty(){
        int p=0,on=0;
        for(int way=0;way<2;way++)for(int a=0;a<size;a++){int run=0,bits=0;boolean last=false;
            for(int b=0;b<size;b++){boolean c=way==0?dark[a][b]:dark[b][a];
                if(b>0&&c==last){run++;if(run==5)p+=3;else if(run>5)p++;}else{run=1;last=c;}
                bits=(bits<<1|(c?1:0))&0x7FF;if(b>=10&&(bits==0x5D0||bits==0x05D))p+=40;}}
        for(int y=0;y<size;y++)for(int x=0;x<size;x++){boolean c=dark[y][x];if(c)on++;
            if(x+1<size&&y+1<size&&c==dark[y][x+1]&&c==dark[y+1][x]&&c==dark[y+1][x+1])p+=3;}
        return p+Math.abs(on*20-size*size*10)/(size*size)*10;
    }
}
