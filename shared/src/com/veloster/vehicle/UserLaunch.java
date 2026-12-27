package com.veloster.vehicle;

/**
 * What a 사용자 기여 engine is told of the 런치 소리. LaunchWatch alone says when (standing, N, the parking brake, the brake pedal's
 * order); this only turns its yes into the contributed sound's own steps: the rise and its pops, the second pop pattern from the
 * first press of the accelerator on, and the glide back to the car's rpm. Nothing here reaches the car. No Android: host-tested.
 */
final class UserLaunch {
    enum Mode { NORMAL_ENGINE, LAUNCH_MODE_ACTIVATION, LAUNCH_POP_AND_BANG }
    static final class Output {
        final Mode mode;final boolean driveSelectedNow,driveLive;
        Output(Mode mode,boolean driveSelectedNow,boolean driveLive){this.mode=mode;this.driveSelectedNow=driveSelectedNow;this.driveLive=driveLive;}
    }
    private static final double PEDAL_ON=.04,PEDAL_OFF=.02;
    private Mode mode=Mode.NORMAL_ENGINE;private boolean armed;
    /** One look, after LaunchWatch's. on: it may play. ease: it ended by its own time with everything still in order, so it glides back;
     *  anything else that ends it (a value gone, the brake, a gear) is over at once. pedal 0..1. */
    Output step(boolean on,boolean ease,double pedal){
        boolean was=mode!=Mode.NORMAL_ENGINE;
        if(!on){mode=Mode.NORMAL_ENGINE;armed=false;return new Output(mode,was&&ease,ease);}
        if(!was){mode=Mode.LAUNCH_MODE_ACTIVATION;armed=false;}
        if(pedal<=PEDAL_OFF)armed=true;
        else if(armed&&pedal>=PEDAL_ON)mode=Mode.LAUNCH_POP_AND_BANG;
        return new Output(mode,false,false);
    }
}
