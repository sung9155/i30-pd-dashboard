package com.veloster.vehicle;

import java.util.Arrays;

/** 람다's gear column: an IVT shows its lever's places and never a number; the DCT and the 6MT keep theirs. */
public final class IvtGearTest {
    static void is(VehicleProfile.Trans t,String nrp,String want){
        String got=Arrays.toString(LambdaCluster.labels(VehicleProfile.of(VehicleProfile.Fuel.PETROL,t),nrp));
        if(!got.equals(want))throw new AssertionError(t+": "+got+", want "+want);
    }
    public static void main(String[] a){
        is(VehicleProfile.Trans.IVT,"R","[M, D, N, R, P]");
        is(VehicleProfile.Trans.DCT,"N","[7, 6, 5, 4, 3, 2, 1, N]");
        is(VehicleProfile.Trans.MT,"R","[6, 5, 4, 3, 2, 1, R]");
        if(LambdaCluster.labels(VehicleProfile.of(VehicleProfile.Fuel.PETROL,VehicleProfile.Trans.AT,false),"N").length!=7)throw new AssertionError("6AT");
        for(String[] g:new String[][]{{"M4","4"},{"M","M"},{"D","D"},{"3","3"},{"","" }})if(!LambdaCluster.lit(g[0]).equals(g[1]))throw new AssertionError(g[0]);
        System.out.println("PASS IvtGearTest");
    }
}
