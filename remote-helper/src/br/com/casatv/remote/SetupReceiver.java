package br.com.casatv.remote;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class SetupReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!"br.com.casatv.remote.CONFIGURE".equals(intent.getAction())) return;
        boolean enabled = intent.getBooleanExtra("enabled", false);
        boolean stored = RestoreReceiver.storage(context).getSharedPreferences("setup", 0)
                .edit().putBoolean("enabled", enabled).commit();
        if (stored && enabled) RestoreReceiver.restore(context);
        setResultData("automatic_restore=" + (stored && enabled));
    }
}
