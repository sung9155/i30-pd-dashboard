package sim;

/** The wall clock of the renderer tests: scripts/test.py builds the drawing code on it, so no minute turns between two
 *  pictures a test compares (CI, 12-24 and 12-25). It stands at the test's start; a test turns it with at+=60000. */
public final class Clock {
    public static long at=System.currentTimeMillis();
    public static long now(){return at;}
    public static java.util.Calendar calendar(){java.util.Calendar c=java.util.Calendar.getInstance();c.setTimeInMillis(at);return c;}
}
