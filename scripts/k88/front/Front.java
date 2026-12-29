package k88.front;

/** 집 헤드유닛: an empty screen under a stock app's name (내비, 카플레이), so what is in front is what it is in the car. No sound, no code of theirs. */
public final class Front extends android.app.Activity {
    @Override protected void onCreate(android.os.Bundle b){
        super.onCreate(b);android.widget.TextView t=new android.widget.TextView(this);
        t.setText(getPackageManager().getApplicationLabel(getApplicationInfo())+"\n(대역)");t.setTextSize(28);t.setTextColor(0xffc8d0d8);t.setGravity(17);t.setBackgroundColor(0xff16202a);setContentView(t);
    }
}
