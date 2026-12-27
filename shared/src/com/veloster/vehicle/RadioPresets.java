package com.veloster.vehicle;

/** 라디오 즐겨 듣는 방송 (owner 12-27): the stations saved in the stock radio (its presets provider, open to every app). Read only: MediaReceiver asks
 *  for them, nothing writes to it. Plain Java. They have a frequency but no name (the stock radio leaves the name column empty). */
final class RadioPresets {
    private RadioPresets(){}
    static final String TABLE="content://com.hkmc.av.app.radioge/presets";
    static final int MAX=36;   // FM1, FM2, AM: 12 each at most
    static int number(String s){try{return Integer.parseInt(s.trim());}catch(RuntimeException e){return -1;}}
    /** {band 1 AM, 2 FM1, 4 FM2; kHz} rows as stations: in the band's range, each once, FM first. */
    static int[] pick(int[][] rows){
        int[] out=new int[MAX];int n=0;
        for(int pass=0;pass<2;pass++)for(int[] r:rows){
            if(r==null||n==MAX)continue;
            boolean ok=pass==0?(r[0]==2||r[0]==4)&&MediaState.fm(r[1]):r[0]==1&&MediaState.am(r[1]);
            for(int i=0;ok&&i<n;i++)ok=out[i]!=r[1];
            if(ok)out[n++]=r[1];
        }
        return n==0?null:java.util.Arrays.copyOf(out,n);
    }
}
