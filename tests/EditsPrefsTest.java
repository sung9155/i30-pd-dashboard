import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** 2026-12-12 (test-1212-4f851b6e): a 6 s main stall in SharedPreferencesImpl.getAll, from VehicleDash.editsOut ->
 *  RemoteEdits.line -> EDIT_CAR.pref. line() asks every SYNC key, and pref() copied all of pit_vehicle_ui for each: 42 copies
 *  every 2 s on the main thread while a phone is linked. The phone-edits car (EDIT_CAR) and editsOut read no getAll() now:
 *  the synced values are kept by the change callback (syncVals). */
public final class EditsPrefsTest {
    public static void main(String[] args) throws Exception {
        String s = new String(Files.readAllBytes(Paths.get("shared/src/com/veloster/vehicle/VehicleDash.java")), StandardCharsets.UTF_8);
        int a = s.indexOf("RemoteEdits.Car EDIT_CAR=new RemoteEdits.Car(){"), b = s.indexOf("static void editsOut(", a);
        int c = s.indexOf("\n    }", b);
        if (a < 0 || b < 0 || c < 0) throw new AssertionError("EDIT_CAR / editsOut not found");
        String path = s.substring(a, c);
        if (path.contains("getAll()")) throw new AssertionError("getAll() on the main thread's edits path again: "
            + path.substring(path.indexOf("getAll()") - 120, path.indexOf("getAll()") + 10));
        if (!path.contains("public Object pref(String k){return syncVals.get(k);}")) throw new AssertionError("pref() not from syncVals");
        if (!s.contains("syncVals.put(k,v)") || !s.contains("syncVals.remove(k)")) throw new AssertionError("syncStamp no longer keeps syncVals");
        if (s.substring(b, c).contains("RemoteEdits.line(")) throw new AssertionError("the records line built on the main thread again (editsBuild has BEHIND do it)");
        System.out.println("EditsPrefsTest PASS");
    }
}
