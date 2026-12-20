package br.com.casatv.remote;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

public final class NetflixRemoteService extends AccessibilityService {
    private static final String NETFLIX = "com.netflix.mediaclient";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Rect selection = new Rect();
    private String selectionKey = "";
    private final Runnable refresh = this::refreshSelection;
    private int windowId = -1;
    private FocusRing ring;
    private WindowManager windows;
    private BroadcastReceiver wake;
    private TvReturn tvReturn;
    private boolean navigating;
    private boolean pagingUp;
    private boolean repeatUp;
    private String openedCard;
    private boolean returningToGrid;
    private final Runnable afterPage = () -> {
        pagingUp = false;
        refreshSelection(true);
    };

    // The catalogue contains a vertical grid with one horizontal grid per row.
    // The fixed toolbar and bottom navigation are siblings of the outer grid.
    private static final class Targets extends ArrayList<AccessibilityNodeInfo> {
        final BitSet inGrid = new BitSet();
        final BitSet inRow = new BitSet();
    }

    @Override
    protected void onServiceConnected() {
        RestoreReceiver.restore(this);
        windows = getSystemService(WindowManager.class);
        if (tvReturn == null && TvReturn.supported()) tvReturn = new TvReturn(this);
        wake = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (tvReturn != null) tvReturn.reset();
                if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) return;
                RestoreReceiver.restore(context);
            }
        };
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(wake, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(wake, filter);
        refreshSelection();
        Log.i(RestoreReceiver.TAG, "Netflix keyboard navigation connected");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        CharSequence source = event.getPackageName();
        if (source == null || getPackageName().contentEquals(source)) return;
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && "com.gathin.tvhome".contentEquals(source)) RestoreReceiver.restore(this);
        if (tvReturn != null && event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            tvReturn.window(source, event.getClassName());
        }
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && !NETFLIX.contentEquals(source)) return;
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && !NETFLIX.contentEquals(source)) {
            hideRing();
            cancelPage();
            openedCard = null;
            returningToGrid = false;
        }
        // One coalesced update per burst of UI events; no periodic work or network access.
        handler.removeCallbacks(refresh);
        handler.postDelayed(refresh, 180);
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (tvReturn != null && event.getAction() == KeyEvent.ACTION_DOWN) tvReturn.userInput();
        // This is a fallback, never a second HOME for the same press.
        if (event.getScanCode() == 1118 || event.getScanCode() == 1119) {
            if (RestoreReceiver.launcherHandlesMediaKeys(this)) return false;
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                try {
                    startActivity(new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(
                            "com.gathin.tvhome", "com.gathin.tvhome.MainActivity"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
                    Log.i(RestoreReceiver.TAG, "Media key opened launcher; scan=" + event.getScanCode());
                } catch (ActivityNotFoundException | SecurityException failure) {
                    Log.e(RestoreReceiver.TAG, "Could not open launcher", failure);
                }
            }
            return true;
        }
        int key = event.getKeyCode();
        if (key == KeyEvent.KEYCODE_BACK) {
            cancelPage();
            if (event.getAction() == KeyEvent.ACTION_DOWN) returningToGrid = openedCard != null;
        }
        boolean direction = key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT
                || key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN;
        boolean activate = key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER
                || key == KeyEvent.KEYCODE_NUMPAD_ENTER;
        if (!direction && !activate) return false;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (!isNetflix(root)) {
            recycle(root);
            hideRing();
            return false;
        }
        if (pagingUp) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && !event.isCanceled()) {
                repeatUp = key == KeyEvent.KEYCODE_DPAD_UP;
            }
            recycle(root);
            return true;
        }
        Targets targets = targets(root);
        if (targets.isEmpty()) {
            recycle(root);
            return false;
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN && !event.isCanceled()) {
            navigating = true;
            int current = matchingTarget(targets);
            if (activate) {
                if (event.getRepeatCount() == 0) {
                    AccessibilityNodeInfo target = targets.get(current < 0 ? 0 : current);
                    select(target, root.getWindowId());
                    boolean clicked = target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    if (clicked && targets.inRow.get(Math.max(0, current))) {
                        openedCard = selectionKey;
                        returningToGrid = false;
                    }
                    Log.i(RestoreReceiver.TAG, "Remote OK; semantic click=" + clicked);
                }
            } else {
                move(root, targets, current, key);
            }
        }
        for (AccessibilityNodeInfo target : targets) recycle(target);
        recycle(root);
        return true;
    }

    private void move(AccessibilityNodeInfo root, Targets targets, int current, int key) {
        int next = current < 0 ? 0 : nextTarget(targets, current, key);
        if (key == KeyEvent.KEYCODE_DPAD_UP && current >= 0 && targets.inRow.get(current)
                && (next < 0 || !targets.inGrid.get(next)) && pageUp(targets.get(current))) return;
        if (next >= 0) {
            targets.get(next).performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.getId());
            select(targets.get(next), root.getWindowId());
            Log.i(RestoreReceiver.TAG, "Remote direction=" + key + "; target=" + next);
        } else if (scroll(root, key)) {
            selection.setEmpty();
            selectionKey = "";
            handler.removeCallbacks(refresh);
            handler.postDelayed(refresh, 220);
        }
    }

    private void refreshSelection() {
        if (!pagingUp) refreshSelection(false);
    }

    private void refreshSelection(boolean afterScroll) {
        boolean anotherUp = afterScroll && repeatUp;
        repeatUp = false;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (!isNetflix(root)) {
            recycle(root);
            hideRing();
            selection.setEmpty();
            selectionKey = "";
            windowId = -1;
            navigating = false;
            openedCard = null;
            returningToGrid = false;
            return;
        }
        Targets targets = targets(root);
        if (windowId != root.getWindowId()) {
            afterScroll = false;
            selection.setEmpty();
            selectionKey = "";
            windowId = root.getWindowId();
        }
        int current = matchingTarget(targets);
        // Details and the main catalogue can use the same window. After Back,
        // restore a matching cover only if it is still on the visible shelf.
        if (returningToGrid && !targets.inRow.isEmpty()) {
            for (int i = targets.inRow.nextSetBit(0); i >= 0; i = targets.inRow.nextSetBit(i + 1)) {
                if (targetKey(targets.get(i)).equals(openedCard)) {
                    current = i;
                    break;
                }
            }
            openedCard = null;
            returningToGrid = false;
        }
        if (afterScroll) {
            int previous = previousRow(targets, current);
            if (previous >= 0) current = previous;
            else anotherUp = false;
        }
        if (!targets.isEmpty()) {
            if (current < 0) current = 0;
            select(targets.get(current), windowId);
            if (afterScroll && anotherUp) move(root, targets, current, KeyEvent.KEYCODE_DPAD_UP);
        } else hideRing();
        for (AccessibilityNodeInfo target : targets) recycle(target);
        recycle(root);
    }

    private static boolean isNetflix(AccessibilityNodeInfo root) {
        return root != null && root.getPackageName() != null && NETFLIX.contentEquals(root.getPackageName());
    }

    private Targets targets(AccessibilityNodeInfo root) {
        Targets nodes = new Targets();
        Rect screen = new Rect();
        root.getBoundsInScreen(screen);
        collect(root, screen, nodes, 0, 0);
        return nodes;
    }

    private void collect(AccessibilityNodeInfo node, Rect screen, Targets result, int depth, int grids) {
        if (node == null || depth > 40 || result.size() >= 250 || !node.isVisibleToUser()) return;
        if ("android.widget.GridView".equals(String.valueOf(node.getClassName()))) grids++;
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        boolean usable = node.isEnabled() && node.isClickable() && bounds.intersect(screen)
                && bounds.width() >= 12 && bounds.height() >= 12;
        // Avoid taking a full-screen click surface ahead of the actual buttons below it.
        if (usable && (bounds.width() < screen.width() * 0.92 || bounds.height() < screen.height() * 0.85)) {
            if (grids > 0) result.inGrid.set(result.size());
            if (grids > 1) result.inRow.set(result.size());
            result.add(AccessibilityNodeInfo.obtain(node));
            return;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            collect(child, screen, result, depth + 1, grids);
            recycle(child);
        }
    }

    private void cancelPage() {
        handler.removeCallbacks(afterPage);
        pagingUp = false;
        repeatUp = false;
    }

    private boolean pageUp(AccessibilityNodeInfo card) {
        int grids = 0;
        AccessibilityNodeInfo parent = card.getParent();
        while (parent != null) {
            if ("android.widget.GridView".equals(String.valueOf(parent.getClassName())) && ++grids == 2) {
                boolean moved = (parent.getActions() & AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) != 0
                        && parent.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
                recycle(parent);
                if (moved) {
                    pagingUp = true;
                    handler.removeCallbacks(refresh);
                    handler.postDelayed(afterPage, 500);
                    Log.i(RestoreReceiver.TAG, "Catalogue page up");
                }
                return moved;
            }
            AccessibilityNodeInfo next = parent.getParent();
            recycle(parent);
            parent = next;
        }
        return false;
    }

    // If the old card is still visible, look above it. Otherwise it just left
    // the bottom of the screen, so pick the lowest visible row in its column.
    private int previousRow(Targets targets, int old) {
        int limit = Integer.MAX_VALUE;
        Rect r = new Rect();
        if (old >= 0 && targets.inRow.get(old)) {
            targets.get(old).getBoundsInScreen(r);
            limit = r.top;
        }
        int best = -1;
        double score = Double.POSITIVE_INFINITY;
        for (int i = targets.inRow.nextSetBit(0); i >= 0; i = targets.inRow.nextSetBit(i + 1)) {
            targets.get(i).getBoundsInScreen(r);
            if (r.centerY() >= limit || r.height() < selection.height() / 3) continue;
            double distance = Math.abs(r.exactCenterX() - selection.exactCenterX()) * 2 - r.exactCenterY();
            if (distance < score) {
                score = distance;
                best = i;
            }
        }
        Log.i(RestoreReceiver.TAG, "Catalogue focus after scroll; old=" + old + "; target=" + best);
        return best;
    }

    private int matchingTarget(List<AccessibilityNodeInfo> targets) {
        if (selection.isEmpty()) return -1;
        int matchingKey = -1;
        for (int i = 0; i < targets.size(); i++) {
            Rect bounds = new Rect();
            targets.get(i).getBoundsInScreen(bounds);
            if (!targetKey(targets.get(i)).equals(selectionKey)) continue;
            if (bounds.equals(selection)) return i;
            if (matchingKey < 0) matchingKey = i;
        }
        return matchingKey;
    }

    private static String targetKey(AccessibilityNodeInfo node) {
        return node.getClassName() + "|" + node.getViewIdResourceName() + "|"
                + node.getText() + "|" + node.getContentDescription();
    }

    private int nextTarget(Targets targets, int current, int key) {
        Rect origin = new Rect();
        targets.get(current).getBoundsInScreen(origin);
        int best = -1;
        double bestScore = Double.POSITIVE_INFINITY;
        boolean horizontal = key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT;
        boolean forward = key == KeyEvent.KEYCODE_DPAD_RIGHT || key == KeyEvent.KEYCODE_DPAD_DOWN;
        for (int i = 0; i < targets.size(); i++) {
            if (i == current) continue;
            Rect bounds = new Rect();
            targets.get(i).getBoundsInScreen(bounds);
            float primary = horizontal ? bounds.exactCenterX() - origin.exactCenterX()
                    : bounds.exactCenterY() - origin.exactCenterY();
            if (forward ? primary <= 3 : primary >= -3) continue;
            float secondary = horizontal ? bounds.exactCenterY() - origin.exactCenterY()
                    : bounds.exactCenterX() - origin.exactCenterX();
            boolean overlap = horizontal ? bounds.top < origin.bottom && bounds.bottom > origin.top
                    : bounds.left < origin.right && bounds.right > origin.left;
            // A full-width Play action directly under a narrow label must beat the
            // small controls in the next row, even if its centre is further right.
            boolean spansOrigin = !horizontal && bounds.left <= origin.left && bounds.right >= origin.right;
            double score = Math.abs(primary) + Math.abs(secondary) * (spansOrigin ? 0.25 : 2)
                    + (overlap ? 0 : 10000);
            // A fixed toolbar can overlap a clipped cover. Stay in the catalogue
            // whenever it still has an item in the requested vertical direction.
            if (!horizontal && targets.inRow.get(current) && !targets.inGrid.get(i)) score += 100000;
            if (score < bestScore) {
                best = i;
                bestScore = score;
            }
        }
        return best;
    }

    private boolean scroll(AccessibilityNodeInfo node, int key) {
        if (node.isScrollable()) {
            int action = key == KeyEvent.KEYCODE_DPAD_DOWN || key == KeyEvent.KEYCODE_DPAD_RIGHT
                    ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
            if (node.performAction(action)) return true;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            boolean done = child != null && child.isVisibleToUser() && scroll(child, key);
            recycle(child);
            if (done) return true;
        }
        return false;
    }

    private void select(AccessibilityNodeInfo target, int selectedWindow) {
        windowId = selectedWindow;
        selectionKey = targetKey(target);
        target.getBoundsInScreen(selection);
        // Accessibility focus gives mobile controls a semantic selection even where keyboard focus is blocked.
        if (navigating) target.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
        if (ring == null) {
            ring = new FocusRing(this);
            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.TOP | Gravity.LEFT;
            params.setTitle("Seleção do controle Netflix");
            windows.addView(ring, params);
        }
        ring.bounds.set(selection);
        ring.invalidate();
    }

    private void hideRing() {
        if (ring != null && windows != null) windows.removeView(ring);
        ring = null;
    }

    @Override public void onInterrupt() {
        if (tvReturn != null) tvReturn.reset();
        cancelPage();
        hideRing();
    }

    @Override
    protected void dump(FileDescriptor descriptor, PrintWriter out, String[] args) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        out.println("Netflix active=" + isNetflix(root) + "; selection=" + selection);
        if (isNetflix(root)) {
            Targets nodes = targets(root);
            out.println("Navigable targets=" + nodes.size());
            for (int i = 0; i < nodes.size(); i++) {
                AccessibilityNodeInfo node = nodes.get(i);
                Rect bounds = new Rect();
                node.getBoundsInScreen(bounds);
                out.println(i + " " + bounds + " " + node.getClassName()
                        + " grid=" + nodes.inGrid.get(i) + " row=" + nodes.inRow.get(i)
                        + " text=" + node.getText() + " description=" + node.getContentDescription());
                recycle(node);
            }
        }
        recycle(root);
    }

    @Override
    public void onDestroy() {
        if (tvReturn != null) tvReturn.close();
        handler.removeCallbacksAndMessages(null);
        hideRing();
        if (wake != null) unregisterReceiver(wake);
        super.onDestroy();
    }

    private static void recycle(AccessibilityNodeInfo node) {
        if (node != null) node.recycle();
    }

    private static final class FocusRing extends View {
        final Rect bounds = new Rect();
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        FocusRing(Context context) {
            super(context);
            paint.setColor(Color.WHITE);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(5 * getResources().getDisplayMetrics().density);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.drawRoundRect(bounds.left + 4, bounds.top + 4, bounds.right - 4,
                    bounds.bottom - 4, 12, 12, paint);
        }
    }
}
