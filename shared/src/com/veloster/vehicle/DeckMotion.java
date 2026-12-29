package com.veloster.vehicle;

/** Presentation only. Media timestamps and telemetry readings always come from their sources. */
final class DeckMotion {
    /** How far out the tape still is (1 out, 0 seated) so long after it starts down: a quadratic ease-out (from upstream 5c06d2ac). */
    static final long DOWN_MS=560;
    static float insertionLift(float elapsedMs){float left=1-Math.max(0,Math.min(1,elapsedMs/DOWN_MS));return left*left;}

    /** Damped spring with a faster attack and slower release. Integrate the exact response
     * for this elapsed time, so dropped frames do not amplify the bounce. */
    static final class Needle {
        private float position,velocity,target;
        private float rate=18;
        float value(){return position;}

        void follow(float next,float dt){
            next=Math.max(0,Math.min(1,next));
            if(next!=target)rate=next>target?18:13;
            target=next;
            if(dt<0||dt>.5f){position=target;velocity=0;return;}
            if(dt==0||position==target&&velocity==0)return;
            float offset=position-target;
            float decay=.62f*rate;
            float frequency=(float)Math.sqrt(rate*rate-decay*decay);
            float envelope=(float)Math.exp(-decay*dt);
            float cos=(float)Math.cos(frequency*dt);
            float sin=(float)Math.sin(frequency*dt)/frequency;
            position=target+envelope*(offset*cos+(velocity+decay*offset)*sin);
            velocity=envelope*(velocity*cos-(decay*velocity+rate*rate*offset)*sin);
            if(position<0||position>1){
                position=Math.max(0,Math.min(1,position));
                velocity=0;
            }else if(Math.abs(position-target)<.0005f&&Math.abs(velocity)<.01f){
                position=target;
                velocity=0;
            }
        }
    }

    final Needle throttle=new Needle(),boost=new Needle();
    /** The dB scale of a music needle, one for its marks, needle and lamp (from upstream 576937e8): RMS even, the peak with its
     *  last 6 dB on half the dial. Red from the mark before 0. */
    enum Scale {
        RMS(-36,-30,-24,-18,-12,-6,0),PEAK(-36,-24,-12,-6,-3,-1,0);
        final int[] marks;
        Scale(int... marks){this.marks=marks;}
        boolean hot(float db){return db>=marks[marks.length-2];}
        float level(float db){
            if(Float.isNaN(db)||db<=marks[0])return 0;
            for(int i=1;i<marks.length;i++)if(db<=marks[i])return (i-1+(db-marks[i-1])/(marks[i]-marks[i-1]))/(marks.length-1);
            return 1;
        }
    }
    /** The music needles: RMS and peak, at rest with no signal or no playback (from upstream 5c06d2ac). */
    final Needle rms=new Needle(),peak=new Needle();
    boolean musicAtRest(){return rms.value()==0&&peak.value()==0;}
    void levels(float rmsDb,float peakDb){rms.follow(playing?Scale.RMS.level(rmsDb):0,dt);peak.follow(playing?Scale.PEAK.level(peakDb):0,dt);}
    static final float RED_FRACTION=.8f;
    private float boostRange=1.5f;
    /** The new decks' boost scale ends where every other screen's does (DriveStats.boostTop); 0: this class's own, the first deck's. */
    float scaleTop;
    float boostRange(){return scaleTop>0?scaleTop:boostRange;}

    // Keep the scale steady after a pull. The face ends at 1.5 bar, with
    // half-bar extensions for cars that actually report higher pressure.
    void includePeak(float bar){
        if(bar>boostRange&&!Float.isInfinite(bar))boostRange=(float)Math.ceil(bar*2)/2;
    }
    private long last=-1,movingUntil;
    private float dt=-1;
    private MediaState.Snapshot previous;
    // The counter always advances (wound); the reel window shows the tape on the right spindle (rightPack), less and less on side B.
    float wound=.5f,rightPack=.5f,leftAngle,rightAngle;
    boolean playing;

    // Auto-reverse (from upstream 43f24c7b): another song of the tape brakes the reels where they are, turns the side over at
    // rest and starts them the other way. The song, its times and the needles go on meanwhile.
    private static final int BRAKE=140,SWITCH=230,RESTART=320,FULL_SPEED=520;
    private long reverseAt=-1;
    private float heldPack,startPack;
    private boolean switching;
    boolean sideB;
    boolean reversing(){return reverseAt>=0;}
    void cancelReverse(){reverseAt=-1;switching=false;}
    void newTape(){cancelReverse();sideB=false;startPack=0;}

    /** The mounted tape plays this song (changed: not the one on its label). False: still braking, the old label stays. Songs
     *  skipped before the reels run again are one stop, with the last title. */
    boolean selectTrack(long now,boolean changed,float mountedPack){
        if(reversing()&&!switching&&now-reverseAt>=FULL_SPEED)cancelReverse();
        if(changed&&!reversing()){reverseAt=now;heldPack=mountedPack;switching=true;}
        if(switching){
            if(!changed){cancelReverse();return true;}   // back to the song on the label
            if(now-reverseAt<SWITCH)return false;
            sideB=!sideB;
            startPack=heldPack;   // skipped halfway: the new song has the tape left in that direction
            switching=false;
            if(now-reverseAt>=FULL_SPEED)cancelReverse();
        }
        return true;
    }
    private static float smooth(float t){t=Math.max(0,Math.min(1,t));return t*t*(3-2*t);}

    void reset(){
        newTape();
        previous=null;
        boostRange=1.5f;
        playing=false;
        last=-1;
        movingUntil=0;
    }

    // Each turn stores a different length. Cross-sectional area tracks the amount of tape.
    static float radius(float fraction){
        return (float)Math.sqrt(36*36+(104*104-36*36)*fraction);
    }
    float leftRadius(){return radius(1-rightPack);}
    float rightRadius(){return radius(rightPack);}

    void update(long now,MediaState.Snapshot track,float pedal,float pressureBar,boolean seated){
        dt=last<0?-1:(now-last)/1000f;
        last=now;
        throttle.follow(pedal,dt);
        includePeak(pressureBar);
        boost.follow((pressureBar-BoostCluster.LO)/(boostRange()-BoostCluster.LO),dt);   // -0.2 at the left stop (CassetteCluster.scaleMarks)
        boolean known=track!=null&&track.hasProgress();
        boolean same=track!=null&&previous!=null&&track.source.equals(previous.source)
            &&track.title.equals(previous.title)&&track.durationMs==previous.durationMs;
        // A timestamp-only source needs two advancing samples before the hubs spin.
        if(!same||track.playState>=0||track.positionMs<previous.positionMs)movingUntil=0;
        else if(previous.positionMs>=0&&track.positionMs>previous.positionMs&&track.timeAgeMs<1600)
            movingUntil=now+1600-track.timeAgeMs;
        float progress=known?track.progress():.5f;
        playing=track!=null&&(track.playState==1||track.playState<0&&now<movingUntil)&&progress<1;
        // Ease small forward steps up to the latest received position. Snap on seeks and song changes.
        if(playing&&known&&same&&previous.hasProgress()&&dt>=0&&progress>wound&&progress-wound<.025f)
            wound+=(progress-wound)*Math.min(1,dt*8);
        else wound=progress;
        float target=known?startPack+((sideB?0:1)-startPack)*wound:.5f,speed=1;
        if(!reversing())rightPack=target;
        else{
            long elapsed=now-reverseAt;
            float ramp=switching?0:smooth((elapsed-RESTART)/(float)(FULL_SPEED-RESTART));
            if(track!=null)rightPack=heldPack+(target-heldPack)*ramp;   // null: the widget's short gap between songs
            speed=switching?1-smooth(elapsed/(float)BRAKE):ramp;
        }
        // Insertion and the reverse gate only the visible hubs. The VU needles and track position still follow their sources.
        if(seated&&playing&&same&&dt>0&&dt<=.5f){
            // Same tape speed on both sides, slower rotation on the larger pack.
            float travel=(sideB?1:-1)*dt*6500*speed;
            leftAngle=(leftAngle+travel/leftRadius())%360;
            rightAngle=(rightAngle+travel/rightRadius())%360;
        }
        previous=track;
    }
}
