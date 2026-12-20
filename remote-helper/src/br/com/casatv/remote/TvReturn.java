package br.com.casatv.remote;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** The CVTE player can resume analog input 0 even though it remembers ISDB-T as input 21. */
final class TvReturn {
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ReturnPath path = new ReturnPath();
    private final Runnable verify = this::verify;

    static boolean supported() {
        return "Hi3751V350".equals(Build.DEVICE) && "Hi3751V352E_DMO".equals(Build.PRODUCT)
                && Build.VERSION.SDK_INT == 34;
    }

    TvReturn(Context context) { this.context = context; }

    void window(CharSequence pkg, CharSequence name) {
        ReturnPath.Step old = path.step();
        path.window(pkg, name);
        if (old == path.step()) return;
        main.removeCallbacks(verify);
        if (path.step() == ReturnPath.Step.MENU) {
            int token = path.token();
            worker.execute(() -> {
                int current = source("current");
                int last = current == 13 ? source("last") : -1;
                main.post(() -> path.remember(token, current, last));
            });
        } else if (path.step() == ReturnPath.Step.CHECK) {
            // Wait once for the native player to finish choosing its input.
            main.postDelayed(verify, 1800);
        }
    }

    private void verify() {
        int token = path.token();
        worker.execute(() -> {
            int current = source("current");
            int lastTv = current == 0 ? source("last.tv") : -1;
            boolean focused = current == 0 && ReturnPath.TV.equals(property("persist.sys.current.focus"));
            main.post(() -> {
                if (token != path.token()) return;
                boolean restore = path.consume(token, current, lastTv, focused);
                Log.i(RestoreReceiver.TAG, "TV return checked, source=" + current + ", restore=" + restore);
                if (!restore || !context.getSystemService(PowerManager.class).isInteractive()) return;
                try {
                    context.startActivity(new Intent(Intent.ACTION_MAIN)
                            .addCategory("android.intent.category.TV_HOME")
                            .setClassName(ReturnPath.TV, ReturnPath.ACTIVITY)
                            .putExtra("sourceid", ReturnPath.DIGITAL)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
                } catch (RuntimeException unavailable) {
                    Log.w(RestoreReceiver.TAG, "TV input could not be restored", unavailable);
                }
            });
        });
    }

    private static int source(String which) {
        try { return Integer.parseInt(property("persist.sys." + which + ".source.id")); }
        catch (NumberFormatException unavailable) { return -1; }
    }

    private static String property(String key) {
        Process process = null;
        try {
            process = new ProcessBuilder("/system/bin/getprop", key).start();
            if (!process.waitFor(500, TimeUnit.MILLISECONDS) || process.exitValue() != 0) return "";
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line = reader.readLine();
                return line == null ? "" : line.trim();
            }
        } catch (InterruptedException stop) {
            Thread.currentThread().interrupt();
        } catch (IOException | SecurityException unavailable) {
            // Missing or unreadable properties leave the native selection alone.
        } finally {
            if (process != null) process.destroy();
        }
        return "";
    }

    void userInput() {
        if (path.step() == ReturnPath.Step.CHECK) reset();
    }

    void reset() {
        main.removeCallbacks(verify);
        path.reset();
    }

    void close() {
        reset();
        worker.shutdownNow();
    }
}
