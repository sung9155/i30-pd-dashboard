import com.veloster.diagnostics.Qr;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Random;

/** Qr: read back by a reader of its own (format bits, mask, blocks, error correction bytes, text), every version at both levels, and
 *  the pictures other readers read (ZXing 3 and OpenCV, 2026-12-26: tests/qr_read.py) have not changed. */
public final class QrTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static int mul(int a,int b){int r=0;while(b>0){if((b&1)!=0)r^=a;a<<=1;if(a>255)a^=0x11D;b>>=1;}return r;}
    static int[] align(int v){   // the standard's own table (Annex E), not a formula
        int[][] t={{},{6,18},{6,22},{6,26},{6,30},{6,34},{6,22,38},{6,24,42},{6,26,46},{6,28,50},{6,30,54},{6,32,58},{6,34,62},{6,26,46,66},{6,26,48,70},{6,26,50,74},{6,30,54,78},{6,30,56,82},{6,30,58,86},{6,34,62,90},{6,28,50,72,94},{6,26,50,74,98}};return t[v-1];}
    /** The standard's blocks (Table 9): {error bytes a block, blocks, data bytes, blocks, data bytes}. */
    static final int[][] L={{7,1,19,0,0},{10,1,34,0,0},{15,1,55,0,0},{20,1,80,0,0},{26,1,108,0,0},{18,2,68,0,0},{20,2,78,0,0},{24,2,97,0,0},{30,2,116,0,0},{18,2,68,2,69},{20,4,81,0,0},{24,2,92,2,93},{26,4,107,0,0},{30,3,115,1,116},{22,5,87,1,88},{24,5,98,1,99},{28,1,107,5,108},{30,5,120,1,121},{28,3,113,4,114},{28,3,107,5,108},{28,4,116,4,117},{28,2,111,7,112}},
        M={{10,1,16,0,0},{16,1,28,0,0},{26,1,44,0,0},{18,2,32,0,0},{24,2,43,0,0},{16,4,27,0,0},{18,4,31,0,0},{22,2,38,2,39},{22,3,36,2,37},{26,4,43,1,44},{30,1,50,4,51},{22,6,36,2,37},{22,8,37,1,38},{24,4,40,5,41},{24,5,41,5,42},{28,7,45,3,46},{28,10,46,1,47},{26,9,43,4,44},{26,3,44,11,45},{26,3,41,13,42},{26,17,42,0,0},{28,17,46,0,0}};
    static byte[] read(boolean[][] d){
        int n=d.length,v=(n-17)/4;check(n==17+4*v,"size");
        int f=0;for(int i=0;i<15;i++){int x=i<8?8:i==8?7:14-i,y=i<6?i:i<8?i+1:8;if(d[y][x])f|=1<<i;}
        int f2=0;for(int i=0;i<15;i++)if(i<8?d[8][n-1-i]:d[n-15+i][8])f2|=1<<i;check(f==f2,"the two format copies differ");
        f^=0x5412;int r=f;for(int i=14;i>=10;i--)if((r>>i&1)!=0)r^=0x537<<(i-10);check(r==0,"format check bits");
        int level=f>>13,mask=f>>10&7;check(level==0||level==1,"level");int[] b=(level==0?M:L)[v-1];
        boolean[][] no=new boolean[n][n];int[] al=align(v);
        for(int y=0;y<n;y++)for(int x=0;x<n;x++)no[y][x]=x<9&&y<9||x>=n-8&&y<9||x<9&&y>=n-8||x==6||y==6||v>=7&&(x<6&&y>=n-11||y<6&&x>=n-11);
        for(int p:al)for(int q:al)if(!(p==6&&q==6||p==6&&q==n-7||p==n-7&&q==6)){for(int y=-2;y<=2;y++)for(int x=-2;x<=2;x++){no[p+y][q+x]=true;check(d[p+y][q+x]==(Math.max(Math.abs(x),Math.abs(y))!=1),"alignment mark");}}
        int total=b[1]*(b[0]+b[2])+b[3]*(b[0]+b[4]);byte[] w=new byte[total];int i=0;boolean up=true;
        for(int c=n-1;c>0;c-=2){if(c==6)c--;for(int k=0;k<n;k++){int y=up?n-1-k:k;for(int x=c;x>c-2;x--)if(!no[y][x]){
            boolean m;switch(mask){case 0:m=(y+x)%2==0;break;case 1:m=y%2==0;break;case 2:m=x%3==0;break;case 3:m=(y+x)%3==0;break;case 4:m=(y/2+x/3)%2==0;break;case 5:m=y*x%2+y*x%3==0;break;case 6:m=(y*x%2+y*x%3)%2==0;break;default:m=(y*x%3+(y+x)%2)%2==0;}
            if(i<total*8){if(d[y][x]!=m)w[i/8]|=0x80>>i%8;i++;}}}up=!up;}
        check(i==total*8,"modules "+i+" of "+total*8);
        int blocks=b[1]+b[3];byte[][] part=new byte[blocks][];for(int k=0;k<blocks;k++)part[k]=new byte[(k<b[1]?b[2]:b[4])+b[0]];
        int o=0;for(int k=0;k<Math.max(b[2],b[4]);k++)for(byte[] p:part)if(k<p.length-b[0])p[k]=w[o++];
        for(int k=0;k<b[0];k++)for(byte[] p:part)p[p.length-b[0]+k]=w[o++];
        ByteArrayOutputStream all=new ByteArrayOutputStream();
        for(byte[] p:part){int root=1;for(int e=0;e<b[0];e++){int s=0;for(byte q:p)s=mul(s,root)^(q&255);check(s==0,"error correction bytes");root=mul(root,2);}all.write(p,0,p.length-b[0]);}
        byte[] a=all.toByteArray();int[] at={0};check(bits(a,at,4)==4,"byte mode");int len=bits(a,at,v<10?8:16);byte[] out=new byte[len];for(int k=0;k<len;k++)out[k]=(byte)bits(a,at,8);
        return out;
    }
    static int bits(byte[] a,int[] at,int n){int v=0;while(n-->0){v=v<<1|a[at[0]/8]>>(7-at[0]%8)&1;at[0]++;}return v;}
    static byte[] sample(int n,long seed){byte[] b=new byte[n];new Random(seed).nextBytes(b);return b;}
    public static void main(String[] a)throws Exception{
        java.util.BitSet masks=new java.util.BitSet();int sum=1;
        for(int v=1;v<=Qr.MAX_VERSION;v++)for(int l=0;l<2;l++){int cap=Qr.capacity(v,l==1);
            for(int n:new int[]{0,1,cap/2,cap-1,cap}){byte[] d=sample(n,v*100+l*10+n);Qr q=new Qr(d,v,l==1);masks.set(q.mask);
                check(Arrays.equals(read(q.dark),d),"version "+v+(l==1?" M ":" L ")+n+" bytes");sum=sum*31+Arrays.deepHashCode(q.dark);}
            try{new Qr(new byte[cap+1],v,l==1);check(false,"over the capacity");}catch(IllegalArgumentException e){/* right */}}
        check(masks.cardinality()==8,"all eight masks came up: "+masks);
        check(Qr.capacity(1,true)==14&&Qr.capacity(10,false)==271&&Qr.capacity(22,false)==1003&&Qr.capacity(22,true)==779,"the standard's capacities");
        for(int n:new int[]{20,120,300,586,1003}){Qr q=Qr.fit(sample(n,n),456,4);int px=456/(q.size+8);check(px>=4&&Arrays.equals(read(q.dark),sample(n,n)),"fit "+n);
            for(int v=1;v<=22;v++)check(456/(17+4*v+8)<=px||Qr.capacity(v,false)<n,"fit "+n+": a larger module was possible");}
        check(Qr.fit(new byte[1004],456,4)==null&&Qr.fit(new byte[600],456,5)==null,"too long: none");
        System.out.println("PASS QrTest "+Integer.toHexString(sum));
        check(sum==0x27346743,"the pictures changed: read them again (tests/qr_read.py)");
    }
}
