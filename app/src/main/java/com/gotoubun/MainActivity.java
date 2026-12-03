package com.gotoubun;

import android.app.Activity;
import android.os.Bundle;

public class MainActivity extends Activity {
    static {
        System.loadLibrary("nino");
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Launcher.Init(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Launcher.StartIfPermitted(this);
    }
}
