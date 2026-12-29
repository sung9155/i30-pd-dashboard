package com.veloster.dashboard;

/**
 * 후방 보기: the one place that says whether our window may hold the camera. No Android: host-tested (RearGateTest).
 * blocked() names what stands against it, null when nothing does. A signal that is not known stands against it.
 * The stock reverse view comes first: whatever says reverse, or that a stock view wants the camera, closes ours.
 */
public final class RearGate {
    /** 주행 중에도 열기 (owner 12-28, after the stock view came at once in the car with ours open). false: standing still only —
     *  speed 0, and P or N (a manual: neutral). */
    public static final boolean MOVING=true;
    public static final int UNKNOWN=-1;
    /** After reverse or a stock camera view ended, the stock app still holds the camera (its HANDOVER is 3 s): not ours yet. */
    static final long HANDOVER_MS=4000;
    /** No picture this long after the start, and since the last frame. */
    static final int START_MS=3000,STALE_MS=850;
    /** A manual slower than this with the clutch down may be on its way to R: closed before it, as standing still always was. */
    static final int SLOW_KMH=10;
    /** The camera may be kept this long after a close was asked for, and an open may take this long; past it the process ends itself
     *  (RearPip.guard): the camera service takes the camera back from a process that is gone. */
    static final long RELEASE_MS=1000,OPEN_MS=3000;

    /** What the stock services said, each asked by itself: 0 no, 1 yes, UNKNOWN. variant: the camera set-up, 0 a single rear camera. */
    public static final class Stock{int variant=UNKNOWN,reverse=UNKNOWN,front=UNKNOWN,rear=UNKNOWN,call=UNKNOWN;}

    /** lever: 'P' 'R' 'N' 'D', '?' a manual's between gears, 0 not known (Telemetry.lever); view: the last stock view event (0 none); gear: the micom's last lever
     *  event (7 = R), UNKNOWN none came; stockAgo: ms since a stock camera view or R was last heard, negative: never. */
    static String blocked(boolean moving,Stock s,int view,int gear,long stockAgo,float kmh,char lever){
        String own=blocked(moving,view,gear,stockAgo,kmh,lever);if(own!=null)return own;
        if(s.reverse==1)return REVERSE;
        if(s.front==1||s.rear==1)return STOCK;
        if(s.call==1)return CALL;
        if(s.variant==UNKNOWN||s.reverse!=0||s.front!=0||s.rear!=0||s.call!=0)return UNREAD;
        return s.variant==0?null:OTHER;
    }
    /** The part that asks nobody (the values are here already): a tap's answer before anything is opened. */
    static String blocked(boolean moving,int view,int gear,long stockAgo,float kmh,char lever){
        if(gear==7||lever=='R')return REVERSE;
        if(view!=0)return STOCK;
        if(stockAgo>=0&&stockAgo<HANDOVER_MS)return SOON;
        if(!moving)return kmh==0&&(lever=='P'||lever=='N')?null:STILL;
        if(!(kmh>=0)||lever==0)return SILENT;   // !(>=): NaN, speed not known
        if(lever=='?'&&kmh<SLOW_KMH)return CLUTCH;
        return null;
    }
    static final String REVERSE="후진 중 · 순정 화면",STOCK="순정 카메라 사용 중",CALL="통화 중",UNREAD="순정 카메라 신호 없음",OTHER="지원 안 하는 카메라 구성",
        SOON="순정 카메라 정리 중",STILL="정차 후 P · N에서",SILENT="차 신호 없음",CLUTCH="저속에서 클러치 밟음";
    static boolean fresh(long now,long started,long frame){
        long age=now-(frame==0?started:frame);
        return age>=0&&age<(frame==0?START_MS:STALE_MS);
    }
}
