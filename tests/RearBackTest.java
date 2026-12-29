// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.dashboard;

/** 후방 보기 after reverse: which closes wait, and when the wait opens it again or ends. */
public final class RearBackTest {
    static int checks;
    static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static final String R=RearGate.REVERSE,V=RearGate.STOCK,SOON=RearGate.SOON;
    /** One wait from a window R closed, its clock in steps of 100 ms. */
    static final class Run{
        long now=100000;RearBack b;int last=RearBack.WAIT;
        Run(String why){b=new RearBack(why,false,now);}
        /** ms of this, or until it ends: the ms it took. */
        int go(int ms,String no,boolean rev,char lever,boolean ready){int t=0;while(t<ms&&last==RearBack.WAIT){now+=100;t+=100;last=b.next(now,no,rev,lever,ready);}return t;}
        int go(int ms,char lever){return go(ms,lever=='R'?R:null,lever=='R',lever,true);}
        Run is(int want,String s){check(last==want,s+": "+last);return this;}
    }
    public static void main(String[] a){
        // only R (or the stock view it brings) leaves a wait, and only from a window that was up
        for(String w:new String[]{R,V})check(RearBack.arms(w,true,false)&&RearBack.arms(w,false,true)&&!RearBack.arms(w,false,false),w);
        for(String w:new String[]{RearGate.CALL,RearGate.SILENT,RearGate.UNREAD,RearGate.OTHER,RearGate.STILL,"tap","back","key","covered","focus","pause","crash","후방 영상 없음"})
            check(!RearBack.arms(w,true,false)&&!RearBack.arms(w,true,true),"no wait after "+w);
        check(!RearBack.arms(SOON,true,false)&&RearBack.arms(SOON,false,true),"SOON: only its own second try");
        for(char l:new char[]{'P','N'}){
            // R, out of it, the stock app lets go 0.3 s later: opens CALM_MS after the lever settled
            Run r=new Run(R);r.go(3000,'R');r.go(300,V,false,l,true);r.is(RearBack.WAIT,"the stock view is still there");r.b.freed();
            int t=r.go(9000,l);r.is(RearBack.OPEN,"R -> "+l);check(t==600,"0.5 s after the stock view: "+t);
            // let go never said: HANDOVER_MS from the last sight of it
            r=new Run(R);r.go(3000,'R');t=r.go(9000,l);r.is(RearBack.OPEN,"by time");check(t==4000,"by time: "+t);
            // still SOON for the gate
            r=new Run(R);r.go(500,'R');r.b.freed();r.go(3000,SOON,false,l,true);r.is(RearBack.WAIT,"SOON waits");r.go(100,l);r.is(RearBack.OPEN,"then opens");
            // 후진 뒤 화면 유지 or the front view: as long as it is there, a minute too
            r=new Run(R);r.go(3000,'R');r.go(60000,V,false,l,true);r.is(RearBack.WAIT,"the stock view stays");r.b.freed();r.go(9000,l);r.is(RearBack.OPEN,"after it");
        }
        // back in R before it opened: what the stock app said before counts no more
        Run r=new Run(R);r.go(1000,'R');r.b.freed();r.go(400,'P');r.is(RearBack.WAIT,"not calm yet");r.go(1000,'R');int t=r.go(9000,'P');check(r.last==RearBack.OPEN&&t==4000,"a new R, a new let-go: "+t);
        for(int i=0;i<20;i++){Run q=new Run(R);for(int k=0;k<=i;k++){q.go(200,'R');q.b.freed();q.go(300,k%2==0?'P':'N');}q.is(RearBack.WAIT,"to and fro never opens");q.go(1000,'N');q.is(RearBack.OPEN,"and at rest it does");}
        // D: over, at once, whatever came before
        r=new Run(R);r.go(1000,'R');r.b.freed();check(r.go(1000,'D')==100,"at once");r.is(RearBack.DROP,"R -> D");
        r=new Run(R);r.go(1000,'R');r.b.freed();r.go(400,'N');r.go(100,'D');r.is(RearBack.DROP,"R -> N -> D before it opened");
        r=new Run(R);r.go(1000,'R');r.go(100,V,false,'D',true);r.is(RearBack.WAIT,"the stock view holds in D");r.go(100,'D');r.is(RearBack.DROP,"then over");
        // a manual: clutch down after R is not neutral; N counts, first gear ends it
        r=new Run(R);r.go(1000,'R');r.b.freed();r.go(30000,'?');r.is(RearBack.WAIT,"clutch down");r.go(1000,'N');r.is(RearBack.OPEN,"neutral");
        r=new Run(R);r.go(1000,'R');r.b.freed();r.go(3000,'?');r.go(100,'D');r.is(RearBack.DROP,"into first");
        // the stock view heard before its R; and one without an R (the front camera)
        r=new Run(V);r.go(300,V,false,'D',true);r.go(500,V,true,'R',true);r.b.freed();r.go(1000,'P');r.is(RearBack.OPEN,"view first, then R");
        r=new Run(V);r.go(3000,V,false,'P',true);r.go(100,'P');r.is(RearBack.DROP,"no R at all");
        // a call, no car signal, our screen left
        r=new Run(R);r.go(1000,'R');r.go(100,RearGate.CALL,false,'P',true);r.is(RearBack.DROP,"a call");
        r=new Run(R);r.go(1000,'R');r.go(1900,RearGate.SILENT,false,(char)0,true);r.is(RearBack.WAIT,"a gap");r.go(200,RearGate.SILENT,false,(char)0,true);r.is(RearBack.DROP,"ignition off");
        r=new Run(R);r.go(1000,'R');r.b.freed();r.go(9000,null,false,'P',false);r.is(RearBack.WAIT,"covered");r.go(100,'P');r.is(RearBack.OPEN,"back in time");
        r=new Run(R);r.go(1000,'R');r.b.freed();t=r.go(60000,null,false,'P',false);r.is(RearBack.DROP,"covered too long");check(t<=10600,"10 s: "+t);
        r=new Run(R);r.go(1000,'R');r.b.freed();r.go(60000,RearGate.UNREAD,false,'P',true);r.is(RearBack.DROP,"the stock services silent");
        System.out.println("PASS: "+checks+" rear view after reverse checks");
    }
}
