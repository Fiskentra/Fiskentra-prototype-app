package com.fiskentra.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.fiskentra.app.R;

/**
 * A page with the main menu below it. On the map the menu is a drawer: only a handle is visible until the
 * user swipes up from the bottom or taps the handle. It opens over the map, so the map does not move.
 */
@SuppressLint("ViewConstructor")
public final class NavigationDrawer extends FrameLayout {
    public enum Mode { HIDDEN, FIXED, DRAWER }

    private static final int MENU_DP = 56, HANDLE_DP = 24, ABOVE_HANDLE_DP = 24, CLOSE_AFTER_MS = 5_000;
    private final View page;
    private final LinearLayout drawer;
    private final FrameLayout handle, menu;
    private final int slop;
    private final Runnable closeLater = this::close;
    private Mode mode = Mode.HIDDEN;
    private boolean open, fromBottom, dragging;
    private float downX, downY, dragFrom;

    public NavigationDrawer(Context context, View page) {
        super(context);
        this.page = page;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        addView(page, new LayoutParams(-1, -1));

        drawer = new LinearLayout(context);
        drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setBackgroundColor(Palette.BACKGROUND);
        // Keeps touches between the tabs away from the map below.
        drawer.setClickable(true);
        drawer.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        handle = new FrameLayout(context);
        View grip = new View(context);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Palette.MUTED);
        shape.setCornerRadius(dp(2));
        grip.setBackground(shape);
        handle.addView(grip, new LayoutParams(dp(44), dp(4), Gravity.CENTER));
        handle.setOnClickListener(v -> { if (open) close(); else open(); });
        drawer.addView(handle, new LinearLayout.LayoutParams(-1, dp(HANDLE_DP)));
        menu = new FrameLayout(context);
        drawer.addView(menu, new LinearLayout.LayoutParams(-1, dp(MENU_DP)));
        addView(drawer, new LayoutParams(-1, -2, Gravity.BOTTOM));
        show(Mode.HIDDEN, null);
    }

    /** A drawer starts closed. */
    public void show(Mode mode, View tabs) {
        this.mode = mode;
        removeCallbacks(closeLater);
        drawer.animate().cancel();
        dragging = false;
        menu.removeAllViews();
        if (tabs != null) menu.addView(tabs, new LayoutParams(-1, -1));
        drawer.setVisibility(mode == Mode.HIDDEN ? GONE : VISIBLE);
        handle.setVisibility(mode == Mode.DRAWER ? VISIBLE : GONE);
        LayoutParams params = (LayoutParams) page.getLayoutParams();
        params.bottomMargin = mode == Mode.HIDDEN ? 0 : dp(mode == Mode.FIXED ? MENU_DP : HANDLE_DP);
        page.setLayoutParams(params);
        setOpen(false);
        drawer.setTranslationY(mode == Mode.DRAWER ? dp(MENU_DP) : 0);
        menu.setVisibility(mode == Mode.DRAWER ? INVISIBLE : VISIBLE);
    }

    public boolean isOpen() { return open; }

    public void open() { settle(true); }

    public void close() { settle(false); }

    private void settle(boolean opening) {
        if (mode != Mode.DRAWER) return;
        setOpen(opening);
        if (opening) menu.setVisibility(VISIBLE);
        drawer.animate().translationY(opening ? 0 : dp(MENU_DP)).setDuration(180)
                .withEndAction(() -> { if (!open && mode == Mode.DRAWER) menu.setVisibility(INVISIBLE); }).start();
        closeSoon();
    }

    private void setOpen(boolean value) {
        open = value;
        handle.setContentDescription(getContext().getString(value ? R.string.menu_hide : R.string.menu_show));
    }

    /** Closes an unused menu. A screen reader needs more time, so there it stays. */
    private void closeSoon() {
        removeCallbacks(closeLater);
        AccessibilityManager reader = getContext().getSystemService(AccessibilityManager.class);
        if (open && (reader == null || !reader.isTouchExplorationEnabled())) postDelayed(closeLater, CLOSE_AFTER_MS);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
            dragging = false;
            float top = drawer.getTop() + drawer.getTranslationY();
            fromBottom = mode == Mode.DRAWER && downY >= top - (open ? 0 : dp(ABOVE_HANDLE_DP));
            if (open && !fromBottom) close();
            else if (open) closeSoon();
        } else if (action == MotionEvent.ACTION_POINTER_DOWN && !dragging) {
            fromBottom = false;
        }
        return super.dispatchTouchEvent(event);
    }

    @Override public void requestDisallowInterceptTouchEvent(boolean disallow) {
        // The map keeps its gestures, except for a swipe that starts at the handle.
        super.requestDisallowInterceptTouchEvent(disallow && !fromBottom);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) startDrag(event);
        return dragging;
    }

    private void startDrag(MotionEvent event) {
        float dx = event.getX() - downX, dy = event.getY() - downY;
        if (dragging || !fromBottom || Math.abs(dy) <= slop || Math.abs(dy) <= Math.abs(dx) || dy < 0 == open) return;
        dragging = true;
        dragFrom = event.getY();
        removeCallbacks(closeLater);
        drawer.animate().cancel();
        menu.setVisibility(VISIBLE);
    }

    @SuppressLint("ClickableViewAccessibility") // A tap on the handle does the same.
    @Override public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (!dragging) return super.onTouchEvent(event);
        float moved = event.getY() - dragFrom;
        if (action == MotionEvent.ACTION_MOVE) {
            drawer.setTranslationY(Math.max(0, Math.min(dp(MENU_DP), (open ? 0 : dp(MENU_DP)) + moved)));
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            dragging = false;
            boolean far = action == MotionEvent.ACTION_UP && Math.abs(moved) >= dp(12) && moved > 0 == open;
            settle(far != open);
        }
        return true;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
