package com.gotoubun;

import android.app.Activity;
import android.os.Bundle;

/** Opens the existing floating interface directly. */
public class MainActivity extends Activity {
    static { System.loadLibrary("nino"); }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Launcher.Init(this);
        finish();
    }
}
