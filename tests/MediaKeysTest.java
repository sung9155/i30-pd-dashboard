import com.veloster.vehicle.MediaState;

/** The transport keys a source gets (owner 12-20): CarPlay ◀◀ ▶▶ centred with no hole, BT · AA all three, 내 음악 and no
 *  track none; a source change moves the row at once. */
public final class MediaKeysTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    private static MediaState.Snapshot track(int source,int mode){MediaState m=new MediaState();m.mode(mode);
        m.update(source,true,"Song",true,"Me",true,0,true,200000,false,0);return m.snapshot(0);}
    public static void main(String[] a){
        check(MediaState.keys(track(3,0x73))==2,"CarPlay: ◀◀ ▶▶");
        check(MediaState.keys(track(1,0x36))==3,"BT: all three");
        check(MediaState.keys(track(4,0x74))==3,"AA: all three");
        check(MediaState.keys(null)==0,"no track: no row");
        check(MediaState.keyCmd(2,0)==-1&&MediaState.keyCmd(2,1)==1&&MediaState.keyCmd(3,1)==0,"commands");
        float[] l={34,117,200},r={108,191,274};   // the 음악 screen's
        float[] p=MediaState.keyX(l,r,2,0),n=MediaState.keyX(l,r,2,1);
        check(Math.abs((p[0]+n[1])/2-(l[0]+r[2])/2)<.01f,"two centred on the row: "+p[0]+".."+n[1]);
        check(Math.abs((n[0]-p[1])-(l[1]-r[0]))<.01f&&p[1]-p[0]==74&&n[1]-n[0]==74,"the row's gap and widths");
        check(MediaState.keyX(l,r,3,1)[0]==117,"three as they are");
        System.out.println("PASS MediaKeysTest: CarPlay 2 keys at "+p[0]+"-"+p[1]+" / "+n[0]+"-"+n[1]);
    }
}
