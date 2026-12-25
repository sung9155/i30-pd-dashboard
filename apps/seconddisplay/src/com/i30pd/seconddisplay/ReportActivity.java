package com.i30pd.seconddisplay;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** The start after a crash at the start (MainActivity.onCreate sends it here): the report dialog alone, before anything
 *  that could crash again; closing it goes on to the display. */
public final class ReportActivity extends Activity {
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        ReportUi.open(this,ReportUi.keptCar(this),"지난 실행 중 오류 발생",new Runnable(){public void run(){
            startActivity(new Intent(ReportActivity.this,MainActivity.class));finish();}});
    }
}
