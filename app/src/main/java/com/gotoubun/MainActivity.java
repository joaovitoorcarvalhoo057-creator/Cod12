package com.gotoubun;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;

public class MainActivity extends Activity {
    private boolean openPanelRequested = false;
    static {
        System.loadLibrary("nino");
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        new AlertDialog.Builder(this)
                .setTitle("Cod12")
                .setMessage("Escolha como deseja abrir o aplicativo.")
                .setCancelable(false)
                .setPositiveButton("Treinamento visual", (dialog, which) ->
                        startActivity(new Intent(this, TrainingActivity.class)))
                .setNegativeButton("Painel atual", (dialog, which) -> {
                    openPanelRequested = true;
                    Launcher.Init(this);
                })
                .show();
    }

    @Override protected void onResume() {
        super.onResume();
        if (openPanelRequested) Launcher.StartIfPermitted(this);
    }
}
