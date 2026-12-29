// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.dashboard;

/** ☆ · MODE → 후방 카메라: every press from every place, the bounded wait, the way back. */
public final class RearKeyTest {
    private static int n;
    private static void check(boolean ok,String what){n++;if(!ok)throw new AssertionError(what);}
    public static void main(String[] a){
        final long T=100000;RearKey k=new RearKey();
        // from another app: the dashboard comes, the camera opens, the next press closes it and goes back
        check(k.press(T,T+20,false,false)==RearKey.LAUNCH,"elsewhere: the dashboard is brought");
        check("".equals(k.next(T+50,true,null)),"not before the dashboard is in front");
        k.resumed(T);
        check("".equals(k.next(T+900,false,null)),"no focus yet: wait");
        check("".equals(k.next(T+980,true,RearGate.SILENT)),"no car signal yet: wait");
        check(k.pressed()==T&&k.next(T+1200,true,null)==null&&!k.waiting(T+1200),"signals came: open, once");
        check(k.press(T+5000,T+5000,true,true)==RearKey.BACK,"pressed again: close and back");k.left();
        // the third press before the pause came: brought again, and not lost in that pause
        check(k.press(T+5100,T+5100,true,true)==RearKey.LAUNCH,"on its way out: the dashboard is brought again");
        k.paused(T+5150);check(k.waiting(T+5200),"the earlier visit's pause does not end it");
        k.resumed(T+5200);k.paused(T+5210);check(k.press(T+5215,T+5215,false,false)==RearKey.LAUNCH,"a press in the blink brings it again");k.resumed(T+5220);   // Android's second pause and resume
        check("".equals(k.next(T+5300,false,null))&&k.next(T+5500,true,null)==null,"opens when the last window is gone");
        check(k.press(T+9000,T+9000,true,true)==RearKey.BACK,"and leads back again");k.left();k.paused(T+9010);
        // on the dashboard already: camera only, stays
        k=new RearKey();k.resumed(T);
        check(k.press(T,T,true,false)==RearKey.OPEN&&k.next(T,true,null)==null,"on the dashboard: at once");
        check(k.press(T+900,T+900,true,true)==RearKey.CLOSE,"closed, the dashboard stays");
        check(k.press(T+950,T+950,true,false)==RearKey.OPEN,"closing still: the press waits for the camera to be free");
        check("".equals(k.next(T+960,false,null))&&k.next(T+1300,true,null)==null,"then opens");
        // presses in a row while one waits: one camera, none lost
        k=new RearKey();check(k.press(T,T,false,false)==RearKey.LAUNCH,"first");
        for(int i=1;i<9;i++)check(k.press(T+i*100,T+i*100,i>4,false)==RearKey.IGNORE,"while waiting: ignored");
        k.resumed(T);check(k.next(T+900,true,null)==null,"the first still opens");
        // closed for another reason: the next press opens again; the driver's own close ends the way back
        check(k.press(T+3000,T+3000,true,false)==RearKey.OPEN&&k.next(T+3000,true,null)==null,"stock view closed it: opens again");
        check(k.press(T+4000,T+4000,true,true)==RearKey.BACK,"still there because of the button: back");
        k=new RearKey();k.press(T,T,false,false);k.resumed(T);k.next(T+500,true,null);k.stay();
        check(k.press(T+2000,T+2000,true,false)==RearKey.OPEN&&k.next(T+2000,true,null)==null&&k.press(T+3000,T+3000,true,true)==RearKey.CLOSE,"× by hand: stays on the dashboard from then on");
        // left and came by itself: not because of the button
        k=new RearKey();k.press(T,T,false,false);k.resumed(T);k.next(T+500,true,null);k.paused(T+600);k.resumed(T+2000);
        check(k.press(T+3000,T+3000,true,false)==RearKey.OPEN&&k.next(T+3000,true,null)==null&&k.press(T+3500,T+3500,true,true)==RearKey.CLOSE,"opened by hand later: stays");
        // refused: said at once, except what may still be coming; then over for good
        for(String no:new String[]{RearGate.REVERSE,RearGate.STOCK,RearGate.CALL,RearGate.SOON,RearGate.CLUTCH,RearGate.UNREAD}){
            k=new RearKey();k.resumed(T);k.press(T,T,true,false);
            check(no.equals(k.next(T+10,true,no))&&!k.waiting(T+20),"refused at once: "+no);}
        k=new RearKey();k.press(T,T,false,false);k.resumed(T);
        for(long t=T+2000;t<T+2000+RearKey.SIGNAL_MS;t+=100)check("".equals(k.next(t,true,RearGate.SILENT)),"silent: waits");
        check(RearGate.SILENT.equals(k.next(T+2000+RearKey.SIGNAL_MS,true,RearGate.SILENT))&&!k.waiting(T+5001),"silent to the end: the reason, no late opening");
        k=new RearKey();k.resumed(T);k.press(T,T,true,false);k.next(T,false,null);
        check(RearKey.NOT_READY.equals(k.next(T+RearKey.SIGNAL_MS,false,null)),"something stays over it");
        // R while waiting for the signal
        k=new RearKey();k.press(T,T,false,false);k.resumed(T);k.next(T+100,true,RearGate.SILENT);
        check(RearGate.REVERSE.equals(k.next(T+180,true,RearGate.REVERSE))&&!k.waiting(T+200),"R: over");
        // the dashboard never came, or far too late; a press put off, or from the future; left while waiting
        k=new RearKey();k.press(T,T,false,false);check(!k.waiting(T+RearKey.TOTAL_MS+1),"over by itself");
        k.resumed(T);check(k.next(T+RearKey.TOTAL_MS+1,true,null)!=null&&k.pressed()==0,"late: not opened");
        k=new RearKey();check(k.press(T,T+RearKey.TOTAL_MS+1,true,false)==RearKey.IGNORE&&k.press(T+5,T,true,false)==RearKey.IGNORE&&k.press(0,T,true,false)==RearKey.IGNORE,"stale or damaged time: nothing");
        k=new RearKey();k.resumed(T);k.press(T,T,true,false);k.paused(T+100);k.resumed(T+1200);check(!k.waiting(T+1201)&&k.pressed()==0,"left the dashboard while waiting: over");
        k=new RearKey();k.resumed(T);k.press(T,T,true,false);k.paused(T+100);check(k.press(T+400,T+400,false,false)==RearKey.LAUNCH,"left while waiting, pressed elsewhere: brought");
        // the window went with the focus before its picture: the press waits on, within its own time
        k=new RearKey();k.press(T,T,false,false);k.resumed(T);check(k.next(T+100,true,null)==null,"opened on the way in");k.again(T);
        check("".equals(k.next(T+200,false,null))&&k.next(T+600,true,null)==null,"focus back: opens after all");k.again(T);
        check(RearGate.REVERSE.equals(k.next(T+700,true,RearGate.REVERSE)),"it was R that took it: refused");
        k=new RearKey();k.press(T,T,false,false);k.resumed(T);k.next(T+100,true,null);k.again(T);
        check(RearKey.NOT_READY.equals(k.next(T+100+RearKey.SIGNAL_MS,false,null)),"the focus never came back: over");
        System.out.println("PASS: rear camera button "+n+" checks");
    }
}
