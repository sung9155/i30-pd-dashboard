// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

/** 기어 음성 (GearVoice): one word where the lever comes to rest, none for the first value, after a break in the signal, for places passed
 *  on the way, in D's gears or on a manual; 수동 단수 읽기: the next gear in the manual gate, the last of quick shifts. Made-up frames through the PD's own way in and CarEngine. No sound is played. */
public final class GearVoiceTest {
    private static int checks;
    private static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
    private static final int P=0,R=7,N=6,D=5,M=8;   // LVR12's codes
    private static long t=1000000;
    /** A car of its own, `speed` blocks apart; what it said, in order. */
    private static final class Car{
        final Telemetry m=new Telemetry();final boolean live;int n,gear;final StringBuilder said=new StringBuilder();boolean busy;long took=-1,since,until,word;
        Car(boolean live){this.live=live;t+=600000;}
        Car at(int lever,long ms){since=t;
            for(long end=t+ms;t<end;){t+=81;n++;
                m.hscanPd(0xc7,0x1d,new byte[]{0,(byte)lever,0,0,0,0,0,(byte)(live?n:0)},t);
                m.hscanPd(0xc7,0x1f,new byte[]{0,0,(byte)(gear<<4),0,0,0,0,0},t);
                step();}
            return this;}
        Car gear(int g,long ms){gear=g;return at(M,ms);}
        /** Nothing comes for ms, the engine ticks on. */
        Car cut(long ms){for(long end=t+ms;t<end;){t+=300;step();}return this;}
        void step(){CarEngine.step(m,t,0,0,ClusterPicker.OVERVIEW,new int[]{-1,-1,-1});
            int g=CarEngine.gear.due();if(g>=0&&!busy&&t>=until){said.append(GearVoice.WORDS.charAt(g));CarEngine.gear.said();took=t-since;until=t+word;}}
        void is(String want,String what){check(said.toString().equals(want),what+": said \""+said+"\", want \""+want+"\"");}
    }
    public static void main(String[] a)throws Exception{
        check(GearVoice.lang==GearVoice.OFF&&!GearVoice.gears,"off by default, the gears too");
        // what is saved: nothing, test-0102a's switch, this build's choice
        check(GearVoice.lang(-1,false)==GearVoice.OFF&&GearVoice.lang(-1,true)==GearVoice.EN,"never set: off; the old switch on: 영어");
        for(int k=0;k<3;k++)for(boolean was:new boolean[]{false,true})check(GearVoice.lang(k,was)==k,"a choice made wins over the old switch");check(GearVoice.lang(9,true)==GearVoice.OFF,"no such language: off");
        check(GearVoice.WORDS.charAt(GearVoice.D)=='D'&&GearVoice.WORDS.charAt(GearVoice.M)=='M'&&GearVoice.WORDS.length()==GearVoice.M+1+GearVoice.GEARS,"words");
        {Car c=new Car(true).at(P,3000).at(D,3000);c.is("","off: silent");GearVoice.lang=GearVoice.KO;c.at(D,3000).is("","switched on in D: not told what is in already");c.at(P,3000).is("P","the next change is");}
        new Car(true).at(P,60000).is("","the first value is silent");
        new Car(true).at(D,60000).is("","the app started in D");
        {Car c=new Car(true).at(P,3000).at(R,2000);c.is("R","P to R");check(c.took>=GearVoice.SETTLE_MS&&c.took<=GearVoice.SETTLE_MS+170,"said "+c.took+" ms after");
            c.at(N,81).at(D,3000).at(N,3000).at(P,3000).is("RDNP","each rest once, N on the way from R to D not");}
        // the owner's recordings: N 81 ms and R N 77 ms on the way, 168 ms the longest pass; slower hands too
        for(long ms:new long[]{81,168,300,500})new Car(true).at(P,3000).at(R,ms).at(N,ms).at(D,3000).is("D","P to D, "+ms+" ms in each");
        for(long ms:new long[]{81,300,500})new Car(true).at(D,3000).at(N,ms).at(R,ms).at(P,3000).is("P","D to P, "+ms+" ms in each");
        new Car(true).at(P,3000).at(R,400).at(P,3000).is("","touched R and back");
        {Car c=new Car(true).at(P,3000).at(D,3000);for(int g=1;g<=7;g++){c.gear=g;c.at(D,1500);}c.at(M,3000);for(int g=7;g>0;g--){c.gear=g;c.at(M,900);}c.is("DM","D's gears: nothing; the manual gate once, its gears not unless asked for");
            c.at(D,3000).is("DMD","back in D");c.gear=0;c.at(N,3000).is("DMDN","out of D");}
        new Car(true).at(D,3000).at(M,500).at(D,3000).is("","brushed the manual gate");
        gears();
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
        GearVoice.lang=GearVoice.OFF;GearVoice.gears=false;
        // the words in the APK: 16-bit mono 22.05 kHz, short, quiet at both ends, not clipped, alike in loudness
        double[] rms=new double[26];double low=1e9,high=-1e9;
        for(int k=0;k<26;k++){String f="apps/dashboard/res/raw/gear_"+(k<13?"ko_":"en_")+"prndm12345678".charAt(k%13)+".pcm";byte[] b=java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(System.getProperty("vn.root","."),f));
            int n=b.length/2,peak=0;double sum=0,x1=0,y1=0,z1=0;check(b.length%2==0&&n>=Chimes.RATE/4&&n<=Chimes.RATE*8/10,f+": "+n*1000L/Chimes.RATE+" ms");
            for(int i=0;i<n;i++){int v=(short)(b[2*i]&255|b[2*i+1]<<8);peak=Math.max(peak,Math.abs(v));double y=.87*(y1+v-x1),z=.87*(z1+y-y1);x1=v;y1=y;z1=z;sum+=z*z;if(i<20||i>=n-20)check(Math.abs(v)<700,f+": a click at "+i);}
            rms[k]=10*Math.log10(sum/n);low=Math.min(low,rms[k]);high=Math.max(high,rms[k]);check(peak>8000&&peak<32000,f+": peak "+peak);}
        check(high-low<4,"alike in loudness: "+(high-low)+" dB apart");   // two high-passes at 500 Hz, about the ear's weighting (scripts/gear_voice.py has the curve)
        for(String w:new String[]{"p","r","n","d"})check(!new java.io.File(System.getProperty("vn.root","."),"apps/dashboard/res/raw/gear_"+w+".pcm").exists(),"피단 · 알단 are gone");
        // 설정 → 알림음
        for(int d=0;d<2;d++){SettingsLayout.diesel=d==1;int n=0;for(int i=0;i<SettingsLayout.count(SettingsLayout.FX);i++)if(SettingsLayout.row(SettingsLayout.FX,i)==SettingsLayout.FX_GEAR)n++;check(n==(SettingsLayout.GEAR_VOICE?1:0),"its cell once");}
        SettingsLayout.diesel=false;
        System.out.println("PASS GearVoiceTest "+checks+" checks");
    }
    /** 수동 단수 읽기. */
    private static void gears(){
        {Car c=new Car(true).at(D,3000).gear(3,3000).gear(4,3000);c.is("M","off: no gears");GearVoice.gears=true;c.gear(4,3000).is("M","switched on in 4: not told what is in");c.gear(3,3000).is("M3","the next is");}
        for(int lang=GearVoice.KO;lang<=GearVoice.EN;lang++){GearVoice.lang=lang;Car c=new Car(true);c.gear=3;c.at(D,3000).gear(3,3000).is("M","into the gate in 3: only 수동");
            c.gear(4,2000).is("M4","then the next gear");check(c.took>=GearVoice.GEAR_MS&&c.took<=GearVoice.GEAR_MS+170,"said "+c.took+" ms after");
            c.gear(5,1000).gear(6,1000).gear(7,1000).gear(6,1000).gear(2,1000).gear(1,1000).is("M4567621","every one a second apart");
            c.at(D,3000).is("M4567621D","back in D");c.gear=2;c.at(D,3000).is("M4567621D","D's gears: never");}
        GearVoice.lang=GearVoice.OFF;{Car c=new Car(true);c.gear=3;c.at(D,3000).gear(3,3000).gear(4,3000).is("","기어 음성 off: no gears either");}GearVoice.lang=GearVoice.KO;
        // a recording's: the gear changed 0.1 s after the gate; and at 0.5 s
        for(long ms:new long[]{100,500}){Car c=new Car(true);c.word=550;c.gear=3;c.at(D,3000).gear(3,ms).gear(2,3000).is("M","a change "+ms+" ms into the gate goes with 수동");}
        // 550 ms a word: one while 수동 or a gear is said comes after it, of more only the last
        {Car c=new Car(true);c.word=550;c.gear=3;c.at(D,3000).gear(3,700).gear(4,3000).is("M4","a shift while 수동 is said");}
        {Car c=new Car(true);c.word=550;c.gear=6;c.at(D,3000).gear(6,3000).gear(5,350).gear(4,300).gear(3,3000).is("M53","6 5 4 3 quickly: the first and the last");}
        {Car c=new Car(true);c.word=550;c.gear=6;c.at(D,3000).gear(6,3000).gear(5,200).gear(4,200).gear(3,3000).is("M3","under 0.25 s each: only the last");}
        {Car c=new Car(true);c.word=900;c.gear=4;c.at(D,3000).gear(4,3000).gear(5,400).gear(4,330).gear(5,3000).is("M5","5 said, 4 and back to 5 meanwhile: not twice");}
        {Car c=new Car(true);c.gear=4;c.at(D,3000).gear(4,3000);c.busy=true;c.gear(5,2000);c.busy=false;c.gear(5,2000).is("M","another sound for 2 s: dropped");c.gear(4,2000).is("M4","the next one said, though 4 was in before");}
        {Car c=new Car(true);c.gear=4;c.at(D,3000).gear(4,3000);c.busy=true;c.gear(5,400);c.at(D,200);c.busy=false;c.at(D,3000).is("MD","a gear waiting when the gate is left: dropped");}
        // no gear between two (0), a hitch, a break, a code of no gear
        {Car c=new Car(true);c.gear=3;c.at(D,3000).gear(3,2000).gear(0,300).gear(3,2000).gear(0,300).gear(4,2000).is("M4","0 between two gears");c.gear(14,1000).gear(9,1000).gear(4,1000).is("M4","no such gear");}
        {Car c=new Car(true);c.gear=0;c.at(N,3000).gear(0,3000).gear(1,2000).is("M","the first gear there is: only noted");c.gear(2,2000).is("M2","then as ever");}
        for(long gap:new long[]{3000,60000}){Car c=new Car(true);c.gear=3;c.at(D,3000).gear(3,3000).cut(gap).gear(5,3000).is("M","the first gear after "+gap+" ms without");c.gear(4,2000).is("M4","then as ever");}
        {Car c=new Car(true);c.gear=3;c.at(D,3000).gear(3,3000).cut(900).gear(4,2000).is("M4","a hitch of 0.9 s is no break");}
        {Car c=new Car(false);for(int g=1;g<7;g++){c.gear=g;c.at(P,2000);}c.is("","a manual's gears: never");}
        eighth();GearVoice.gears=false;
    }
    /** The 8th gear: a Santa Fe TM's (8AT) is said, a PD's 7DCT has none and its others are as ever. */
    private static void eighth(){
        CarModel was=CarModel.current();
        try{for(int lang=GearVoice.KO;lang<=GearVoice.EN;lang++){GearVoice.lang=lang;CarModel.use("tm_kr");
                Car c=new Car(true);c.gear=6;c.at(D,3000).gear(6,3000).gear(7,1000).gear(8,2000).is("M78","TM: up into 8th");check(c.took>=GearVoice.GEAR_MS&&c.took<=GearVoice.GEAR_MS+170,"8 said "+c.took+" ms after");
                c.gear(7,1000).gear(8,1000).is("M7878","down and up again");c.at(D,3000).is("M7878D","8th in D: never");
                c=new Car(true);c.gear=8;c.at(D,3000).gear(8,3000).is("M","TM: into the gate in 8: only 수동");c.gear(7,2000).is("M7","then the next");
                c=new Car(true);c.word=550;c.gear=8;c.at(D,3000).gear(8,3000).gear(7,200).gear(6,200).gear(5,3000).is("M5","TM: 8 7 6 5 quickly: only the last");
                GearVoice.gears=false;c=new Car(true);c.gear=7;c.at(D,3000).gear(7,3000).gear(8,3000).is("M","TM: 수동 단수 off: no 8");GearVoice.gears=true;
                CarModel.use("pd_kr");c=new Car(true);c.gear=6;c.at(D,3000).gear(6,3000).gear(7,1000).gear(8,2000).gear(7,1000).is("M7","PD: no 8th gear");c.gear(6,1000).is("M76","PD: the rest as ever");}
            GearVoice.lang=GearVoice.OFF;CarModel.use("tm_kr");Car c=new Car(true);c.gear=7;c.at(D,3000).gear(7,3000).gear(8,3000).is("","TM: 기어 음성 off: nothing");
        }finally{CarModel.use(was.product);GearVoice.lang=GearVoice.KO;}
    }
}
