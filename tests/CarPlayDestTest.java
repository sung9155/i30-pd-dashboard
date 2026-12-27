package com.veloster.dashboard;

/** 카플레이 목적지 시험: the three addresses, and that anything known against it or not known stops a press. */
public final class CarPlayDestTest {
    static int checks;
    static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static final int U=RearGate.UNKNOWN;
    static String at(int dipo,int variant,int reverse,int front,int rear,int call,int view,int gear,long ago,float kmh,char lever){
        RearGate.Stock s=new RearGate.Stock();s.variant=variant;s.reverse=reverse;s.front=front;s.rear=rear;s.call=call;
        return CarPlayDest.blocked(dipo,s,view,gear,ago,kmh,lever);}
    public static void main(String[] a){
        String city="%EC%84%9C%EC%9A%B8%EC%8B%9C%EC%B2%AD";
        check(CarPlayDest.url(0).equals("maps:?q="+city),"1");
        check(CarPlayDest.url(1).equals("maps:?daddr="+city+"&dirflg=d"),"2");
        check(CarPlayDest.url(2).equals("https://maps.apple.com/directions?destination="+city+"&mode=driving"),"3");
        check(CarPlayDest.NAMES.length==3,"three buttons");
        for(int d=-1;d<8;d++)for(int v:new int[]{U,0,3})check((at(d,v,0,0,0,0,0,U,-1,0,'P')==null)==(d==4),"connect status "+d+", any camera set-up");
        int[] three={U,0,1};
        for(int r:three)for(int f:three)for(int w:three)for(int c:three)
            check((at(4,0,r,f,w,c,0,U,-1,0,'P')==null)==(r==0&&f==0&&w==0&&c==0),"reverse "+r+" front "+f+" rear "+w+" call "+c);
        for(char l:new char[]{'P','N','R','D',0})for(float k:new float[]{0,.5f,40,Float.NaN})
            check((at(4,0,0,0,0,0,0,U,-1,k,l)==null)==(k==0&&(l=='P'||l=='N')),"speed "+k+" lever "+(int)l);
        check(at(4,0,0,0,0,0,1,U,-1,0,'P')!=null&&at(4,0,0,0,0,0,0,7,-1,0,'P')!=null&&at(4,0,0,0,0,0,0,0,1000,0,'P')!=null,"a stock view, R from the micom, just after one");
        check(CarPlayDest.guide(1).equals("켜짐")&&CarPlayDest.guide(0).equals("꺼짐")&&CarPlayDest.guide(-1).equals("모름"),"guidance");
        System.out.println("PASS: "+checks+" CarPlay destination checks");
    }
}
