// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

/** 기어 음성 (GearVoice): one word where the lever comes to rest, none for the first value, after a break in the signal, for places passed
 *  on the way, in D's gears or on a manual. Made-up frames through the PD's own way in and CarEngine. No sound is played. */
public final class GearVoiceTest {
    private static int checks;
    private static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
    private static final int P=0,R=7,N=6,D=5,M=8;   // LVR12's codes
    private static long t=1000000;
    /** A car of its own, `speed` blocks apart; what it said, in order. */
    private static final class Car{
        final Telemetry m=new Telemetry();final boolean live;int n,gear;final StringBuilder said=new StringBuilder();boolean busy;long took=-1,since;
        Car(boolean live){this.live=live;t+=600000;}
        Car at(int lever,long ms){since=t;
            for(long end=t+ms;t<end;){t+=81;n++;
                m.hscanPd(0xc7,0x1d,new byte[]{0,(byte)lever,0,0,0,0,0,(byte)(live?n:0)},t);
                m.hscanPd(0xc7,0x1f,new byte[]{0,0,(byte)(gear<<4),0,0,0,0,0},t);
                step();}
            return this;}
        /** Nothing comes for ms, the engine ticks on. */
        Car cut(long ms){for(long end=t+ms;t<end;){t+=300;step();}return this;}
        void step(){CarEngine.step(m,t,0,0,ClusterPicker.OVERVIEW,new int[]{-1,-1,-1});
            int g=CarEngine.gear.due();if(g>=0&&!busy){said.append(GearVoice.PLACES.charAt(g));CarEngine.gear.said();took=t-since;}}
        void is(String want,String what){check(said.toString().equals(want),what+": said \""+said+"\", want \""+want+"\"");}
    }
    public static void main(String[] a)throws Exception{
        check(!GearVoice.on,"off by default");
        {Car c=new Car(true).at(P,3000).at(D,3000);c.is("","off: silent");GearVoice.on=true;c.at(D,3000).is("","switched on in D: not told what is in already");c.at(P,3000).is("P","the next change is");}
        new Car(true).at(P,60000).is("","the first value is silent");
        new Car(true).at(D,60000).is("","the app started in D");
        {Car c=new Car(true).at(P,3000).at(R,2000);c.is("R","P to R");check(c.took>=GearVoice.SETTLE_MS&&c.took<=GearVoice.SETTLE_MS+170,"said "+c.took+" ms after");
            c.at(N,81).at(D,3000).at(N,3000).at(P,3000).is("RDNP","each rest once, N on the way from R to D not");}
        // the owner's recordings: N 81 ms and R N 77 ms on the way, 168 ms the longest pass; slower hands too
        for(long ms:new long[]{81,168,300,500})new Car(true).at(P,3000).at(R,ms).at(N,ms).at(D,3000).is("D","P to D, "+ms+" ms in each");
        for(long ms:new long[]{81,300,500})new Car(true).at(D,3000).at(N,ms).at(R,ms).at(P,3000).is("P","D to P, "+ms+" ms in each");
        new Car(true).at(P,3000).at(R,400).at(P,3000).is("","touched R and back");
        {Car c=new Car(true).at(P,3000).at(D,3000);for(int g=1;g<=7;g++){c.gear=g;c.at(D,1500);}c.at(M,3000);for(int g=7;g>0;g--){c.gear=g;c.at(M,900);}c.at(D,3000).is("D","D's gears and the manual gate: nothing more");
            c.gear=0;c.at(N,3000).is("DN","out of D");}
        // codes between the places are no break
        new Car(true).at(P,3000).at(15,200).at(R,2000).is("R","a code of no place on the way");
        new Car(true).at(P,3000).at(15,5000).at(R,3000).is("","no place for 5 s: the next is only noted");
        // the signal gone and back
        for(long gap:new long[]{3000,20000,120000}){new Car(true).at(P,3000).cut(gap).at(D,3000).is("","back in D after "+gap+" ms");new Car(true).at(D,3000).cut(gap).at(D,3000).at(R,3000).is("R","back after "+gap+" ms: silent, then as ever");}
        new Car(true).at(P,3000).at(R,81).cut(20000).is("","one value of R, then nothing");
        new Car(true).at(P,3000).at(R,300).cut(900).at(R,2000).is("R","a hitch of 0.9 s is no break");
        // another sound on: late or not at all, never two in a row
        {Car c=new Car(true).at(P,3000);c.busy=true;c.at(R,900);c.busy=false;c.at(R,2000).is("R","said as soon as the sound before ends");}
        {Car c=new Car(true).at(P,3000);c.busy=true;c.at(R,3000);c.busy=false;c.at(R,2000).is("","too late: dropped");}
        {Car c=new Car(true).at(P,3000);c.busy=true;c.at(R,900).at(D,300);c.busy=false;c.at(D,2000).is("D","R was waiting when D came: only D");}
        // a manual: its frozen P, before and after it is told from a DCT, and whatever gear is worked out
        {Car c=new Car(false).at(P,3000);c.gear=3;c.at(P,20000);c.gear=0;c.at(P,20000);check(c.m.profile().trans==VehicleProfile.Trans.MT,"told as a manual");c.is("","a manual: never");}
        {GearVoice v=new GearVoice();Telemetry m=new Telemetry();VehicleProfile mt=VehicleProfile.of(VehicleProfile.Fuel.PETROL,VehicleProfile.Trans.MT);
            for(int i=0;i<200;i++){t+=81;m.hscanPd(0xc7,0x1d,new byte[]{0,(byte)(i<100?P:R),0,0,0,0,0,(byte)i},t);v.feed(m.snapshot(t),mt,t);check(v.due()<0,"a picked manual: never");}}
        GearVoice.on=false;
        // the four words in the APK: 16-bit mono 22.05 kHz, short, quiet at both ends, not clipped, alike in loudness
        double[] rms=new double[4];
        for(int k=0;k<4;k++){String f="apps/dashboard/res/raw/gear_"+"prnd".charAt(k)+".pcm";byte[] b=java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(System.getProperty("vn.root","."),f));
            int n=b.length/2,peak=0;double sum=0;check(b.length%2==0&&n>=Chimes.RATE/4&&n<=Chimes.RATE*8/10,f+": "+n*1000/Chimes.RATE+" ms");
            for(int i=0;i<n;i++){int v=(short)(b[2*i]&255|b[2*i+1]<<8);peak=Math.max(peak,Math.abs(v));sum+=(double)v*v;if(i<20||i>=n-20)check(Math.abs(v)<700,f+": a click at "+i);}
            rms[k]=10*Math.log10(sum/n);check(peak>8000&&peak<32000,f+": peak "+peak);check(Math.abs(rms[k]-rms[0])<4,f+": as loud as P's ("+(rms[k]-rms[0])+" dB)");}
        // 설정 → 알림음
        for(int d=0;d<2;d++){SettingsLayout.diesel=d==1;int n=0;for(int i=0;i<SettingsLayout.count(SettingsLayout.FX);i++)if(SettingsLayout.row(SettingsLayout.FX,i)==SettingsLayout.FX_GEAR)n++;check(n==(SettingsLayout.GEAR_VOICE?1:0),"its cell once");}
        SettingsLayout.diesel=false;
        System.out.println("PASS GearVoiceTest "+checks+" checks");
    }
}
