// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

/** 페달 반응 (owner 12-31): 끔 is the sound without it to the last bit, before and after it was on; louder with the pedal and a murmur after a
 *  lift, more of each step by step; under the ceiling; no click when it is switched; only the engines it was made for. A made-up
 *  drive, nothing is played. */
public final class PedalToneTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    private static final int R=EngineSynth.RATE,B=512;
    /** 0 idle, 2 a third of the pedal, 4 floored, 7 lifted, 9.5 idle; a value each 80 ms. by from second `at` on, before it was. */
    private static float[] drive(double was,double by,double at,double vol)throws Exception{
        ExhaustEngine e=ExhaustEngineTest.open();PedalTone t=new PedalTone();e.volume=vol;float[] f=new float[11*R/B*B];
        for(int i=0;i<f.length;i+=B){
            double s=(int)(i/(double)R/.08)*.08;long ms=1000+Math.round(s*1000);
            double p=s<2?0:s<4?.33:s<7?Math.min(1,.33+(s-4)*3):0,rpm=s<2?800:s<4?2500:s<7?2500+(s-4)*1100:s<9.5?5800-(s-7)*1500:800;
            t.to=i>=at*R?by:was;e.set(rpm,t.ahead(p,ms,Math.round(i*1000.0/R-s*1000)),3,ms,Math.round(i*1000.0/R-s*1000));e.render(f,i,B);
            float[] g=java.util.Arrays.copyOfRange(f,i,i+B);t.run(g,B,e.rpmNow(),e.loadNow(),s>=4&&s<7?1:0);System.arraycopy(g,0,f,i,B);}
        return f;}
    private static double rms(float[] f,double a,double b){return ExhaustEngineTest.rms(f,(int)(a*R),(int)(b*R));}
    private static double corner(float[] f,double a,double b){double m=0;for(int i=(int)(a*R)+3;i<Math.min(f.length,b*R);i++)m=Math.max(m,Math.abs(f[i]-3*f[i-1]+3*f[i-2]-f[i-3]));return m;}
    public static void main(String[] a)throws Exception{
        ExhaustEngine e=ExhaustEngineTest.open();float[] plain=new float[B],same=new float[B];PedalTone t=new PedalTone();
        for(int k=0;k<200;k++){e.set(1500+k*20,k%50/50.0,2);check(t.ahead(k%50/50.0,1000+k*46,0)==k%50/50.0,"off: the pedal as it is");e.render(plain,0,B);System.arraycopy(plain,0,same,0,B);t.run(same,B,e.rpmNow(),e.loadNow(),1);check(java.util.Arrays.equals(plain,same),"off: not one sample");}
        t.to=1;t.run(same,B,4000,1,1);check(!java.util.Arrays.equals(plain,same),"on: heard");t.to=0;for(int k=0;k<40;k++)t.run(same,B,4000,1,1);
        System.arraycopy(plain,0,same,0,B);t.run(same,B,4000,1,1);check(java.util.Arrays.equals(plain,same),"off again: not one sample");
        float[] off=drive(0,0,0,1);double lift=0,full=0;
        for(int k=1;k<SynthSet.PEDAL_BY.length;k++){float[] on=drive(SynthSet.PEDAL_BY[k],SynthSet.PEDAL_BY[k],0,1);
            double up=20*Math.log10(rms(on,5,6.8)/rms(off,5,6.8)),mu=20*Math.log10(rms(on,7.2,8)/rms(off,7.2,8)),id=20*Math.log10(rms(on,1,1.9)/rms(off,1,1.9)),pk=0;for(float x:on)pk=Math.max(pk,Math.abs(x));
            System.out.printf("PedalTone %s: floored %+.1f dB, lifted %+.1f dB, idle %+.2f dB, peak %.3f, corner x%.2f%n",SynthSet.PEDAL.names[k],up,mu,id,pk,corner(on,0,11)/corner(off,0,11));
            check(up>full+.1&&up<5,"louder floored: "+up);check(Math.abs(id)<.2,"idle as it was: "+id);check(pk<=SourceTone.CEIL+1e-6,"under the ceiling: "+pk);full=up;}
        for(double[] x:new double[][]{{0,1.5},{1.5,0}}){float[] f=drive(x[0],x[1],5.5,1);double c=corner(f,5.45,5.95)/Math.max(corner(f,4.5,5.4),corner(f,6,6.9));check(c<1.3,"no click from "+x[0]+" to "+x[1]+": "+c);}
        for(float x:drive(1.5,1.5,0,2))check(Math.abs(x)<=SourceTone.CEIL+1e-6,"at 200 % too");
        check(SynthSet.pedal(SynthSet.A,0)&&SynthSet.pedal(SynthSet.B,20)&&SynthSet.pedal(SynthSet.OLD,SettingsLayout.SOUND_CALM),"both synthesizers and 차분한 순정+");
        for(int k=0;k<25;k++)if(k!=SettingsLayout.SOUND_CALM)check(!SynthSet.pedal(SynthSet.OLD,k),"not engine "+k);
        java.util.Map<String,Object> m=new java.util.HashMap<String,Object>();check(SynthSet.read(m)[SynthSet.PEDAL.at]==0&&SynthSet.params(SynthSet.read(m))[20]==0,"off at first");
        for(int k=0;k<4;k++){m.put("engine_sound_pedal",k);check(SynthSet.params(SynthSet.read(m))[20]==new double[]{0,.5,1,1.5}[k],"half, all, 1.5 x");}
        System.out.println("PedalToneTest: "+checks+" checks passed");
    }
}
