package com.fiskentra.app.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import com.fiskentra.app.weather.WindField;

import java.util.Random;

/**
 * Streaks that drift with the wind over the map, coloured by its speed. They live in map coordinates, so they stay
 * in place while the map moves. Touches pass through to the map.
 */
final class WindFlowView extends View {
    /** Upper limits in m/s of the colours below. */
    private static final double[] SPEEDS = {2, 5, 8, 11, 15};
    private static final int[] COLORS = {0xffbfe6ff, 0xff35dfd1, 0xff9be15d, 0xffffd84d, 0xffff9445, 0xffff5a5f};
    private static final int TAIL = 10, STEPS_PER_TAIL = 3, FADES = 3, MAX_STREAKS = 260;
    private static final long FRAME_MILLIS = 33;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();
    private final float density = getResources().getDisplayMetrics().density;
    /** Per streak the head and TAIL older places, as x and y of the Mercator square from 0 to 1. */
    private final double[] places = new double[MAX_STREAKS * (TAIL + 1) * 2];
    private final int[] filled = new int[MAX_STREAKS], age = new int[MAX_STREAKS], life = new int[MAX_STREAKS];
    private final int[] color = new int[MAX_STREAKS];
    private final float[][] lines = new float[COLORS.length * FADES][MAX_STREAKS * TAIL * 4];
    private final int[] used = new int[COLORS.length * FADES];
    private final double[] wind = new double[2], spot = new double[2];
    private final Runnable nextFrame = this::frame;

    private WindField field;
    private boolean camera, moving, animated, visible;
    private double centerX, centerY, scale, sin, cos;
    private float anchorX, anchorY, zoom, trailZoom;
    private int step;

    WindFlowView(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        // Round ends would show as beads where translucent parts of a tail meet.
        paint.setStrokeCap(Paint.Cap.BUTT);
    }

    void setField(WindField value) {
        if (field == value) return;
        boolean first = field == null;
        field = value;
        if (first) restart();
        schedule();
        invalidate();
    }

    /** The anchor is where the camera target appears on screen; map padding moves it away from the middle. */
    void setCamera(double latitude, double longitude, float zoom, float bearing, float anchorX, float anchorY) {
        centerX = longitude / 360 + .5;
        centerY = mercator(latitude);
        scale = 256 * density * Math.pow(2, zoom);
        sin = Math.sin(Math.toRadians(bearing));
        cos = Math.cos(Math.toRadians(bearing));
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.zoom = zoom;
        // The length of a tail is right only near the zoom at which it was drawn.
        if (!camera || Math.abs(zoom - trailZoom) > .4f) restart();
        camera = true;
        schedule();
        invalidate();
    }

    /** South, west, north and east of the screen; the east may exceed 180. Null before the map is ready. */
    double[] visibleArea() {
        if (!camera || getWidth() == 0 || getHeight() == 0) return null;
        double left = Double.MAX_VALUE, right = -Double.MAX_VALUE, top = Double.MAX_VALUE, bottom = -Double.MAX_VALUE;
        for (int corner = 0; corner < 4; corner++) {
            place(corner % 2 * getWidth(), corner / 2 * getHeight());
            left = Math.min(left, spot[0]);
            right = Math.max(right, spot[0]);
            top = Math.min(top, spot[1]);
            bottom = Math.max(bottom, spot[1]);
        }
        return new double[]{latitude(Math.min(1, bottom)), (left - .5) * 360, latitude(Math.max(0, top)), (right - .5) * 360};
    }

    private void restart() {
        trailZoom = zoom;
        java.util.Arrays.fill(life, 0);
    }

    private void schedule() {
        boolean run = field != null && camera && visible;
        if (run == moving) return;
        moving = run;
        removeCallbacks(nextFrame);
        if (run) {
            // Off when the user removed animations; the battery saver does this too.
            animated = ValueAnimator.areAnimatorsEnabled();
            postOnAnimation(nextFrame);
        }
    }

    private void frame() {
        if (!moving) return;
        if (animated) {
            advance();
            postOnAnimationDelayed(nextFrame, FRAME_MILLIS);
        }
        invalidate();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) { restart(); }
    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        this.visible = visible;
        schedule();
    }
    @Override protected void onDetachedFromWindow() {
        moving = false;
        removeCallbacks(nextFrame);
        super.onDetachedFromWindow();
    }

    private int streaks() {
        return Math.min(MAX_STREAKS, Math.round(getWidth() * (float) getHeight() / (density * density * 1500)));
    }

    private void advance() {
        step++;
        for (int i = 0, count = streaks(); i < count; i++) {
            if (life[i] == 0 && !place(i) || age[i]++ >= life[i]) { life[i] = 0; continue; }
            int head = i * (TAIL + 1) * 2;
            double x = places[head], y = places[head + 1];
            if (!field.sample(latitude(y), (x - .5) * 360, wind)) { life[i] = 0; continue; }
            double speed = Math.hypot(wind[0], wind[1]);
            color[i] = color(speed);
            if (step % STEPS_PER_TAIL == 0 || filled[i] == 0) {
                System.arraycopy(places, head, places, head + 2, TAIL * 2);
                filled[i] = Math.min(TAIL, filled[i] + 1);
            }
            if (speed < .1) continue;
            // Shown much faster than real, so that a breeze is visible at every zoom.
            double distance = density * (8 + 7 * Math.min(speed, 16)) * FRAME_MILLIS / 1000 / scale / speed;
            places[head] = x + wind[0] * distance;
            places[head + 1] = y - wind[1] * distance;
        }
    }

    /** Starts a streak at a random place on the screen. */
    private boolean place(int streak) {
        place(random.nextFloat() * getWidth(), random.nextFloat() * getHeight());
        if (spot[1] <= 0 || spot[1] >= 1 || !field.sample(latitude(spot[1]), (spot[0] - .5) * 360, wind)) return false;
        int head = streak * (TAIL + 1) * 2;
        places[head] = spot[0];
        places[head + 1] = spot[1];
        filled[streak] = 0;
        age[streak] = 0;
        life[streak] = 50 + random.nextInt(70);
        return true;
    }

    private void place(double screenX, double screenY) {
        double dx = (screenX - anchorX) / scale, dy = (screenY - anchorY) / scale;
        spot[0] = centerX + dx * cos - dy * sin;
        spot[1] = centerY + dx * sin + dy * cos;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (field == null || !camera) return;
        if (!animated) { drawArrows(canvas); return; }
        java.util.Arrays.fill(used, 0);
        for (int i = 0, count = streaks(); i < count; i++) {
            if (life[i] == 0) continue;
            int head = i * (TAIL + 1) * 2;
            float x = screenX(places[head], places[head + 1]), y = screenY(places[head], places[head + 1]);
            // Appears and vanishes softly.
            float presence = Math.min(1, Math.min(age[i], life[i] - age[i]) / 12f);
            for (int part = 1; part <= filled[i]; part++) {
                double px = places[head + part * 2], py = places[head + part * 2 + 1];
                float oldX = screenX(px, py), oldY = screenY(px, py);
                int fade = (int) (presence * (1 - (part - 1f) / TAIL) * FADES);
                if (fade > 0 || presence > .3f) {
                    int bucket = color[i] * FADES + Math.min(FADES - 1, fade);
                    float[] target = lines[bucket];
                    int at = used[bucket];
                    target[at] = x; target[at + 1] = y; target[at + 2] = oldX; target[at + 3] = oldY;
                    used[bucket] = at + 4;
                }
                x = oldX;
                y = oldY;
            }
        }
        // The dark edge keeps light streaks readable on a light map.
        for (int edge = 1; edge >= 0; edge--) {
            for (int bucket = 0; bucket < lines.length; bucket++) {
                if (used[bucket] == 0) continue;
                int alpha = (bucket % FADES + 1) * 255 / FADES;
                paint.setStrokeWidth(density * (edge == 1 ? 3.4f : 1.9f));
                paint.setColor(edge == 1 ? alpha / 2 << 24 | 0x001e2e : alpha << 24 | COLORS[bucket / FADES] & 0xffffff);
                canvas.drawLines(lines[bucket], 0, used[bucket], paint);
            }
        }
    }

    /** Still arrows for phones with animations turned off. */
    private void drawArrows(Canvas canvas) {
        float gap = density * 64, length = density * 11, tip = density * 5;
        for (float y = gap / 2; y < getHeight(); y += gap) {
            for (float x = gap / 2; x < getWidth(); x += gap) {
                place(x, y);
                if (!field.sample(latitude(spot[1]), (spot[0] - .5) * 360, wind)) continue;
                double speed = Math.hypot(wind[0], wind[1]);
                if (speed < .1) continue;
                float dx = (float) ((wind[0] * cos - wind[1] * sin) / speed), dy = (float) ((-wind[0] * sin - wind[1] * cos) / speed);
                float endX = x + dx * length, endY = y + dy * length;
                for (int edge = 1; edge >= 0; edge--) {
                    paint.setStrokeWidth(density * (edge == 1 ? 4 : 2));
                    paint.setColor(edge == 1 ? 0x99001e2e : COLORS[color(speed)]);
                    canvas.drawLine(x - dx * length, y - dy * length, endX, endY, paint);
                    canvas.drawLine(endX, endY, endX - (dx + dy) * tip, endY - (dy - dx) * tip, paint);
                    canvas.drawLine(endX, endY, endX - (dx - dy) * tip, endY - (dy + dx) * tip, paint);
                }
            }
        }
    }

    private float screenX(double x, double y) { return anchorX + (float) (((x - centerX) * cos + (y - centerY) * sin) * scale); }
    private float screenY(double x, double y) { return anchorY + (float) (((y - centerY) * cos - (x - centerX) * sin) * scale); }

    private static int color(double speed) {
        int index = 0;
        while (index < SPEEDS.length && speed >= SPEEDS[index]) index++;
        return index;
    }
    private static double mercator(double latitude) {
        double s = Math.sin(Math.toRadians(latitude));
        return .5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI);
    }
    private static double latitude(double y) { return Math.toDegrees(Math.atan(Math.sinh(Math.PI * (1 - 2 * y)))); }
}
