package com.veloster.dashboard;

/** 카플레이 목적지 시험 (test builds only, owner 12-27): the three addresses handed to the stock CarPlay screen, and when.
 *  Its screen (unlike its broadcast) does not look at a call or the rear camera itself, so all of it is asked here and what
 *  is not known stands against it. A public place, fixed. No Android: host-tested (CarPlayDestTest). */
public final class CarPlayDest {
    private static final String PLACE="서울시청";
    static final String[] NAMES={"① 장소 찾기","② 경로 찾기","③ 경로 (새 주소)"};
    static String url(int k){
        String p;try{p=java.net.URLEncoder.encode(PLACE,"UTF-8");}catch(java.io.UnsupportedEncodingException e){throw new IllegalStateException(e);}
        return k==0?"maps:?q="+p:k==1?"maps:?daddr="+p+"&dirflg=d":"https://maps.apple.com/directions?destination="+p+"&mode=driving";
    }
    /** Why not, null: it may go. dipo: the stock connect status (4 = a CarPlay session); the rest as RearGate, standing still only. */
    static String blocked(int dipo,RearGate.Stock s,int view,int gear,long stockAgo,float kmh,char lever){
        if(dipo<0||dipo>5)return "카플레이 신호 없음";
        if(dipo!=4)return "카플레이 연결 안 됨";
        if(s.call==RearGate.UNKNOWN)return "통화 신호 없음";
        s.variant=0;   // which cameras the car has matters to our own picture, not here
        return RearGate.blocked(false,s,view,gear,stockAgo,kmh,lever);
    }
    /** DiPOMode.getTurnByTurn: 1 while the phone guides. */
    static String guide(int turnByTurn){return turnByTurn==1?"켜짐":turnByTurn==0?"꺼짐":"모름";}
}
