"""Exercise N-Amp's real worker against transient Bluetooth Visualizer failures."""
from pathlib import Path
import subprocess
import tempfile
import unittest

from test_quick_entry_runtime import java_tools

VEHICLE = Path(__file__).resolve().parents[1] / 'shared/src/com/veloster/vehicle'

EFFECT = """package android.media.audiofx;
import java.util.concurrent.CountDownLatch;
public class Visualizer {
    public static final int SUCCESS=0,SCALING_MODE_NORMALIZED=0,SCALING_MODE_AS_PLAYED=1;
    public static final StringBuffer scaling=new StringBuffer();   // P played, N back to normal, x refused; a digit = the attempt that ran
    public static final CountDownLatch opened=new CountDownLatch(1),closed=new CountDownLatch(1);
    public static volatile int attempts,releaseCount,disableCount;
    public static volatile boolean loseSession;
    private final boolean shared;
    private int reads;private static volatile int all;
    public static int reads(){return all;}
    public Visualizer(int session){
        assert session==13;
        if(++attempts==1)throw new IllegalStateException("not connected yet");
        shared=attempts==2;
    }
    public boolean getEnabled(){return shared;}
    public int getCaptureSize(){return 512;}
    public static int[] getCaptureSizeRange(){return new int[]{128,1024};}
    public int setCaptureSize(int size){assert !shared&&size==1024;return SUCCESS;}
    public int setScalingMode(int mode){
        assert !shared:"another app's effect is left alone";
        if(attempts==7){scaling.append('x');throw new IllegalStateException("unsupported");}
        scaling.append(mode==SCALING_MODE_AS_PLAYED?'P':'N');
        return attempts==9?-4:SUCCESS;
    }
    public int setEnabled(boolean on){
        assert !shared;
        if(on)scaling.append(attempts);
        if(!on)disableCount++;
        return SUCCESS;
    }
    public int getSamplingRate(){return shared?44100000:48000000;}
    public int getFft(byte[] data){
        assert data.length==(shared?512:1024);
        if(shared&&(++reads==1||loseSession))return -1;
        data[2]=96;all++;
        opened.countDown();
        return SUCCESS;
    }
    public int getWaveForm(byte[] data){data[0]=(byte)255;return SUCCESS;}
    public void release(){releaseCount++;if(releaseCount==8)closed.countDown();}
}
"""

HARNESS = """package com.veloster.vehicle;
import android.media.audiofx.Visualizer;
import java.util.concurrent.TimeUnit;
public class AmpCaptureHarness {
    static void awaitRate(AmpSpectrum s,int expected)throws Exception{
        float[] bars=new float[32],caps=new float[32],wave=new float[76];
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);
        while(s.copy(bars,caps,wave,android.os.SystemClock.elapsedRealtime())!=expected){
            assert System.nanoTime()<deadline:"did not recover "+expected;
            Thread.sleep(5);
        }
        assert bars[0]>0&&wave[0]>.99f;
    }
    public static void main(String[] args)throws Exception{
        final int D=AmpCapture.DECK_MS;
        assert AmpCapture.deckWait(0)==D&&AmpCapture.deckWait(5)==D-5&&AmpCapture.deckWait(D)==2&&AmpCapture.deckWait(900)==2:"a stall is not caught up";
        assert D==25&&AmpCapture.MISS_MS==50;
        AmpCapture worker=new AmpCapture();
        try{
            AmpSpectrum s=worker.select(AmpSpectrum.BLUETOOTH,true);
            assert Visualizer.opened.await(2,TimeUnit.SECONDS);
            awaitRate(s,44100);
            assert Visualizer.attempts==2&&worker.select(13,true)==s&&Visualizer.scaling.length()==0;
            Visualizer.loseSession=true;
            awaitRate(s,48000);
            assert Visualizer.attempts==3&&Visualizer.releaseCount==1&&Visualizer.disableCount==0;
            // 카세트 -> N앰프 -> 카세트: each its own capture, the level asked for before it runs and put back after
            AmpSpectrum amp=worker.select(13);
            assert amp!=s&&!amp.asPlayed&&!amp.deck&&s.deck&&worker.select(13)==amp;
            awaitRate(amp,48000);
            assert Visualizer.scaling.toString().equals("P3N4"):Visualizer.scaling;
            // N앰프 is read as often as the decks (it was every 50 ms): 1 s has clearly more than 20 reads, never a spin
            int from=Visualizer.reads();Thread.sleep(1000);int n=Visualizer.reads()-from;
            assert n>22&&n<=1000/2:"N앰프 reads a second: "+n;
            awaitRate(worker.select(13,true),48000);
            assert Visualizer.scaling.toString().equals("P3N4P5"):Visualizer.scaling;
            // refused, by an exception or by a status: the default capture still runs, nothing to put back
            for(int i=0;i<2;i++){awaitRate(worker.select(13),48000);awaitRate(worker.select(13,true),48000);}
        }finally{worker.select(0);}
        assert Visualizer.closed.await(2,TimeUnit.SECONDS);
        assert Visualizer.disableCount==7&&Visualizer.scaling.toString().equals("P3N4P5N6x78P9"):Visualizer.scaling;
    }
}
"""


class AmpCaptureTests(unittest.TestCase):
    def test_bluetooth_reconnect_and_shared_effect(self):
        java, javac = java_tools()
        with tempfile.TemporaryDirectory() as tmp:
            files = [VEHICLE / 'AmpCapture.java', VEHICLE / 'AmpSpectrum.java']
            for name, code in {
                'android/media/audiofx/Visualizer.java': EFFECT,
                'android/os/SystemClock.java': 'package android.os; public class SystemClock {public static long elapsedRealtime(){return System.nanoTime()/1000000;}}',
                'AmpCaptureHarness.java': HARNESS,
            }.items():
                path = Path(tmp) / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(code, encoding='utf-8')
                files.append(path)
            subprocess.run([javac, '-encoding', 'UTF-8', '-source', '7', '-target', '7', '-nowarn',
                            '-d', tmp, *map(str, files)], check=True)
            subprocess.run([java, '-ea', '-cp', tmp, 'com.veloster.vehicle.AmpCaptureHarness'],
                           check=True, timeout=10)
