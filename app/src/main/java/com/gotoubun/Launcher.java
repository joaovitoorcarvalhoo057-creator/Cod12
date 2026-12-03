package com.gotoubun;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

public final class Launcher {
    private static boolean serviceStartRequested = false;
    private static boolean nativeInitRequested = false;

    static {
        System.loadLibrary("nino");
    }

    private Launcher() { }

    public static void Init(Object object) {
        if (!(object instanceof Activity)) return;
        Activity activity = (Activity) object;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && !Settings.canDrawOverlays(activity)) {
            Intent permissionIntent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(permissionIntent);
            return;
        }
        StartIfPermitted(activity);
    }

    public static void StartIfPermitted(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && !Settings.canDrawOverlays(context)) {
            return;
        }
        if (!nativeInitRequested) {
            Init(context);
            nativeInitRequested = true;
        }
        if (serviceStartRequested) return;

        Intent serviceIntent = new Intent(context.getApplicationContext(), Floating.class);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent);
            } else {
                context.startService(serviceIntent);
            }
            serviceStartRequested = true;
        } catch (RuntimeException error) {
            serviceStartRequested = false;
            Toast.makeText(context, "Não foi possível iniciar o serviço flutuante: "
                    + error.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
    }

    public static void ServiceStopped() {
        serviceStartRequested = false;
    }

    private static native void Init(Context context);
}
