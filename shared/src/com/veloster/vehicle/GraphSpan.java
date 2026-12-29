package com.veloster.vehicle;

/**
 * The "min … / max … unit" caption of a graph card: the lowest and highest value inside the window that is on the card (not
 * this drive's peak, see Telemetry.Peak). GraphRenderer already walks the window's samples to scale the plot, so min and
 * max come from that walk; the string is rebuilt only when one of them, the signal or the unit (torque setting) changes.
 * One per card. Digits are drawn by NumText, so the caption does not wobble. Host-tested (GraphSpanTest).
 */
final class GraphSpan {
    private float lo=Float.NaN,hi=Float.NaN;private int signal=-1;private String unit="",text="";
    /** Same decimals as the axis labels and the current value of the card. */
    static String number(int i,float value){if(i==Telemetry.GRADE||i==Telemetry.BAT_CURRENT||i==Telemetry.ODOMETER)return Tiles.text(i,value);return Telemetry.format(i==0||i==7||i>=3&&i<=6||i==8?"%.0f":i==11||i==12||i==17?"%+.2f":i==13?"%+.1f":"%.1f",value);}
    String text(int signal,float lo,float hi,String unit){
        if(signal!=this.signal||lo!=this.lo||hi!=this.hi||!unit.equals(this.unit)){
            this.signal=signal;this.lo=lo;this.hi=hi;this.unit=unit;
            text="min "+number(signal,lo)+" / max "+number(signal,hi)+(unit.isEmpty()?"":" "+unit);
        }
        return text;
    }
}
