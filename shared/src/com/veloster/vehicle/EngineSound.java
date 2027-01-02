package com.veloster.vehicle;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.SystemClock;

/**
 * Plays EngineSynth from the shared Telemetry. On this head unit an app's PCM reaches the amplifier only after the
 * micom opens a path for it (MicomAudioService.startAudio; AudioService never asks), which is why the first version,
 * a plain media-stream AudioTrack, was silent in the car. ROUTES (firmware analysis; tried in the car 2026-11-03): the
 * navi mix channel (Android STREAM_NAVI 12, plays over radio and music) as a system alarm, the only one that sounds
 * (front speakers, no bass), or as a navi sound effect; the main channel as a music source; and the plain media
 * stream without the micom. The last three were silent. Silent in reverse and without fresh rpm.
 */
final class EngineSound implements Runnable {
    /** Android stream and micom stream type per route (SettingsLayout.SOUND_ROUTES names them). */
    private static final int STREAM_NAVI=12;   // android.media.AudioSystem.STREAM_NAVI on this firmware
    private static final int[] ROUTE_STREAM={STREAM_NAVI,STREAM_NAVI,AudioManager.STREAM_MUSIC,AudioManager.STREAM_MUSIC};
    private static final int[] ROUTE_MICOM={0x41,0x40,0x31,-1};   // SYSTEM_ALARM, NAVI_SOUNDEFFECT, MY_MUSIC, none
    /** 음악과 섞기 (EngineAudioRoute, from upstream 6095b96b): the 5th route, its own channel at the same priority as the music.
     *  Not usable (another firmware, the channel's identity or settings not as expected, no micom listener): route 0. */
    static final int MIX=4;
    private static final int BLOCK=512;   // about 46 ms at 11.025 kHz on top of the 40..80 ms hscan rate
    /** MIX writes blocks of 256 and asks for 4 of them (2048 B, from upstream 9ae46ddd · 67d589cf): its notification output
     *  takes buffers smaller than the music output's 4096 B that getMinBufferSize reports (1024 B starved in the Veloster);
     *  refused, the minimum. About 116 ms ahead instead of 232. Only on MIX: route 0 is the navi output. */
    private static final int MIX_BUFFER=BLOCK/2*2*4;
    /** 소리 반응 속도 "빠름": blocks of 256 (23 ms) and a buffer of 2 blocks instead of 512 and 4, so the sound is written about
     *  70 ms instead of 139 ms ahead. The risk is a gap when the UI thread stalls (the draw takes 40..130 ms here), which is why
     *  it is a switch; read when the thread starts, so changing it restarts the thread. */
    static volatile boolean fast;
    /** 안내·통화 양보 (SoundYield.OFF / DUCK / STOP) and 속도 따라 키우기 level (0..3). The mode is read when the thread
     *  starts (OFF: no voice is followed, the path is open while the rpm comes, RPM_GONE_MS), so changing it restarts the thread. */
    static volatile int yieldMode,boostLevel;
    /** 소리 위치 (SettingsLayout.SOUND_PLACES). 앞: route 0, the alarm channel (the firmware's front). 자동 (소스 따라, owner 12-21,
     *  default): the source's own session on the music output (SRC) while the source is one the Android main output carries, else
     *  route 0, followed while it plays. 전체 · 뒤 (owner 12-20) play on our own channel (MIX) with that speaker position; silent or
     *  front only in our car (12-21), so the menu no longer offers them (a saved 전체 · 뒤 reads as 자동), the code stays.
     *  Read when the thread starts, so changing it restarts the thread. */
    static final int PLACE_FRONT=0,PLACE_ALL=1,PLACE_REAR=2,PLACE_AUTO=3;   // = SettingsLayout.PLACE_*
    static volatile int place=PLACE_AUTO;
    private static final int[] PLACE_POSITION={EngineAudioRoute.FRONT,EngineAudioRoute.ALL,EngineAudioRoute.REAR};
    /** 자동's other route: STREAM_MUSIC with the playing source's session, no micom call (the source stays). V141 libaudioflinger
     *  MixerThread::prepareTracks_l mutes every main-output track whose session is not the one MicomAudioService set for the
     *  source (setAudioSessionTrack); with that session our track rides the source's own path: every speaker, the knob, fader
     *  and tone as the music (sound_path_gen5w 12-21 report, 3절). */
    static final int SRC=5;
    /** SRC's track: a static buffer looping forever (MODE_STATIC, loop 0..RING, count -1) that we keep filled RING_AHEAD frames
     *  ahead of the play position, not a stream. Why (owner 12-21: "들리는 동안 음악이 엄청 끊기고"): our track shares the
     *  music's mixer, and 4.2's MixerThread::prepareTracks_l, when one active stream track has too few frames, marks the whole
     *  mixer not ready and skips mixing that round, every other round while it stays short, so the bluetooth music stops with
     *  it. A Java writer cannot avoid running short (this app's GC_FOR_ALLOC pauses reach 549 ms, our dump 44 underruns in the
     *  first 12 s, 181 in 87 s with the stereo trial). A looping static track always has frames (framesReady = UINT_MAX), so the
     *  mixer never waits for it; when we fall behind it plays the silence we leave behind the play position. A firmware where
     *  the ring is refused or its position does not move (RING_STILL_MS): the stream track as before, for the process. */
    static final int RING=2*EngineSynth.RATE,RING_AHEAD=2048;   // 2 s; the lead = the stream track's 4096 B
    /** The lead in use: RING_AHEAD, or the hidden engine_sound_lead (no menu; owner 12-21 A/B of the delay, `carpi t 'set engine_sound_lead 1024'`), live. */
    static volatile int ringLead=RING_AHEAD;
    /** The synthesizers' ring (stereo): 1 s, half the copying of a 2 s one; its lead starts at ringLead, as quick as the old sounds,
     *  and goes up by itself while lates come (leadAuto). Their thread: SYNTH_NICE, over the drawing's 0 but not the audio band
     *  that made the drawing stutter; at 0 among a full head unit's threads it got 0.39 s of the 0.51 s of CPU it needed a second (12-23). */
    static final int SYNTH_RING=EngineSynth.RATE,SYNTH_NICE=android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY;
    /** Hidden A/B (owner 12-22): frames of the glide at a late ring's seams, 0 = none (as before). */
    static volatile int ringFade;
    /** What a late ring plays (owner 12-22 "소리가 끊길 때 이전 값을 재생하는 건 오히려 가속할 때 어색해"). Default: every put also lays TAIL
     *  frames past our end, the last engine cycle (two turns) repeated at the rpm and slope of now, full for HOLD and then down
     *  to 0, and past it silence; the next put writes over it, so on time nothing changes. After a late we go on where the
     *  tail's firings line up with ours and blend over SEAM. true (hidden engine_sound_late_old 1): the sound of a loop (2 s)
     *  ago, as before, for the A/B. Live. */
    static volatile boolean lateOld;
    static final int TAIL=EngineSynth.RATE*2/5,HOLD=EngineSynth.RATE*3/10,SEAM=EngineSynth.RATE/100;
    /** The lowest rpm the tail's cycle follows, and the frames kept behind the head for it (more than that cycle) before they are zeroed. */
    static final int TAIL_RPM=RingTail.RPM,KEEP=EngineSynth.RATE*120/TAIL_RPM+100;
    /** Hidden A/B engine_sound_lead_auto (owner 12-22, after de22ev-ves core/src/ves/core/WritePacer.java:81-84, where a late
     *  raises the queue x1.25 up to the buffer and never lowers it): each late raises the ring's lead x1.25 up to LEAD_MAX, and
     *  every LEAD_CALM_MS without one takes LEAD_STEP back toward ringLead (the owner's pick). Up fast, down slow as a jitter
     *  buffer: the car's lates come in bursts (12-22 at 1536: 1..4 per 30 s, once 15 in 36 s), so one calm 10 s is not proof;
     *  4096 back to 1536 takes 20 calm steps (at least 200 s). A step (128) is under 2 blocks, so lowering never reads as a late.
     *  Off: ringLead, as before. */
    static volatile boolean leadAuto;
    static final int LEAD_MAX=4096,LEAD_STEP=128;static final long LEAD_CALM_MS=10000;
    /** Hidden A/B engine_sound_stage (owner 12-22): SRC's tone as SourceTone's own chain (0, as before) or de22ev-ves's
     *  OutputStage (1, SourceTone.VES); the high-pass in both is toneCut (engine_sound_hpf). Live. */
    static volatile int stage;
    /** 저음 더 0..2 (EngineSynth.bass; SRC's SourceTone cut at BASS_CUT_HZ while > 0), live. */
    static volatile double bass;
    /** SRC's SourceTone cut in Hz = 설정 → 엔진 사운드 → 저음 (engine_sound_hpf, SettingsLayout.BASS_HZ; 0 = none, any other by TEST set), live. */
    static volatile double toneCut=SourceTone.CUT_HZ;
    /** 음악 중 크게 (engine_sound_loud): SourceTone.loud, live. */
    static volatile boolean loud=true;
    /** Standing, on the parking brake, in N, an automatic, each value live (LaunchWatch.FRESH_MS). */
    static boolean launchReady(VehicleProfile p,Val speed,Val park,Val selector,Val brake){
        return p.trans!=VehicleProfile.Trans.MT&&live(speed)&&speed.value<.5f&&live(park)&&park.value>0&&live(selector)&&(int)selector.value==LaunchWatch.NEUTRAL&&live(brake);}
    private static boolean live(Val v){return LaunchWatch.fresh(v.valid,v.ageMs);}
    /** 런치 소리 (engine_sound_launch), live: LaunchWatch says when, only the 사용자 기여 engines that have one play it (EngineSynth.launches). */
    static volatile boolean launch;
    /** 4기통 터보 · 물리 모델's PCM, read once per process (it took 0.3..0.8 s on the audio thread at every start); each thread plays its own copy. */
    private static volatile LoopEngine loopsPack;
    static final long RING_STILL_MS=1500;
    /** After a late we write again this far ahead (at most the lead): two of 4.2's mixer steps (2048 frames at 44.1 kHz = 46 ms). One 23 ms block, as before, was passed by the next step: late again, ten times a second in a log from the car. A new ring that has played nothing yet starts a block ahead, as before. */
    static final int RESTART=1024;
    /** The lead the last synthesizer's ring had come to: the next one (off and on, another source, 44.1 <-> 22.05) goes on from it, never past LEAD_MAX, and down as ever. */
    private static volatile int ringLearned;
    /** A ring that stood this long after running gets a new track, again each STILL_REOPEN_MS while it stands. Owner 12-22
     *  12:31..12:35 (test-1222g): the music paused, the ring stopped 56 s later, the music came back and ours did not in 70 s,
     *  until 엔진음 off and on (a new track). The output had left the old track behind (its position never moved again), so
     *  waiting could never end. A new track while it stands is silent either way (the output is not playing it). */
    static final long STILL_REOPEN_MS=5000;
    /** Hidden engine_sound_ring44 (owner 12-22, the next drive's first A/B): 자동's ring at the output's 44.1 kHz, filled by
     *  Up4 from the synth's 11.025 kHz, so the mixer plays it as it is instead of resampling it ("탁" only with our track in
     *  the mix, none with the music alone, none from the samples we write: IdleSim). Live (the ring swaps over a fade). */
    static volatile boolean ring44;
    static final int UP44=4;
    /** Hidden engine_sound_smooth 0..1 (owner 12-22 "1000rpm 만되도 좀 부드러운 소리야. 아이들 소리를 좀 부드럽게"), live. Below
     *  SMOOTH_TOP rpm, fully at SMOOTH_FULL and under, the synth's output goes through a one-pole low-pass at SMOOTH_HZ (the
     *  firing pulse's sharp onset rounded) and the tone's limiter releases SMOOTH_REL x slower, so it no longer springs back in
     *  the long gaps between idle firings to clamp each one (IdleSim: at 650..700 rpm the gain swung 0.35..0.42 per firing,
     *  0.23 at 1000). 0, and from SMOOTH_TOP up: not touched, the same bytes. Bass not raised (a low-pass only takes away). */
    static volatile double smooth;
    static final double SMOOTH_TOP=1000,SMOOTH_FULL=750,SMOOTH_HZ=700,SMOOTH_REL=4;
    /** 튐 기록 (owner 12-22): a step between neighbours the head will play over CLICK_RATIO x the biggest step of the last
     *  CLICK_BLOCKS blocks (about 1 s) and over CLICK_MIN goes to the click record, logged by another thread. */
    static final double CLICK_RATIO=1.5;static final int CLICK_MIN=1000,CLICK_BLOCKS=22;
    static volatile boolean ringRefused;
    /** 자동's ring stands: its place has not moved for STANDS_MS (the output went to sleep about a minute after the music paused, 12-22). Nothing
     *  rendered then is heard, so route() says off (a beep takes its own track), one already given to us goes there too (pass), and a
     *  stop or a source change closes at once instead of waiting for a fade that is never played. */
    private volatile boolean stands;
    static final long STANDS_MS=300;
    /** A ring that never moved (started while the output slept): route 0 plays, and the silent ring is kept to see the output wake,
     *  a new one every PROBE_MS (the output can leave an old track behind, STILL_REOPEN_MS). Rare: each is a buffer for the GC. */
    static final long PROBE_MS=30000;
    /** How often 자동 reads the source (MicomAudioManager.getAudioMode: the service's mPreAudioMode, the mode the session gate follows): SourceWatch, never on the audio thread. */
    static volatile long SOURCE_POLL_MS=1000;   // (a test asks faster)
    /** Every output's start and end (owner 12-22, kernel sources report 1절, C457 tcc893x = our V141's): the main output 자동
     *  plays on (Audio1 I2S, tcc-pcm-ch1.c:606-688) turns its volume back in one step 20 ms after the clock starts and stops
     *  with no mute, closing after 3 s of no audio; route 0's (SPDIF, tcc-pcm.c) has no mute at all. So a new output first
     *  plays START_SILENCE_MS of zeros (the output's start and its volume step land on silence), then FADE_IN_MS up from 0;
     *  a stop fades FADE_OUT_MS down to 0 and plays zeros until the fade has left the track (drain), and only then stops it.
     *  While it plays nothing stops, pauses or re-creates the track; 자동's source change fades out, then opens the new one. */
    static final int START_SILENCE_MS=200,FADE_IN_MS=100,FADE_OUT_MS=80;
    static final int START_SILENCE=START_SILENCE_MS*EngineSynth.RATE/1000,FADE_IN=FADE_IN_MS*EngineSynth.RATE/1000,FADE_OUT=FADE_OUT_MS*EngineSynth.RATE/1000;
    /** A micom audio mode's track session (V141 MicomAudioService.setAudioSessionTrack, names AudioManager.SESSION_TRACK_*) for the
     *  sources the Android main output carries; 0 for the rest (radio, CarPlay, none): route 0. Bluetooth 14: session 13, its
     *  track playing on the main output in our car's dump (12-21, Server at 44.1 kHz). */
    static int sourceSession(int mode){
        switch(mode){case 9:return 11;case 25:return 12;case 18:return 10;case 10:return 22;case 23:return 21;case 14:return 13;default:return 0;}
    }
    static String sourceName(int mode){
        switch(mode){case 9:return "USB";case 25:return "USB video";case 18:return "my music";case 10:return "DMB";case 23:return "Android Auto";
            case 14:return "bluetooth";case 1:case 2:case 3:return "radio";case -1:return "unknown";default:return "mode";}
    }
    private final Context context;
    /** The car values the audio thread reads: the app's Telemetry, or in the :sound process SoundLink.Fed (the app's, by pipe). */
    interface Source{void sample(int i,long now,Val out);VehicleProfile profile();}
    /** One value as the audio thread reads it, filled in place: the :sound process allocates nothing per block (owner 12-22:
     *  a GC there paused 6+779 ms under load), so no GC runs while it plays. */
    static final class Val{float value;boolean valid;long ageMs;}
    final Telemetry data;private final Source src;
    /** Hidden A/B engine_sound_process (owner 12-22 "별도 프로세스"): 1 = the synth and the track run in the :sound process
     *  (SoundService), fed by SoundLink, so this app's GC pauses (41..549 ms seen) never stop the audio thread; 0 = here, as
     *  before. Read by play(); after 3 failures of the process in 2 min, here again for this run (SoundLink.failed). */
    static volatile int process;
    private SoundLink.Client link;
    private volatile Thread thread;
    /** The last thread stopped, still fading out and draining (at most about 0.3 s); a new one waits for it. */
    private volatile Thread fading;
    /** True while a thread plays or still fades out (:sound says it is quiet only after that, SoundLink). */
    boolean sounding(){Thread t=thread,f=fading;return t!=null&&t.isAlive()||f!=null&&f.isAlive();}
    volatile float volume=.7f;
    private int route=-1;
    /** A one-shot beep (ShiftBeep.pcmMix, already at EngineSynth.RATE, mono) mixed into the stream so a shift beep is
     *  heard over the engine sound: the car's single alarm path carries only one AudioTrack, so a second one is masked
     *  by this stream. One object per beep: a new beep can never be continued or cleared with the old one's position. */
    static final class Beep{final short[] pcm;final float gain;final boolean tape;volatile boolean cut;int pos;final Own own;Beep(short[] p,float g){this(p,g,false);}   // pos: the audio thread's alone
        Beep(short[] p,float g,boolean t){this(p,g,t,null);}
        Beep(short[] p,float g,boolean t,Own o){pcm=p;gain=g;tape=t;own=o;}
        /** A cut one's last n samples, down to nothing. */
        Beep end(int n){short[] t=new short[n];for(int i=0;i<n&&pos+i<pcm.length;i++)t[i]=(short)(pcm[pos+i]*(n-i)/n);return new Beep(t,gain,true);}}
    /** The same sound on its own track (ShiftBeep.send); false: that track is busy. */
    interface Own{boolean ring();}
    final java.util.concurrent.atomic.AtomicReference<Beep> beep=new java.util.concurrent.atomic.AtomicReference<Beep>();
    /** The thread ended by itself (AudioTrack refused, a write error): route() says off, so a beep takes its own track,
     *  and play() tries again RETRY_MS on (soundTick calls it 20 times a second). */
    private volatile boolean dead;private volatile long diedAt;private static final long RETRY_MS=3000;
    /** The micom path this stream holds open (-1 = none): ShiftBeep's own track must not close it under us when its beep ends. */
    static volatile int pathType=-1;
    /** 양보 끔: the micom path lowers the music for as long as it is open, so it opens with the first rpm (0 rpm too), a beep or
     *  미리듣기, and goes SoundYield.SILENCE_CLOSE_MS after none came for this long: 10 s in all, so hscan's short cuts never
     *  let the music up and down (2027-01-02: a car without rpm had its music lowered by a silent engine). */
    static final long RPM_GONE_MS=8000;
    EngineSound(Context context,final Telemetry data){this.context=context;this.data=data;
        src=new Source(){public void sample(int i,long now,Val o){Telemetry.Sample x=data.sample(i,now);o.value=x.value;o.valid=x.valid;o.ageMs=x.age(now);}public VehicleProfile profile(){return data.profile();}};}
    /** The :sound process's: values from the app (SoundLink.Fed), never a link of its own. */
    EngineSound(Context context,Source src){this.context=context;this.data=null;this.src=src;}
    /** One per process (2026-11-30): the dashboard view and the floating window drive the same synth, so 엔진 사운드 = 항상
     *  plays without the view and the two never play at once (play() is idempotent per route). Cheap until play() starts its thread. */
    private static EngineSound one;
    static synchronized EngineSound shared(Context c,Telemetry data){if(one==null)one=new EngineSound(c.getApplicationContext(),data);return one;}
    /** The route playing (-1 = off). */
    synchronized int route(){SoundLink.Client l=link;if(l!=null&&l.live())return l.route();return dead||thread==null||stands?-1:route;}   // no thread (a recording without its pack): off, so a beep takes its own track
    void volume(int percent){volume=Math.max(0,Math.min(200,percent))/100f;}   // up to 200 %: EngineSynth drives the extra into the soft clip
    /** Queue a beep to ride on the next blocks of the engine stream at gain g (0..2, above 1 clips harder). A new beep replaces one still playing. */
    void mixBeep(short[] pcm,float g){mixBeep(pcm,g,null);}
    /** own: how it rings by itself, should our output turn out to stand before any of it was heard. */
    void mixBeep(short[] pcm,float g,Own own){SoundLink.Client l=link;if(l!=null&&l.live()){l.beep(pcm,g);return;}beep.set(new Beep(pcm,Math.max(0,Math.min(ShiftGuide.Beep.MAX_VOL/100f,g)),false,own));}
    /** The ring stands: a beep not begun goes to its own track now. One begun waits for o.still (should the output come back it goes on), then
     *  goes there whole if none of it was played, else it is dropped: never late with the music, never twice. */
    private void pass(Out o){
        Beep b=beep.get();if(b==null||o.still==0&&(b.pos>0||b.own==null))return;
        int L=o.ring.pcm.length;boolean unheard=b.pos<=(o.ring.w-o.ring.head+L)%L/o.ring.up;
        if(b.own==null||!unheard||b.own.ring())beep.compareAndSet(b,null);
        else if(b.pos>0)beep.compareAndSet(b,new Beep(b.pcm,b.gain,false,b.own));   // its track is busy: again on the next round
    }
    /** A 카세트 tape sound (TapeSound): only where nothing else rides or an older one does; every mixBeep replaces it. False: not taken. */
    boolean mixTape(short[] pcm,float g){SoundLink.Client l=link;if(l!=null&&l.live())return l.tape(pcm,g);Beep b=beep.get();
        return (b==null||b.tape)&&beep.compareAndSet(b,new Beep(pcm,Math.max(0,Math.min(ShiftGuide.Beep.MAX_VOL/100f,g)),true));}
    /** Fades a tape sound out within a block; an alert is left alone. */
    void cutTape(){SoundLink.Client l=link;if(l!=null&&l.live()){l.cutTape();return;}Beep b=beep.get();if(b!=null&&b.tape)b.cut=true;}
    /** Engine and exhaust (EngineSynth tables), pop rate / turbo whistle / blow-off in percent of the voice's own, and
     *  the latency compensation in ms. Picked up by the audio thread on its next block. */
    private volatile EngineSynth.Voice voice=EngineSynth.voice(0,0);
    volatile double popRate=1,turboVol=1,bovVol=1,lead=.08;
    volatile int voiceEngine,voiceExhaust;   // what voice() was given, for SoundLink
    void voice(int engine,int exhaust){if(engine==SettingsLayout.USER_V6)UserV6Load.prepare(context);voiceEngine=engine;voiceExhaust=exhaust;voice=EngineSynth.voice(engine,exhaust);rec=engine==SettingsLayout.SOUND_CALM?CALM:engine==SettingsLayout.SOUND_MYCAR?MYCAR:engine-EngineSynth.engines()==RecordedEngine.IDS.length?LOOPS:recorded(engine);}   // SettingsLayout.SOUND_LOOPS
    /** 녹음 엔진음 (from upstream 1662568e, RecordedEngine): the engines after the synth's in SettingsLayout.SOUND_ENGINES are the
     *  NEMESIS recordings (-1: the synth). A recording plays only from the pack the phone brought (EnginePackIn); without it,
     *  nothing (never the synth instead). Changing it or a new pack restarts the thread (play). */
    private volatile int rec=-1;private int startedRec=-1,startedGen,startedKind;
    /** rec for 4기통 터보 · 물리 모델: the synth (engine 0's voice) with LoopEngine's built-in pack from the APK's assets. */
    static final int LOOPS=-2;
    /** rec for 4기통 터보 · 내 차 녹음 (SettingsLayout.SOUND_MYCAR): engine 0's voice with LoopEngine reading MYCAR_DIR, the pack
     *  a private tool outside the repo copies there (bank.properties + PCM, EngineSamplePack's format, LoopEngine.ID layers). Not in the
     *  repo or the APK. Unreadable: the synth alone, logged. */
    static final int MYCAR=-3;
    /** rec for 차분한 순정+ (SettingsLayout.SOUND_CALM): ExhaustEngine alone, its pack from the APK's assets, no EngineSynth. */
    static final int CALM=-4;
    private static volatile ExhaustEngine calmPack;
    /** 차분한 순정+ plays (set by run() before it opens an output): 자동's tone stage only holds the ceiling, which the sound
     *  itself never reaches. No drive, no make-up (they squeezed the synth's 20 dB from idle to full throttle into 3) and no
     *  cut: 저음's saved Hz was picked for the synth and would thin this one, and its own bass is already set (owner 12-22,
     *  "시안 그대로"). 음악 중 크게 off is a plain CALM_QUIET x here, so its range stays whatever the switch says. */
    private volatile boolean flat;
    static final float CALM_QUIET=.5f;
    /** SynthSet's values for this sound (a new array on every change): the family and engine to play, and every slider. The family
     *  is read when the thread starts, the rest on every block. */
    volatile int[] synth=SynthSet.read(null);
    /** Hidden engine_sound_synth_rate: 44100 (the pages' own), or 22050 where that is too much for the CPU. synthSlow: this run found it
     *  so (over SLOW_CPU of one core for SLOW_S s of sound) and went down by itself, logged. */
    static volatile int synthRate=44100;private static volatile boolean synthSlow;
    static final double SLOW_CPU=.6;static final int SLOW_S=5;
    static int synthRateNow(){return synthSlow||synthShed||synthRate<44100?22050:44100;}
    /** The whole head unit is out of CPU (CpuWatch.load; the minutes after a start): half the rate until it has room again. */
    private static volatile boolean synthShed;static final long BOOT_MS=180000;
    /** The rate of the outputs open() makes now, 0 = the 11.025 kHz mono ones (the audio thread's alone). */
    private int hiRate;
    static final String MYCAR_DIR="i30dashboard/engine_mycar";
    static java.io.File myCarDir(){return new java.io.File(android.os.Environment.getExternalStorageDirectory(),MYCAR_DIR);}
    /** The sheet shows 내 차 녹음 only while this is true (one stat, when the settings load or the sheet opens). */
    static boolean myCarThere(){if(!SettingsLayout.TRIAL_SOUNDS)return false;try{return EngineSamplePack.installed(myCarDir());}catch(RuntimeException e){return false;}}
    private static volatile LoopEngine myCarPack;private static volatile long myCarStamp;
    static int recorded(int engine){int k=engine-EngineSynth.engines();return k>=0&&k<RecordedEngine.IDS.length?k:-1;}
    volatile double engineMix=1;
    /** 엔진음 in percent: the engine itself against the turbo whistle and blow-off (0 = only those). */
    void engineMix(int percent){engineMix=Math.max(0,Math.min(100,percent))/100.0;}
    /** 시험 effects in percent (0 = off): limiter, upshift crack, downshift bubble; the pop window in percent (100 = as before). */
    volatile double limiterVol,crackVol,bubbleVol,popLen=1;
    void trialFx(int limiterPercent,int crackPercent,int bubblePercent,int popLenPercent){limiterVol=limiterPercent/100.0;crackVol=crackPercent/100.0;bubbleVol=bubblePercent/100.0;popLen=popLenPercent/100.0;}
    /** The sound comes out on the music's own output (SRC), where 반응 속도 changes nothing (the ring's own lead). For the settings. */
    static volatile boolean onMusic;
    /** True while 미리듣기 drives the sound (the settings dim nothing on it; for the log and tests). */
    static volatile boolean revActive;
    void trims(int popPercent,int turboPercent,int bovPercent,int leadMs){popRate=popPercent/100.0;turboVol=turboPercent/100.0;bovVol=bovPercent/100.0;lead=leadMs/1000.0;}

    /** Idempotent. route -1 stops. A new route stops the old thread first, so its endAudio never closes the new path. */
    synchronized void play(int r){
        if(data!=null&&process==1&&!SoundLink.failed){   // :sound: never this thread at the same time
            Thread old=thread;thread=null;if(old!=null)fading=old;
            Thread f=fading;if(f!=null)try{f.join(1500);}catch(InterruptedException e){Thread.currentThread().interrupt();}   // its fade first: never two at once
            dead=false;route=-1;startedRec=-1;
            if(link==null)link=new SoundLink.Client(context,this);
            link.want(r);return;}
        if(link!=null&&link.live()){link.quit();return;}   // here only once the process went quiet (soundTick asks again 20 times a second)
        if(dead){if(r>=0&&SystemClock.uptimeMillis()-diedAt<RETRY_MS)return;dead=false;thread=null;route=-1;}
        int k=rec,g=EnginePackIn.gen,kd=synth[SynthSet.KIND.at];
        if(r==route&&(r<0||kd==startedKind&&(kd!=SynthSet.OLD||k==startedRec&&g==startedGen)))return;
        Thread old=thread;thread=null;if(old!=null)fading=old;   // it fades out on its own (FADE_OUT_MS, then drains): the caller (the UI) never waits
        route=r;startedRec=k;startedGen=g;startedKind=kd;
        if(kd==SynthSet.OLD&&k>=0&&r>=0&&!EngineSamplePack.installed(EngineSamplePack.folder(context.getFilesDir())))return;   // no pack: silent until one comes (gen)
        if(r>=0&&r<=MIX){final Thread before=fading;   // the new thread opens only after the old one closed, so its endAudio never closes the new path
            thread=new Thread(new Runnable(){public void run(){
                if(before!=null)try{before.join(1500);}catch(InterruptedException e){Thread.currentThread().interrupt();}
                EngineSound.this.run();}},"engine-sound");
            thread.start();}
    }

    /** One output: the track and the micom path it holds (route 0..3, MIX or SRC). 자동 swaps it while the sound plays. */
    private static final class Out{
        int r,micom=-1,stream,blk,bytes,session;long aheadMs;
        AudioTrack track;Object router;EngineAudioRoute mix;SoundYield yield;MicomListener ears;boolean open,byRpm,refused;double lastGain;   // byRpm: 양보 끔, the path follows the rpm alone (RPM_GONE_MS); refused: its last startAudio
        long frames,endDue;int fadeOut=-1;   // frames written since it opened (START_SILENCE, FADE_IN); frames of the fade-out left (-1 = playing); when a yield's endAudio is due (0 = none)
        int ch=1,mul=1;   // channels, and track samples per synth frame (11.025 kHz mono: 1; SynthRig: 8 at 44.1 kHz stereo)
        Ring ring;SourceTone tone;Up4 up4;long moved,still,reopened;boolean ran;int reopens;   // SRC: the static ring, its tone (SourceTone), when its position last moved (still: since when it stands, 0 = moving), whether it ever did
    }
    /** Opens route r (SRC: session) as run() always did; null when the track is refused (logged). */
    private Out open(int r,int mode,int pl,int session,int min){return open(r,mode,pl,session,min,true);}
    private Out open(int r,int mode,int pl,int session,int min,boolean log){
        Out o=new Out();
        if(r==MIX){   // its own channel needs the micom's ownership events (opened on ACT_OPEN, given up when another takes it)
            o.mix=EngineAudioRoute.prepare(context,PLACE_POSITION[pl]);
            if(o.mix!=null){o.yield=new SoundYield(mode);o.ears=MicomListener.register(o.yield,o.mix.type());if(o.ears==null){o.mix=null;o.yield=null;}}
            if(o.mix==null){r=0;android.util.Log.w("VehicleDash","Engine sound: the music mix is not usable here, route 0 instead");}}
        o.r=r;o.session=r==SRC?session:0;
        o.micom=o.mix!=null?o.mix.type():r==SRC?-1:ROUTE_MICOM[r];o.stream=o.mix!=null?EngineAudioRoute.PCM_STREAM:r==SRC?AudioManager.STREAM_MUSIC:ROUTE_STREAM[r];
        if(o.mix==null)o.yield=mode==SoundYield.OFF?null:new SoundYield(mode);
        o.blk=o.mix!=null||fast&&r!=SRC?BLOCK/2:BLOCK;if(hiRate>0){o.ch=2;o.mul=hiRate/EngineSynth.RATE*2;min=AudioTrack.getMinBufferSize(hiRate,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT);}
        if(r==SRC){o.tone=hiRate>0?null:flat?new SourceTone(EngineSynth.RATE,0,false,0,false):tone(bass);if(!ringRefused)ring(o);
            if(o.track==null)return null;}   // never a stream on the source's session (owner 12-21: it starved the BT music until only ours played): route 0 instead
        if(o.track==null){
            o.bytes=o.mix!=null?MIX_BUFFER*o.mul:Math.max(min,o.blk*2*o.mul*(fast?2:4));
            o.track=track(o.stream,o.bytes,o.session,o.mul);
            if(o.track.getState()!=AudioTrack.STATE_INITIALIZED&&o.bytes<min){   // a firmware that refuses the smaller buffer: the minimum
                o.track.release();o.bytes=min;o.track=track(o.stream,o.bytes,o.session,o.mul);}
            if(o.track.getState()!=AudioTrack.STATE_INITIALIZED){android.util.Log.w("VehicleDash","Engine sound: AudioTrack not initialised, stream "+o.stream);o.track.release();o.track=null;
                if(o.ears!=null)o.ears.unregister();return null;}}
        o.aheadMs=((o.ring!=null?ringLead:o.bytes/2/o.mul)+o.blk)*1000L/EngineSynth.RATE;   // write blocks on a full buffer (the ring: kept this full): this far ahead
        if(o.mix!=null)o.router=o.mix.router();
        else{
            if(o.yield!=null){o.ears=MicomListener.register(o.yield,o.micom);if(o.ears==null)o.yield=null;}   // no listener: as with 양보 off
            if(o.yield==null&&o.micom>=0){o.yield=new SoundYield(SoundYield.OFF);o.byRpm=true;}   // no listener here: nobody else's sound closes or mutes it
            if(o.yield!=null){o.router=o.micom>=0?newRouter(context):null;if(o.router==null)o.open=true;}}   // no path to manage (SRC too): only the gain follows the voices
        o.track.play();o.moved=SystemClock.uptimeMillis();
        if(log)android.util.Log.i("VehicleDash","Engine sound on: route "+r+" stream "+o.stream+" micom 0x"+Integer.toHexString(o.micom)+" min buffer "+min+" block "+o.blk+" buffer "+o.bytes+" B ahead "+o.aheadMs+" ms"
            +(o.mix!=null?" position "+PLACE_POSITION[pl]+" 0x207 mode "+EngineAudioRoute.mode(PLACE_POSITION[pl]):o.micom==0x41?" position 3 (firmware) 0x207 mode 3":r==SRC?" session "+session+" (source's) "+(o.ring!=null?"ring "+o.ring.pcm.length/o.ch+(o.ring.up>1?" at "+EngineSynth.RATE*o.ring.up/o.ch+" Hz":"")+(o.ch>1?" stereo":"")+" lead "+ringLead:"stream")+" tone":""));
        return o;
    }
    private static AudioTrack track(int stream,int bytes,int session,int mul){
        int ch=mul>1?AudioFormat.CHANNEL_OUT_STEREO:AudioFormat.CHANNEL_OUT_MONO,pcm=AudioFormat.ENCODING_PCM_16BIT,rate=mul>1?EngineSynth.RATE*mul/2:EngineSynth.RATE;
        return session>0?new AudioTrack(stream,rate,ch,pcm,bytes,AudioTrack.MODE_STREAM,session)
            :new AudioTrack(stream,rate,ch,pcm,bytes,AudioTrack.MODE_STREAM);
    }
    /** SRC's looping static track (RING), silent, ready to play; refused at any step: none (o.track null), route 0 instead. */
    private static void ring(Out o){
        AudioTrack t=null;int up=o.ch>1?o.mul:ring44?UP44:1,n=(o.ch>1?SYNTH_RING:RING)*up;   // n: samples, both channels'
        try{t=new AudioTrack(o.stream,EngineSynth.RATE*up/o.ch,o.ch>1?AudioFormat.CHANNEL_OUT_STEREO:AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT,n*2,AudioTrack.MODE_STATIC,o.session);
            if(t.getState()!=AudioTrack.STATE_NO_STATIC_DATA){t.release();return;}   // not the ring's (the session refused): route 0
            Ring g=new Ring(n,up,o.ch);if(o.ch>1){g.lead=Math.max(g.base(),Math.min(LEAD_MAX,ringLearned));g.w=g.lead*up;o.frames=Math.min(START_SILENCE,g.lead);}   // the silence it starts with is this long already: no late while the first blocks are made
            if(t.write(g.pcm,0,n)==n&&t.getState()==AudioTrack.STATE_INITIALIZED&&t.setLoopPoints(0,n/o.ch,-1)==AudioTrack.SUCCESS){o.track=t;o.ring=g;if(up>1&&o.ch==1)o.up4=new Up4();return;}
        }catch(RuntimeException e){android.util.Log.w("VehicleDash","Engine sound: ring",e);}
        android.util.Log.w("VehicleDash","Engine sound: ring refused, route 0 instead");
        ringRefused=true;if(t!=null)t.release();
    }
    private static double cutFor(double bass){double c=toneCut;return bass>0?Math.min(c,SourceTone.BASS_CUT_HZ):c;}
    private static int stageNow(){return loud?stage:0;}   // off: no stage at all
    private static SourceTone tone(double bass){return new SourceTone(EngineSynth.RATE,cutFor(bass),bass>0,stageNow(),loud);}
    /** The tone for the settings now: t itself while nothing changed or its own change still fades, else a new one that fades over from it. */
    private static SourceTone tone(SourceTone t,double bass){
        if(t.from!=null||t.shelf==bass>0&&t.cut==cutFor(bass)&&t.stage==stageNow()&&t.loud==loud)return t;
        SourceTone n=tone(bass);n.from=t;return n;
    }
    /** The static ring's PCM, the audio thread's alone. Never cleared: when we fall behind (a GC pause, owner 12-21 "뚝뚝 끊긴다")
     *  the track plays on into our tail (lateOld: the sound of a loop ago) instead of a hole. ponytail: a writer stuck forever would loop that 2 s (the tail's: our last bit once a loop); it only
     *  sleeps, renders and writes, and its finally stops the track. */
    static final class Ring{
        final short[] pcm;final int up,ch;int head,w;long late;boolean fresh;   // up: ring samples per synth frame (1, UP44 at 44.1 kHz, SynthRig's stereo 8); ch: channels, interleaved, every place a multiple of it
        int lead=ringLead;long calm,calmLate;   // the lead now in synth frames (leadAuto moves it), when it last moved down or a late came
        /** The click record (run() gives every ring of one run the same), and what the audio thread sets before each put. */
        Clicks clicks=new Clicks();double rpm;float[] gain;
        private final int[] blockMax=new int[CLICK_BLOCKS];private int bm;
        int stepMax,near,minAhead=Integer.MAX_VALUE;   // since the last 30 s line: the biggest step, writes with the head within a block of our end, the least ahead
        Ring(int n){this(n,1);}
        Ring(int n,int up){this(n,up,1);}
        Ring(int n,int up,int ch){pcm=new short[n];this.up=up;this.ch=ch;keep=Math.min(KEEP*up,n/4);tailN=Math.min(TAIL*up,ch>1?n*2/5:n/4);zeroed=n-keep;laid=new RingTail(EngineSynth.RATE*up,ch,keep,tailN,Math.min(HOLD*up,tailN),Math.min(SEAM*up,tailN));}
        /** The tail: laid by put unless off (drain's zeros). slope: rpm per ring frame, eased over two puts. zeroed: silence from our tail's end up to here. */
        boolean tail=true;private final int keep,tailN;private final RingTail laid;private int zeroed;private static final short[] ZERO=new short[4096];
        private void lay(int n){laid.lay(pcm,w,n,rpm);}
        /** The frames played more than KEEP ago to 0: past the tail there is silence, not the loop ago. Never into our sound (however far the head went since). */
        private void clear(){
            int L=pcm.length,to=(head-keep+L)%L,n=Math.min((to-zeroed+L)%L,L-keep-(w-head+L)%L-tailN);zeroed=to;
            for(int j=(to-n+L)%L;!lateOld&&n>0;){int m=Math.min(n,Math.min(ZERO.length,L-j));System.arraycopy(ZERO,0,pcm,j,m);j=(j+m)%L;n-=m;}
        }
        /** Where we go on after a late: from the least (RESTART past the head) on to the tail's next firing (a quarter cycle: a 4-cylinder's), at most a block more. */
        private int resume(int least,int blk){
            if(lateOld||least>=tailN||!(rpm>=TAIL_RPM))return least;
            double c=4/(120.0*EngineSynth.RATE*up),x=least,at=(rpm+laid.rpmAt(rpm,x))/2*x*c;
            int m=(int)Math.ceil(Math.ceil(at-1e-6)/c/((rpm+laid.rpmAt(rpm,x))/2)-x);return least+Math.max(0,m<=blk?m/ch*ch:0);
        }
        /** All of it to 0 while it stands: what was left of our sound (and a beep) must not come out when the output wakes. */
        void mute(){java.util.Arrays.fill(pcm,(short)0);}
        private boolean auto(){return leadAuto||ch>1;}
        private int base(){return ch>1?Math.min(ringLead,LEAD_MAX):ringLead;}
        /** Before each ahead(): a synthesizer's ring is only 1 s, so a thread away longer than that shows in the clock, not in the position. */
        void look(long now){if(ch>1&&looked>0&&now-looked>(pcm.length/up-lead-2*BLOCK)*1000L/EngineSynth.RATE)lapped=true;looked=now;}
        private long looked;private boolean lapped;
        /** The lead now: ringLead, or with leadAuto raised by lates (ahead) and down a step per calm LEAD_CALM_MS. */
        int lead(long now){
            int base=clicks.lead=base();
            if(late!=calmLate){calmLate=late;calm=now;}
            if(!auto()||lead<base)lead=base;   // off, or the owner's pick raised past it
            else if(lead>base&&now-calm>=LEAD_CALM_MS){lead=Math.max(base,lead-LEAD_STEP);calm=now;}
            return lead;
        }
        /** The click threshold now: CLICK_RATIO x the biggest step of the last CLICK_BLOCKS blocks, at least CLICK_MIN. */
        private int roll(){int r=0;for(int v:blockMax)if(v>r)r=v;return r;}
        /** The track's play position now (any count: taken mod the ring), blk in ring frames. Returns the frames written ahead
         *  of it; when it ran past our write position (we fell behind), late++ and writing starts again RESTART ahead of it. */
        int ahead(int pos,int blk){
            int n=pcm.length;pos=(pos%n+n)%n;
            head=pos;int a=(w-pos+n)%n;
            if(a>lead*up+2*blk||lapped){late++;lapped=false;
                int d=Math.abs(pcm[w]-pcm[(w-ch+n)%n]),r=roll();if(d>Math.max(CLICK_MIN,r*CLICK_RATIO))clicks.add(Clicks.OUT,d,r,rpm,1);   // the head ran from our end into what lay past it
                int gap=late==1&&w==0?blk:Math.max(blk,Math.min(RESTART,lead)*up),x=(pos+gap-w+2*n)%n,go=resume(x,blk);clicks.played((int)(go*1000L/(EngineSynth.RATE*up)),go>tailN);
                w=(w+go)%n;a=gap+go-x;fresh=true;
                if(auto())lead=Math.max(base(),Math.min(LEAD_MAX,lead*5/4));}
            if(a<blk)near++;if(a<minAhead)minAhead=a;
            return a;
        }
        /** n samples at the write position (wrapping), then the whole ring goes to the track (a static track copies from frame 0).
         *  Each step from the sample the head plays before it goes past the click threshold. */
        void put(short[] s,int n){int k=(lateOld?ringFade:Math.max(ringFade,SEAM))*up,L=pcm.length;
            int r=roll(),lim=(int)Math.max(CLICK_MIN,r*CLICK_RATIO),prev=pcm[(w-ch+L)%L],other=pcm[(w-1+L)%L],top=0,said=0;boolean seam=fresh;
            for(int i=0;i<n;i++){int v=s[i];if(fresh&&i<k)v=(pcm[w]*(k-i)+v*i)/k;   // after a late: from the old sound the track is playing into ours
                int d=Math.abs(v-prev);if(d>stepMax)stepMax=d;
                if(d<=lim){if(d>top)top=d;}else if(ch==1||said++==0)clicks.add(seam&&i<Math.max(1,k)?Clicks.IN:Clicks.OWN,d,r,rpm,gain!=null?gain[Math.min(gain.length-1,i/up)]:1);   // the synthesizers' own cracks are full of steps: one line a block
                if(ch==1)prev=v;else{prev=other;other=v;}pcm[w]=(short)v;w=w+1==L?0:w+1;}
            fresh=false;blockMax[bm]=top;bm=bm+1==blockMax.length?0:bm+1;
            if(!lateOld){if(tail)lay(n);}
            else if(k>0)for(int c=0;c<ch;c++){int last=pcm[(w-ch+c+L)%L];for(int i=c,j=(w+c)%L;i<k;i+=ch,j=(j+ch)%L)pcm[j]=(short)(last+(pcm[j]-last)*(i+1)/(k+1));}   // past our end: should we fall behind, the track glides from our last sample into the old sound instead of a step (owner 12-22 "탁, 잭 꽂는 소리"); the next put writes over it
            clear();}
    }
    /** The steps the click record caught: the audio thread adds, the log thread (run()'s "engine-sound-log") takes. One
     *  writer, one reader, fixed arrays: nothing allocated on the audio thread. Full: dropped and counted. */
    static final class Clicks{
        static final int N=64,OWN=0,IN=1,OUT=2;static final String[] KIND={"in our sound","seam in (after a late)","seam out (we fell behind)"};
        final long[] at=new long[N];final int[] step=new int[N],roll=new int[N],rpm=new int[N],gain=new int[N];final byte[] kind=new byte[N];
        volatile int put,got;int count,lost;   // count, lost: since the last 30 s line (the audio thread's)
        void add(int k,int d,int r,double rp,float g){
            int i=put;if(i-got>=N){lost++;return;}int j=i%N;
            at[j]=System.currentTimeMillis();step[j]=d;roll[j]=r;rpm[j]=(int)rp;gain[j]=Math.round(g*100);kind[j]=(byte)k;count++;put=i+1;
        }
        /** 이어 붙인 기록 (12-22): how often and how long a late ring played on past our end (the tail, or lateOld's 2 s ago)
         *  before our sound went on; past: longer than the tail, so it ended in silence. The audio thread counts, the log
         *  thread writes one line a minute at most, and one when the sound stops. */
        volatile int plays,playMs,playMax,playPast,lead=ringLead;private int seenPlays,seenMs;private long said=SystemClock.uptimeMillis();
        void played(int ms,boolean past){if(ms>playMax)playMax=ms;playMs+=ms;if(past)playPast++;plays++;}
        String playedLine(long up,boolean end,String where){
            int n=plays,ms=playMs;if(n==seenPlays||!end&&up-said<60000)return null;
            String s="Engine sound: played on "+(n-seenPlays)+" times in "+(up-said)/1000+" s"+(lateOld?" (old sound)":"")+", "+(ms-seenMs)+" ms in all, longest "+playMax+" ms, past the tail "+playPast+", since on "+n+", lead "+lead+(leadAuto?" auto":"")+", "+where;
            seenPlays=n;seenMs=ms;playMax=0;playPast=0;said=up;return s;
        }
        /** The log thread: one line per click, wall clock (owner's "탁" times and the Pi's pcmwatch lines). */
        void log(){
            while(got<put){int j=got%N;
                android.util.Log.i("VehicleDash","Engine sound: click "+new java.text.SimpleDateFormat("HH:mm:ss.SSS",java.util.Locale.US).format(new java.util.Date(at[j]))
                    +" step "+step[j]+" (last 1 s up to "+roll[j]+") rpm "+rpm[j]+" limiter gain "+gain[j]+" % "+KIND[kind[j]]);
                got++;}
        }
    }
    /** 11.025 -> 44.1 kHz for the 44.1 kHz ring: a 4-phase windowed-sinc interpolator (Blackman, 32 taps, cut at 0.9 of
     *  the input's Nyquist), each phase summed to 1 so a level stays a level. One per output, the audio thread's alone. */
    static final class Up4{
        static final int T=8;static final float[] H=new float[UP44*T];
        static{
            int n=UP44*T;double fc=.5/UP44*.9;double[] h=new double[n];
            for(int k=0;k<n;k++){double t=k-(n-1)/2.0,x=2*Math.PI*fc*t;h[k]=(t==0?1:Math.sin(x)/x)*(.42-.5*Math.cos(2*Math.PI*k/(n-1))+.08*Math.cos(4*Math.PI*k/(n-1)));}
            for(int p=0;p<UP44;p++){double sum=0;for(int j=0;j<T;j++)sum+=h[p+UP44*j];for(int j=0;j<T;j++)H[p*T+j]=(float)(h[p+UP44*j]/sum);}
        }
        private final float[] x=new float[T-1+BLOCK];   // the last T-1 inputs, then this block's
        /** n (up to BLOCK) samples of f (-1..1) into n x UP44 of out (x 32000, as the ring's pcm). Taps unrolled, float math:
         *  this head unit's Dalvik pays for loops and Math.round per sample. */
        void run(float[] f,int n,short[] out){
            final float[] h=H,b=x;System.arraycopy(f,0,b,T-1,n);
            for(int i=0,o=0;i<n;i++){int k=i+T-1;
                float x0=b[k],x1=b[k-1],x2=b[k-2],x3=b[k-3],x4=b[k-4],x5=b[k-5],x6=b[k-6],x7=b[k-7];
                for(int p=0;p<UP44*T;p+=T){
                    float y=(h[p]*x0+h[p+1]*x1+h[p+2]*x2+h[p+3]*x3+h[p+4]*x4+h[p+5]*x5+h[p+6]*x6+h[p+7]*x7)*32000f;
                    int v=(int)(y>=0?y+.5f:y-.5f);out[o++]=(short)(v>32767?32767:v<-32768?-32768:v);}
            }
            System.arraycopy(b,n,b,0,T-1);
        }
    }
    /** engine_sound_smooth below SMOOTH_TOP rpm (see smooth): one per thread, the audio thread's alone. */
    static final class Smooth{
        private double lp,w;private final double k=1-Math.exp(-2*Math.PI*SMOOTH_HZ/EngineSynth.RATE);
        /** In place over f[0..n), rpm the synth's own now; t (or null) gets its limiter's slower release. */
        void run(float[] f,int n,double rpm,double amount,SourceTone t){
            double w1=amount*Math.max(0,Math.min(1,(SMOOTH_TOP-rpm)/(SMOOTH_TOP-SMOOTH_FULL)));
            if(t!=null)t.releaseMul=1+SMOOTH_REL*w1;
            if(w1==0&&w==0)return;   // off, or at or above SMOOTH_TOP: the same bytes
            for(int i=0;i<n;i++){double x=f[i],g=w+(w1-w)*(i+1)/n;lp+=(x-lp)*k;f[i]=(float)(x+g*(lp-x));}
            w=w1;
        }
    }
    /** Closes an output. now: cut what it still holds (자동's swap: the new output is already open, so no gap and no overlap). */
    private static void close(Out o,boolean now){
        if(o==null)return;
        if(o.micom>=0)pathType=-1;
        if(o.track!=null){try{if(now){o.track.pause();o.track.flush();}o.track.stop();}catch(IllegalStateException ignored){/* never started */}o.track.release();}
        if(o.ears!=null)o.ears.unregister();
        if(o.router!=null&&(o.endDue>0||o.yield==null||o.open&&!o.yield.skipEnd(SystemClock.uptimeMillis()))){if(o.mix!=null)o.mix.close();else endMicom(o.router,o.micom);}
    }
    /** The track's place in the ring's samples (its position counts frames and wraps past 2^31). */
    private static int place(Out o){int n=o.ring.pcm.length/o.ch;return ((o.track.getPlaybackHeadPosition()%n+n)%n)*o.ch;}
    /** After the fade-out: zeros until the faded sound has left the track, so the stop that follows lands on silence. */
    private static void drain(Out o){
        int blk=o.blk;
        if(o.ring!=null){
            o.ring.tail=false;   // zeros nearly all round: a tail past them would lie on what the head still plays
            int n=o.ring.pcm.length,up=o.ring.up,a=o.ring.ahead(place(o),blk*up);
            o.ring.put(new short[n],Math.max(0,n-a-blk*up));   // all the head reaches after our fade, up to just behind it: 0
            o.track.write(o.ring.pcm,0,n);
            SystemClock.sleep((a+blk*up)*1000L/(EngineSynth.RATE*up)+20);}
        else{blk*=o.mul;short[] z=new short[blk];
            for(int n=o.bytes/2;n>0;n-=blk)if(o.track.write(z,0,Math.min(blk,n))<0)break;}   // a buffer of zeros: the write waits until the fade has played
    }
    /** A yield's endAudio, once the faded sound has left the track. */
    private static void endNow(Out o,long up){
        o.endDue=0;if(o.micom>=0)pathType=-1;o.yield.ownEndCalled(up);if(o.mix!=null)o.mix.close();else endMicom(o.router,o.micom);
    }
    /** 자동: the source's micom mode now (sourceSession gives its session; 0 = route 0) and one log line when it changed. */
    private static int auto(Object modes,int was){
        int m=-1;
        if(modes!=null)try{m=((com.hkmc.media.MicomAudioManager)modes).getAudioMode();}catch(LinkageError|RuntimeException e){m=-1;}
        int ses=sourceSession(m);
        if(m!=was)android.util.Log.i("VehicleDash","Engine sound source: mode "+m+" ("+sourceName(m)+") session "+ses+" -> "+(ses>0?"route "+SRC+" (source's session)":"route 0 (front)"));
        return m;
    }

    public void run(){
        // Default, not THREAD_PRIORITY_AUDIO: on this head unit the audio band (-16) preempted the cluster's own
        // drawing and the whole UI stuttered. The stream buffer below is large enough to ride out the lower priority.
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DEFAULT);
        int r=route,mode=yieldMode,pl=place==PLACE_AUTO?PLACE_AUTO:Math.max(0,Math.min(PLACE_POSITION.length-1,place));
        boolean follow=r==0&&pl==PLACE_AUTO;SourceWatch source=null;int sourceRead=0;
        if(r==0&&pl!=PLACE_FRONT&&!follow)r=MIX;   // 전체 · 뒤: our own channel with the speaker position
        Out o=null,probe=null;int probeMode=0;SynthRig rig=null;int tid=android.os.Process.myTid();CpuWatch cpu=new CpuWatch("/proc/self/task/"+tid+"/schedstat","/proc/stat");
        synthShed=cpu.shed=SystemClock.elapsedRealtime()<BOOT_MS;   // the head unit is still starting: light until a calm minute
        EngineSynth.playing.incrementAndGet();
        try{
            int family=synth[SynthSet.KIND.at];hiRate=family==SynthSet.OLD?0:synthRateNow();
            if(hiRate>0){rig=SynthRig.open(family,hiRate,unit(r,hiRate));if(rig==null)hiRate=0;
                else android.util.Log.i("VehicleDash","Engine synth: "+(family==SynthSet.A?"a":"b")+" at "+hiRate+" Hz"+(SynthRig.neon()?" neon":""));}
            RecordedEngine recorded=null;int chosen=rig!=null?-1:rec;
            if(chosen>=0){recorded=EngineSamplePack.open(EngineSamplePack.folder(context.getFilesDir()),chosen);   // every PCM by its SHA-256
                android.util.Log.i("VehicleDash","Engine recording: "+RecordedEngine.NAMES[chosen]);}
            LoopEngine loops=null;
            if(chosen==LOOPS){
                if(loopsPack==null){long t0=SystemClock.uptimeMillis();final android.content.res.AssetManager am=context.getAssets();
                    loopsPack=LoopEngine.open(new EngineSamplePack.Files(){public java.io.InputStream open(String name)throws java.io.IOException{return am.open(LoopEngine.ASSETS+"/"+name);}});   // every PCM by its SHA-256
                    android.util.Log.i("VehicleDash","Engine loops: "+LoopEngine.ID+" read in "+(SystemClock.uptimeMillis()-t0)+" ms");}
                loops=new LoopEngine(loopsPack);}
            if(chosen==MYCAR){
                java.io.File dir=myCarDir();long stamp=new java.io.File(dir,"bank.properties").lastModified();
                try{if(myCarPack==null||stamp!=myCarStamp){long t0=SystemClock.uptimeMillis();myCarPack=LoopEngine.open(EngineSamplePack.in(dir));myCarStamp=stamp;   // a new copy is read again
                        android.util.Log.i("VehicleDash","Engine loops: mycar read in "+(SystemClock.uptimeMillis()-t0)+" ms");}
                    loops=new LoopEngine(myCarPack);}
                catch(java.io.IOException|RuntimeException e){android.util.Log.w("VehicleDash","Engine loops: mycar not read, the synth plays: "+e);}}
            ExhaustEngine calm=null;flat=chosen==CALM;
            if(chosen==CALM){
                if(calmPack==null){long t0=SystemClock.uptimeMillis();final android.content.res.AssetManager am=context.getAssets();
                    calmPack=ExhaustEngine.open(new EngineSamplePack.Files(){public java.io.InputStream open(String name)throws java.io.IOException{return am.open(ExhaustEngine.ASSETS+"/"+name);}});
                    android.util.Log.i("VehicleDash","Engine loops: "+ExhaustEngine.ID+" read in "+(SystemClock.uptimeMillis()-t0)+" ms");}
                calm=new ExhaustEngine(calmPack);}
            PedalTone pedalTone=calm!=null?new PedalTone():null;
            if(rig!=null)android.os.Process.setThreadPriority(SYNTH_NICE);
            int min=AudioTrack.getMinBufferSize(EngineSynth.RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
            int ses=0;
            if(follow){final Object modes=newRouter(context);final int first=auto(modes,-2);ses=sourceSession(first);if(ses>0)r=SRC;   // the first answer is waited for (nothing plays yet), the next come from a thread of their own
                source=new SourceWatch(new SourceWatch.Source(){private int was=first;public int mode(){return was=auto(modes,was);}},Thread.currentThread(),SOURCE_POLL_MS,first).start();}
            o=open(r,mode,pl,ses,min);
            if(o==null&&r==SRC)o=open(0,mode,pl,0,min);   // the source's session refused: 앞
            if(o==null)return;
            final Clicks clicks=new Clicks();if(o.ring!=null)o.ring.clicks=clicks;
            final Thread me=Thread.currentThread();   // the click record's lines, off the audio thread (owner 12-22: written down, logged by another)
            final String where=data==null?":sound":"in the app";
            Thread clog=new Thread(new Runnable(){public void run(){try{while(me.isAlive()){me.join(2000);clicks.log();String s=clicks.playedLine(SystemClock.uptimeMillis(),!me.isAlive(),where);if(s!=null)android.util.Log.i("VehicleDash",s);}}catch(InterruptedException e){/* ends */}}},"engine-sound-log");
            clog.setDaemon(true);clog.start();
            EngineSynth.Voice playing=voice;EngineSynth synth=new EngineSynth(EngineSynth.RATE,playing);synth.loops=loops;float[] f=new float[BLOCK];short[] pcm=new short[BLOCK],pcm4=new short[BLOCK*UP44];int flames=0;
            Val rpm=new Val(),pedal=new Val(),boost=new Val(),selector=new Val(),gear=new Val(),speed=new Val(),brake=new Val(),park=new Val();LaunchWatch watch=new LaunchWatch();UserLaunch launching=new UserLaunch();Smooth smoothing=new Smooth();
            RevPreview rev=new RevPreview();boolean revOn=false;double revAt=0;
            long cost=0,ringCost=0,lateLogged=0;int made=0;   // the synth's own CPU time (this thread's, not the wait behind the drawing), logged every 30 s of sound: the head unit's figure, which a PC cannot give
            short[] hi=null,hiBeep=null;Up4 beepUp=null;long slow=0;int slowMade=0;   // the rig's: a block of the output, the beep at its rate, its CPU for SLOW_CPU
            long rpmAt=Long.MIN_VALUE/2;   // the last block with an rpm, 0 too
            int swapR=-1,swapS=0;   // 자동's next output, once this one faded out (-1 = none)
            while(true){
                boolean stop=thread!=Thread.currentThread();
                if((stop||swapR>=0)&&o.fadeOut<0)o.fadeOut=FADE_OUT;   // stopping or swapping: down to 0 first
                if(stands&&o.fadeOut>0&&o.ring!=null&&place(o)==o.ring.head)o.fadeOut=0;   // the output stands: nothing to fade, and the ring would never take the fade
                if(o.fadeOut==0){
                    if(!stands)drain(o);
                    if(stop||swapR<0)break;
                    close(o,false);stands=false;
                    if(rig!=null&&hiRate!=synthRateNow()){rig.close();hiRate=synthRateNow();rig=SynthRig.open(family,hiRate,unit(r,hiRate));flames=0;if(rig==null)break;}   // too slow at 44.1 kHz, or the hidden rate changed
                    Out n=open(swapR,mode,pl,swapS,min);if(n==null&&swapR==SRC)n=open(0,mode,pl,0,min);
                    swapR=-1;if(n==null)break;o=n;if(o.ring!=null)o.ring.clicks=clicks;if(rig!=null)hi=null;continue;}   // the new one starts with its silence and fade-in
                if(source!=null&&swapR<0&&o.fadeOut<0&&source.reads!=sourceRead){   // 자동, once a reading: the source changed: this output fades out, then the new one opens
                    sourceRead=source.reads;
                    if(probe!=null){long up=SystemClock.uptimeMillis();
                        if(source.mode!=probeMode||place(probe)!=probe.ring.head){close(probe,false);probe=null;}   // another source, or the output woke: its ring again
                        else if(up-probe.moved>=PROBE_MS){Out n=open(SRC,mode,pl,probe.session,min,false);close(probe,false);probe=n;if(n!=null&&n.ring==null){close(n,false);probe=null;}}}
                    int ses2=ringRefused||probe!=null?0:sourceSession(source.mode),want=ses2>0?SRC:0;
                    if(want!=o.r||ses2!=o.session){swapR=want;swapS=ses2;}}
                if(rig!=null&&swapR<0&&o.fadeOut<0&&hiRate!=synthRateNow()){swapR=o.r;swapS=o.session;}
                if(rig==null&&o.ring!=null&&swapR<0&&o.fadeOut<0&&o.ring.up!=(ring44?UP44:1)){swapR=o.r;swapS=o.session;}   // engine_sound_ring44 changed: the same output at the other rate, over a fade
                onMusic=o.r==SRC;final int blk=o.blk;if(o.ring==null)stands=false;
                if(o.ring!=null){   // the ring: render only when its lead is short, else wait for the track to play some
                    int pos=place(o),up4=o.ring.up;long up=SystemClock.uptimeMillis();
                    stands=pos==o.ring.head&&up-o.moved>STANDS_MS;if(stands)pass(o);
                    if(pos!=o.ring.head){if(o.still>0){android.util.Log.i("VehicleDash","Engine sound: the ring moves again after "+(up-o.still)+" ms"+(o.reopens>0?" (new track "+o.reopens+")":""));o.still=0;}o.moved=up;o.ran=true;}
                    else if(!o.ran&&up-o.moved>RING_STILL_MS){android.util.Log.w("VehicleDash","Engine sound: the ring never moved, route 0 instead");   // once it ran, a stop is the output's (the music paused): wait
                        Out n=open(0,mode,pl,0,min);if(n!=null){close(probe,false);probe=o;probeMode=source!=null?source.mode:0;o=n;stands=false;}else o.moved=up;continue;}
                    else if(o.ran&&o.still==0&&up-o.moved>RING_STILL_MS){o.still=o.moved;android.util.Log.w("VehicleDash","Engine sound: the ring stopped (the output's), waiting");
                        pass(o);o.ring.mute();o.track.write(o.ring.pcm,0,o.ring.pcm.length);o.frames=0;}   // each stop and its end, with the time: the output's own stop/start is a candidate for the click (12-22, tcc893x kernel stops without a mute)
                    else if(o.still>0&&up-Math.max(o.still,o.reopened)>=STILL_REOPEN_MS){   // still standing: maybe a track the output left behind, a new one (STILL_REOPEN_MS)
                        Out n=open(o.r,mode,pl,o.session,min,false);
                        if(n!=null&&n.ring!=null){n.ran=true;n.still=o.still;n.moved=o.moved;n.reopened=up;n.reopens=o.reopens+1;n.ring.clicks=clicks;Out old=o;o=n;close(old,false);
                            if(n.reopens==1)android.util.Log.w("VehicleDash","Engine sound: the ring still stands after "+(up-n.still)+" ms, a new track (again every "+STILL_REOPEN_MS+" ms while it stands)");}
                        else{if(n!=null)close(n,false);o.reopened=up;}
                        continue;}
                    long l0=o.ring.late;o.ring.look(up);int ahead=o.ring.ahead(pos,blk*up4),lead=o.ring.lead(up);if(o.ch>1)ringLearned=lead;o.aheadMs=(lead+blk)*1000L/EngineSynth.RATE;
                    if(o.ring.late!=l0&&up-lateLogged>=1000){lateLogged=up;android.util.Log.i("VehicleDash","Engine sound: ring late "+o.ring.late+" fade "+ringFade+" lead "+lead+(leadAuto?" auto":"")+cpu.since(up));}
                    if(ahead>=lead*up4){try{Thread.sleep((ahead-lead*up4)*1000L/(EngineSynth.RATE*up4)+5);}catch(InterruptedException e){Thread.currentThread().interrupt();}continue;}}
                if(o.ring!=null)cpu.begin(SystemClock.uptimeMillis());
                long now=SystemClock.elapsedRealtime();EngineSynth.voiced=volume>0&&calm==null;
                src.sample(0,now,rpm);src.sample(9,now,pedal);src.sample(Telemetry.BOOST,now,boost);src.sample(Telemetry.GEAR_SELECTOR,now,selector);src.sample(8,now,gear);
                boolean reverse=selector.valid&&(int)selector.value==1||gear.valid&&(int)gear.value==14;   // DCT lever R, or 6MT reverse
                boolean live=rpm.valid&&rpm.ageMs<=1000&&!reverse;if(rpm.valid)rpmAt=now;
                src.sample(7,now,speed);
                VehicleProfile prof=src.profile();
                // 미리듣기: only standing still on the car's own speed; moving, or switched off and the virtual engine back at
                // idle, hands straight back to the real values.
                boolean still=RevPreview.still(speed.valid,speed.ageMs,speed.value);
                if(!still)RevPreview.held=false;
                boolean revHeld=RevPreview.held&&volume>0;
                final boolean own=playing.user>0,cam=playing.user==UserSynth.CAMV;   // a 사용자 기여 engine: its values and its preview as it was made with them
                if(revHeld&&!revOn){rev.reset();rev.rpm=live&&!cam?Math.max(RevPreview.IDLE,rpm.value):RevPreview.IDLE;revOn=true;revAt=0;}
                if(revOn){double sec=blk/(double)EngineSynth.RATE;revAt+=sec*1000;if(cam)rev.stepCam(sec,revHeld);else rev.step(sec,revHeld&&rev.foot(sec),own?UserSynth.maxRpm():prof.redline);if(!still||!revHeld&&rev.gear==1&&rev.rpm<RevPreview.IDLE+150)revOn=false;}
                revActive=revOn;synth.demo=revOn;
                long at=revOn?(long)revAt:now-rpm.ageMs,age=revOn?0:rpm.ageMs;   // when the rpm came (RpmProjection); 미리듣기 makes one a block, on the sound's own clock
                float vol=volume*(float)SoundYield.speedBoost(boostLevel,speed.valid?speed.value:Double.NaN);
                long t0=android.os.Debug.threadCpuTimeNanos();
                double bs=bass;synth.bass=bs;if(o.tone!=null&&!flat)o.tone=tone(o.tone,bs);
                synth.limiterVol=limiterVol;synth.crackVol=crackVol;synth.bubbleVol=bubbleVol;synth.popLen=popLen;synth.redline=prof.redline;
                if(own){boolean ready=false;
                    if(launch&&EngineSynth.launches(playing.user)){src.sample(Telemetry.BRAKE_SWITCH,now,brake);src.sample(Telemetry.PARK_BRAKE,now,park);
                        ready=!revOn&&!revHeld&&live&&launchReady(prof,speed,park,selector,brake);}
                    boolean foot=ready&&brake.value>0,on=watch.step(now,ready,foot);synth.launch(launching.step(on,ready&&!foot,pedal.valid&&pedal.ageMs<=1000?pedal.value/100.0:0));}
                if(revOn)synth.set(rev.rpm,rev.pedal,rev.boost,rev.gear,true,Math.max(0,(rev.rpm-RevPreview.IDLE)*.010),at,age);   // the speed: made up, for the gear whine to be heard
                else if(own){boolean dct=prof.trans==VehicleProfile.Trans.DCT;int gr=gear.valid&&(cam||gear.ageMs<=1000)?(int)gear.value:-1,sel=selector.valid&&selector.ageMs<=1000?(int)selector.value:-1;
                    if(EngineSynth.launches(playing.user)&&dct&&sel!=3&&sel!=4)gr=0;   // in N, P, R a DCT's number is the gear it holds ready, not one it drives in
                    synth.set(live?rpm.value:Double.NaN,pedal.valid&&(cam||pedal.ageMs<=1000)?pedal.value/100.0:cam?0:Double.NaN,
                        boost.valid&&(playing.user!=UserSynth.V8||boost.ageMs<=1000)?boost.value:0,gr,dct,speed.valid&&speed.ageMs<=1000?speed.value:Double.NaN);}
                else{boolean dct=prof.trans==VehicleProfile.Trans.DCT;
                    synth.set(live?rpm.value:Double.NaN,pedal.valid?pedal.value/100.0:0,boost.valid?boost.value:0,gear.valid?(int)gear.value:-1,dct,Double.NaN,at,age);}
                if(rig!=null){/* below, once the voices' yield is known */}
                else if(calm!=null){
                    calm.lead=lead;calm.volume=vol*(o.tone!=null&&!loud?CALM_QUIET:1);   // 음악 중 크게: the music's output only, as for the others
                    pedalTone.to=SynthSet.PEDAL_BY[this.synth[SynthSet.PEDAL.at]];   // 페달 반응
                    calm.set(revOn?rev.rpm:live?rpm.value:Double.NaN,pedalTone.ahead(revOn?rev.pedal:pedal.valid?pedal.value/100.0:0,at,age),revOn?rev.gear:gear.valid?(int)gear.value:-1,at,age);
                    calm.render(f,0,blk);pedalTone.run(f,blk,calm.rpmNow(),calm.loadNow(),revOn?rev.boost:boost.valid?boost.value:0);}
                else if(recorded!=null)recorded.render(f,0,blk,revOn?rev.rpm:live?rpm.value:Double.NaN,revOn?rev.pedal:pedal.valid?pedal.value/100.0:0,vol);   // pitch = the real rpm
                else{
                    EngineSynth.Voice next=voice;boolean leave=next.user!=playing.user;   // to or from a 사용자 기여 engine: this one ends within the block, the next starts from silence
                    if(next!=playing&&!leave){playing=next;synth.use(playing);}
                    synth.popRate=popRate;synth.turboVol=turboVol;synth.bovVol=bovVol;synth.lead=lead;synth.engineVol=engineMix;
                    synth.render(f,0,blk,vol);
                    if(leave){for(int i=0;i<blk;i++)f[i]*=1-(i+1)/(float)blk;playing=next;synth.use(playing);watch=new LaunchWatch();launching=new UserLaunch();revOn=false;}}
                double sm=calm!=null||rig!=null||synth.finished()?0:smooth;if(sm>0||smoothing.w!=0||o.tone!=null&&o.tone.releaseMul!=1)smoothing.run(f,blk,synth.rpmForTest(),sm,o.tone);   // 공회전 부드럽게: below 1000 rpm only
                cost+=android.os.Debug.threadCpuTimeNanos()-t0;
                double y0=1,y1=1;int micom=o.micom;SoundYield yield=o.yield;Object router=o.router;EngineAudioRoute mix=o.mix;
                if(yield!=null){   // the path follows the head unit's voices (SoundYield): open, closed, taken back
                    long up=SystemClock.uptimeMillis();
                    if(router!=null){int act=yield.tick(up,(o.byRpm?now-rpmAt<=RPM_GONE_MS||revOn:(live||revOn)&&volume>0)||beep.get()!=null,o.lastGain);
                        if(act==SoundYield.ACT_OPEN||act==SoundYield.ACT_REGRAB){if(o.endDue>0)endNow(o,up);yield.ownStartCalled(up);boolean ok=mix!=null?mix.start():micomStart(router,micom);
                            if(act==SoundYield.ACT_OPEN)yield.openResult(ok,up);else yield.regrabResult(ok,up);o.open=ok;o.refused=!ok;if(ok)pathType=micom;
                            android.util.Log.i("VehicleDash","Engine sound: "+(act==SoundYield.ACT_OPEN?"open":"regrab")+" "+ok);}
                        else if(act==SoundYield.ACT_CLOSE){
                            if(o.open&&!yield.skipEnd(up))o.endDue=up+o.aheadMs+blk*1000L/EngineSynth.RATE;else pathType=-1;   // endAudio once the faded sound has left the track (the gain reached 0 only in what we write)
                            if(o.open)android.util.Log.i("VehicleDash","Engine sound: closed, "+(o.byRpm?"no rpm":"voices "+yield.activeSources(up)));
                            o.open=false;}
                        if(o.endDue>0&&up>=o.endDue)endNow(o,up);}
                    double g=o.open?yield.gain(up):0,g0=o.lastGain;o.lastGain=g;y0=g0;y1=g;   // closed: silent, so nothing leaks into a voice's channel
                    if(g<1||g0<1)for(int i=0;i<blk;i++)f[i]*=(float)(g0+(g-g0)*(i+1)/blk);   // ramp across the block: no zipper
                }
                if((made+=blk)>=30*EngineSynth.RATE){android.util.Log.i("VehicleDash","Engine sound: "+cost/1000000*EngineSynth.RATE/made+" ms of CPU per s of sound, rpm "+(rpm.valid?(int)rpm.value:-1)+", "+(rig!=null?"synth "+(family==SynthSet.A?"a ":"b ")+this.synth[SynthSet.engine(family).at]+" "+hiRate+" Hz":calm!=null?"calm":loops!=null?"loops":recorded!=null?"recording":"synth")+(o.ring!=null?", ring write "+ringCost/1000000*EngineSynth.RATE/made+" ms"+(lateOld?" old":"")+", ring late "+o.ring.late+" lead "+o.ring.lead+(leadAuto?" auto":"")+(o.ring.up>1?" 44.1k":"")+" near "+o.ring.near+" min ahead "+(o.ring.minAhead==Integer.MAX_VALUE?-1:o.ring.minAhead)+", steps max "+o.ring.stepMax+" clicks "+clicks.count+(clicks.lost>0?" lost "+clicks.lost:""):"")+(o.tone!=null?", "+o.tone.stats():"")+(sm>0?", smooth "+Math.round(sm*100):""));cost=ringCost=0;made=0;
                                        if(o.ring!=null){o.ring.near=0;o.ring.minAhead=Integer.MAX_VALUE;o.ring.stepMax=0;}clicks.count=0;clicks.lost=0;}
                int fl=rig!=null?rig.pops:synth.flames;if(fl!=flames){flames=fl;if(volume>0)EngineSynth.flameAt=now+o.aheadMs;}
                Beep bm=beep.get();   // with 양보 on, a beep waits for the path (opened for it on the next block) and is dropped while a voice speaks
                if(bm!=null&&bm.cut){Beep e=bm.end(blk);bm=beep.compareAndSet(bm,e)?e:beep.get();}
                if(o.frames<START_SILENCE+FADE_IN)bm=null;   // after the start's silence and fade-in, so it is heard whole
                if(bm!=null&&yield!=null&&!o.open){if(yield.yielding(SystemClock.uptimeMillis())||o.byRpm&&o.refused)beep.compareAndSet(bm,null);bm=null;}
                if(rig!=null){
                    if(hi==null){hi=new short[o.blk*o.mul];hiBeep=new short[BLOCK*UP44];beepUp=new Up4();}
                    boolean beeping=bm!=null;
                    if(beeping){int bp=bm.pos;short[] bq=bm.pcm;for(int i=0;i<blk;i++,bp++)f[i]=bp<bq.length?bq[bp]/32000f:0;
                        beepUp.run(f,blk,hiBeep);if(hiRate<44100)for(int i=0;i<blk*2;i++)hiBeep[i]=hiBeep[i*2];
                        bm.pos=bp;if(bp>=bq.length)beep.compareAndSet(bm,null);}
                    long t1=android.os.Debug.threadCpuTimeNanos();double[] in=rig.in;
                    in[SynthRig.RPM]=revOn?rev.rpm:live?rpm.value:Double.NaN;in[SynthRig.PEDAL]=revOn?rev.pedal:pedal.valid?pedal.value/100.0:0;in[SynthRig.BOOST]=revOn?rev.boost:boost.valid?boost.value:Double.NaN;
                    in[SynthRig.SPEED]=!revOn&&speed.valid?speed.value:0;in[SynthRig.REDLINE]=prof.redline;in[SynthRig.LEAD]=lead;in[SynthRig.GEAR]=revOn?rev.gear:gear.valid?(int)gear.value:-1;
                    in[SynthRig.DCT]=revOn||prof.trans==VehicleProfile.Trans.DCT||prof.trans==VehicleProfile.Trans.AT?1:0;   // an automatic's gear number is the car's own too: 변속음 waits for the fall after it (a manual's is worked out, late)
                    in[SynthRig.AT]=at;in[SynthRig.AGE]=age/1000.0;
                    in[SynthRig.VOLUME]=vol;in[SynthRig.Y0]=y0;in[SynthRig.Y1]=y1;
                    in[SynthRig.CUT]=SynthSet.BASS_HZ[this.synth[SynthSet.BASS.at]];in[SynthRig.TONE]=o.r==SRC?1:0;
                    in[SynthRig.G0]=edge(o,0);in[SynthRig.G1]=edge(o,blk);if(o.fadeOut>=0)o.fadeOut=Math.max(0,o.fadeOut-blk);o.frames+=blk;
                    rig.set(this.synth,SystemClock.uptimeMillis());
                    if(!rig.render(beeping?hiBeep:null,beeping?bm.gain:0,hi,blk*o.mul/2)){android.util.Log.i("VehicleDash","Engine synth: nothing made");break;}
                    long t2=android.os.Debug.threadCpuTimeNanos();cost+=t2-t1;slow+=t2-t1;slowMade+=blk;
                    if(slowMade>=SLOW_S*EngineSynth.RATE){double part=slow*1e-9*EngineSynth.RATE/slowMade;slow=0;slowMade=0;   // the drawing and the car's data share this CPU: they come first
                        if(part>SLOW_CPU&&!synthSlow&&hiRate>=44100){synthSlow=true;android.util.Log.w("VehicleDash","Engine synth: "+Math.round(part*100)+" % of a core at 44.1 kHz, down to 22.05");}
                        if(cpu.load()){synthShed=cpu.shed;android.util.Log.i("VehicleDash","Engine synth: the head unit "+(cpu.shed?"is out of CPU, 22.05 kHz":"has room again, "+synthRateNow()+" Hz"));}}
                    int w;
                    if(o.ring!=null){o.ring.rpm=rig.rpmNow();o.ring.gain=null;cpu.made(SystemClock.uptimeMillis());long r0=android.os.Debug.threadCpuTimeNanos();o.ring.put(hi,blk*o.mul);cpu.put(SystemClock.uptimeMillis());ringCost+=android.os.Debug.threadCpuTimeNanos()-r0;w=o.track.write(o.ring.pcm,0,o.ring.pcm.length);cpu.mark(SystemClock.uptimeMillis());
                        if(w>=0&&w!=o.ring.pcm.length){android.util.Log.w("VehicleDash","Engine sound: ring write "+w+", route 0 instead");
                            ringRefused=true;Out n=open(0,mode,pl,0,min);if(n!=null){Out old=o;o=n;hi=null;close(old,true);}continue;}}
                    else w=o.track.write(hi,0,blk*o.mul);
                    if(w<0){android.util.Log.w("VehicleDash","Engine sound: AudioTrack.write "+w+", stopping");break;}
                    continue;}
                if(bm!=null){int bp=bm.pos;float bg=bm.gain;short[] bq=bm.pcm;
                    for(int i=0;i<blk&&bp<bq.length;i++,bp++){f[i]=ShiftGuide.Beep.soft(f[i]+(bq[bp]/32000f)*bg);}
                    bm.pos=bp;if(bp>=bq.length)beep.compareAndSet(bm,null);}
                boolean toned=o.tone!=null&&!(synth.finished()&&calm==null&&recorded==null);   // a 사용자 기여 engine is finished as it is: no drive, cut, make-up or ceiling
                if(toned)o.tone.process(f,0,blk);
                if(o.frames<START_SILENCE+FADE_IN||o.fadeOut>=0){   // START_SILENCE_MS: zeros, then up from 0; a stop: down to 0
                    for(int i=0;i<blk;i++){long m=o.frames+i;float g=m<START_SILENCE?0:Math.min(1,(m-START_SILENCE)/(float)FADE_IN);
                        if(o.fadeOut>=0)g*=Math.max(0,o.fadeOut-i)/(float)FADE_OUT;
                        f[i]*=g;}
                    if(o.fadeOut>=0)o.fadeOut=Math.max(0,o.fadeOut-blk);}
                o.frames+=blk;
                for(int i=0;i<blk;i++)pcm[i]=(short)Math.round(f[i]*32000);
                // MODE_STREAM write blocks on a full buffer and paces the loop; a negative return is an error, not
                // back-pressure, so stop rather than spin the CPU rewriting a dead track.
                int w;
                if(o.ring!=null){int len=o.ring.pcm.length;cpu.made(SystemClock.uptimeMillis());o.ring.rpm=calm!=null?calm.rpmNow():recorded==null?synth.heardRpm():revOn?rev.rpm:live?rpm.value:0;long r0=android.os.Debug.threadCpuTimeNanos();o.ring.gain=toned?o.tone.gain:null;
                    if(o.up4!=null){o.up4.run(f,blk,pcm4);o.ring.put(pcm4,blk*o.ring.up);}else o.ring.put(pcm,blk);
                    ringCost+=android.os.Debug.threadCpuTimeNanos()-r0;
                    cpu.put(SystemClock.uptimeMillis());w=o.track.write(o.ring.pcm,0,len);cpu.mark(SystemClock.uptimeMillis());
                    if(w>=0&&w!=len){android.util.Log.w("VehicleDash","Engine sound: ring write "+w+", route 0 instead");   // a firmware that takes no write while it plays
                        ringRefused=true;Out n=open(0,mode,pl,0,min);if(n!=null){Out old=o;o=n;close(old,true);continue;}}}
                else w=o.track.write(pcm,0,blk);
                if(w<0){android.util.Log.w("VehicleDash","Engine sound: AudioTrack.write "+w+", stopping");break;}
            }
        }catch(RuntimeException|java.io.IOException e){android.util.Log.e("VehicleDash","Engine sound stopped",e);}
        finally{
            EngineSynth.playing.decrementAndGet();EngineSynth.voiced=false;pathType=-1;onMusic=false;stands=false;close(probe,false);cpu.close();synthShed=false;if(rig!=null)rig.close();
            if(thread==Thread.currentThread()){diedAt=SystemClock.uptimeMillis();dead=true;android.util.Log.w("VehicleDash","Engine sound: the thread ended by itself, again in "+RETRY_MS+" ms");}
            close(o,false);pathType=-1;
        }
    }

    /** One reverb block of the rig, in frames at rate: what one round writes (o.blk). */
    private static int unit(int r,int rate){return (fast||r==MIX?BLOCK/2:BLOCK)*rate/EngineSynth.RATE;}
    /** The output's own gain i synth frames into the next block: START_SILENCE, FADE_IN, a stop's FADE_OUT. */
    private static double edge(Out o,int i){long m=o.frames+i;double g=m<START_SILENCE?0:Math.min(1,(m-START_SILENCE)/(double)FADE_IN);return o.fadeOut>=0?g*Math.max(0,o.fadeOut-i)/FADE_OUT:g;}
    /** MicomAudioManager lives in the head unit's automotive library; anywhere else this logs and plays unrouted. */
    static Object newRouter(Context context){
        try{return new com.hkmc.media.MicomAudioManager(context);}
        catch(LinkageError|RuntimeException e){android.util.Log.w("VehicleDash","Engine sound: no micom audio router",e);return null;}
    }
    static boolean micomStart(Object router,int type){
        try{boolean ok=((com.hkmc.media.MicomAudioManager)router).startAudio(type);
            android.util.Log.i("VehicleDash","Engine sound: micom startAudio(0x"+Integer.toHexString(type)+") = "+ok);return ok;}
        catch(LinkageError|RuntimeException e){android.util.Log.w("VehicleDash","Engine sound: startAudio failed",e);return false;}
    }

    /**
     * IMicomAudioStateChangeListener by hand (raw binder to com.hkmc.micom.audiosetup, registerListener 3 /
     * unregisterListener 4, V141): the head unit's voices start and end, and AudioStart / AudioEnd per stream type,
     * fed to SoundYield. Every event is logged ("Engine sound: micom ...") so a drive shows what this firmware
     * really sends. Calls arrive oneway on binder threads.
     */
    static final class MicomListener extends android.os.Binder {
        private static final String SVC="com.hkmc.micom.audiosetup",DESC="com.hkmc.media.IMicomAudioService",LDESC="com.hkmc.media.IMicomAudioStateChangeListener";
        private final SoundYield yield;private final int ownType;private android.os.IBinder svc;
        private MicomListener(SoundYield y,int own){yield=y;ownType=own;attachInterface(null,LDESC);}
        /** null when the service is missing (not this head unit) or refuses: the sound then plays as with 양보 off */
        static MicomListener register(SoundYield y,int ownType){
            MicomListener l=new MicomListener(y,ownType);
            try{l.svc=(android.os.IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,SVC);
                if(l.svc==null||!l.call(3))return null;
                android.util.Log.i("VehicleDash","Engine sound: micom listener registered, own type 0x"+Integer.toHexString(ownType));return l;}
            catch(Exception|LinkageError e){android.util.Log.w("VehicleDash","Engine sound: no micom listener",e);return null;}
        }
        void unregister(){call(4);}
        private boolean call(int code){
            android.os.Parcel d=android.os.Parcel.obtain(),r=android.os.Parcel.obtain();
            try{d.writeInterfaceToken(DESC);d.writeStrongBinder(this);svc.transact(code,d,r,0);r.readException();return true;}
            catch(Exception e){android.util.Log.w("VehicleDash","Engine sound: micom listener call "+code,e);return false;}
            finally{d.recycle();r.recycle();}
        }
        @Override protected boolean onTransact(int code,android.os.Parcel data,android.os.Parcel reply,int flags){
            if(code==INTERFACE_TRANSACTION){if(reply!=null)reply.writeString(LDESC);return true;}
            try{data.enforceInterface(LDESC);}catch(RuntimeException e){return false;}
            long now=SystemClock.uptimeMillis();String what;
            try{
                String src=SoundYield.source(code);
                if(src!=null){boolean start=SoundYield.isStart(code);yield.source(src,start,now);what=(start?"start ":"end ")+src;}
                else if(code==SoundYield.CB_AUDIO_START||code==SoundYield.CB_AUDIO_END){
                    int t=data.readInt();boolean start=code==SoundYield.CB_AUDIO_START;String ev=(start?"AudioStart 0x":"AudioEnd 0x")+Integer.toHexString(t);
                    if(t==ownType){int who=yield.ownType(start,now);what=ev+" own "+(who==SoundYield.OURS?"ours":who==SoundYield.RESTORE?"restore":"foreign");}
                    else if(SoundYield.yieldsFor(t)){yield.source("a"+t,start,now);what=ev;}
                    else what=ev+" ignored";}
                else what="cb 0x"+Integer.toHexString(code);
            }catch(RuntimeException e){what="cb 0x"+Integer.toHexString(code)+" "+e;}
            android.util.Log.i("VehicleDash","Engine sound: micom "+what+" gain "+Math.round(yield.gain(now)*100)+"%");
            return true;
        }
    }
    static void endMicom(Object router,int type){
        try{boolean ok=((com.hkmc.media.MicomAudioManager)router).endAudio(type);android.util.Log.i("VehicleDash","Engine sound: micom endAudio(0x"+Integer.toHexString(type)+") = "+ok);}
        catch(LinkageError|RuntimeException e){android.util.Log.w("VehicleDash","Engine sound: endAudio failed",e);}
    }
}
