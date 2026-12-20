package br.com.casatv.remote;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;

public final class RestoreReceiver extends BroadcastReceiver {
    static final String TAG = "CasaTVRemote";
    private static final String REMAPPER = "com.gathin.tvhome/.InputKeyService";

    @Override
    public void onReceive(Context context, Intent intent) {
        if ("br.com.casatv.remote.CHECK".equals(intent.getAction())) {
            Log.i(TAG, "Launcher requested a wake check");
        }
        restore(context);
    }

    // Android sends a physical event to every registered filter. Only the launcher should
    // act when it is available, since on this board HOME toggles between launcher and TV.
    static boolean launcherHandlesMediaKeys(Context context) {
        ComponentName launcher = ComponentName.unflattenFromString(REMAPPER);
        String enabled = Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) return false;
        for (String entry : enabled.split(":")) {
            if (launcher.equals(ComponentName.unflattenFromString(entry))) return true;
        }
        return false;
    }

    static Context storage(Context context) {
        return context.createDeviceProtectedStorageContext();
    }

    static void restore(Context context) {
        if (!storage(context).getSharedPreferences("setup", 0).getBoolean("enabled", false)) return;
        if (context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                != PackageManager.PERMISSION_GRANTED) return;
        try {
            List<ComponentName> services = new ArrayList<>();
            String current = Settings.Secure.getString(context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (current != null) {
                for (String entry : current.split(":")) {
                    ComponentName service = ComponentName.unflattenFromString(entry);
                    if (service != null && !services.contains(service)) services.add(service);
                }
            }
            List<ComponentName> required = new ArrayList<>();
            required.add(ComponentName.unflattenFromString(REMAPPER));
            required.add(new ComponentName(context, NetflixRemoteService.class));
            boolean changed = false;
            for (ComponentName service : required) {
                if (!services.contains(service)) {
                    services.add(service);
                    changed = true;
                }
            }
            if (changed) {
                List<String> entries = new ArrayList<>();
                for (ComponentName service : services) entries.add(service.flattenToShortString());
                Settings.Secure.putString(context.getContentResolver(),
                        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, String.join(":", entries));
            }
            if (Settings.Secure.getInt(context.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 0) != 1) {
                Settings.Secure.putInt(context.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            }
            Log.i(TAG, "Remote services checked; restored=" + changed);
        } catch (RuntimeException failure) {
            Log.e(TAG, "Could not restore remote services", failure);
        }
    }
}
