package org.teavm.classlib.impl.tz;

import java.time.zone.ZoneRules;
import org.teavm.jso.JSBody;

/** TeaVM's own carries every zone of the world (about 300 KB): the page only needs the visitor's, which the browser knows. */
public final class DateTimeZoneProvider {
    @JSBody(params={"t"},script="return -new Date(t).getTimezoneOffset()*60000;") private static native int offset(double t);
    private static final class Here extends DateTimeZone {
        Here(){super("local");}
        @Override public int getOffset(long t){return offset(t);}
        @Override public int getStandardOffset(long t){return offset(t);}
        @Override public boolean isFixed(){return false;}
        @Override public long nextTransition(long t){return t;}
        @Override public long previousTransition(long t){return t;}
        @Override public ZoneRules asZoneRules(){return null;}
    }
    private static final DateTimeZone HERE=new Here();
    public static DateTimeZone getTimeZone(String id){return HERE;}
    public static String[] getIds(){return new String[0];}
    public static DateTimeZone detectTimezone(){return HERE;}
}
