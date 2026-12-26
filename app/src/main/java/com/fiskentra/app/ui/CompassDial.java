package com.fiskentra.app.ui;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/**
 * Compass of the map: the red needle points to its north, the blue one to its south, and both turn with the map.
 * It does not use the magnetic sensor, which metal and electronics nearby lead astray.
 * An amber mark on the rim shows the direction of the destination.
 */
final class CompassDial extends View {
    private static final int NORTH = Palette.NORTH, SOUTH = Palette.SOUTH, LETTERS = Palette.INK, TICKS = Palette.MUTED;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private double bearing, target = Double.NaN;

    CompassDial(Context context) { super(context); setClickable(true); describe(); }

    /** The direction at the top of the map. */
    void setMapBearing(double degrees) {
        if (!Double.isFinite(degrees) || degrees == bearing) return;
        bearing = degrees;
        describe();
        invalidate();
    }
    private void describe() {
        long degrees = Math.round(bearing) % 360;
        setContentDescription(degrees == 0 ? "Compass. North is at the top of the map."
                : "Compass. The top of the map is " + degrees + " degrees. Tap for north-up map.");
    }
    void setTarget(double value) { target = value; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float radius = Math.min(getWidth(), getHeight()) / 2f - 2;
        float turn = (float) -bearing;
        c.save();
        c.translate(getWidth() / 2f, getHeight() / 2f);
        paint.setStyle(Paint.Style.FILL); paint.setColor(Palette.PANEL); c.drawCircle(0, 0, radius, paint);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(radius * .03f); paint.setColor(Palette.LINE);
        c.drawCircle(0, 0, radius - radius * .015f, paint);

        c.save();
        c.rotate(turn);
        paint.setColor(TICKS);
        for (int i = 0; i < 24; i++) {
            c.drawLine(0, -radius * .94f, 0, -radius * (i % 6 == 0 ? .84f : .89f), paint);
            c.rotate(15);
        }
        paint.setStyle(Paint.Style.FILL);
        needle(c, radius, NORTH, 0xffc93a33);
        c.rotate(180);
        needle(c, radius, SOUTH, 0xff2b78cc);
        c.restore();
        paint.setColor(Palette.PANEL); c.drawCircle(0, 0, radius * .09f, paint);
        paint.setColor(LETTERS); c.drawCircle(0, 0, radius * .05f, paint);

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        letter(c, "N", turn, radius, .27f, NORTH);
        letter(c, "S", turn + 180, radius, .27f, SOUTH);
        letter(c, "E", turn + 90, radius, .21f, LETTERS);
        letter(c, "W", turn + 270, radius, .21f, LETTERS);

        if (Double.isFinite(target)) {
            c.rotate((float) (target - bearing));
            shape.rewind();
            shape.moveTo(0, -radius * .99f); shape.lineTo(-radius * .13f, -radius * .76f); shape.lineTo(radius * .13f, -radius * .76f); shape.close();
            paint.setColor(0xffffbc3e); c.drawPath(shape, paint);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(radius * .03f); paint.setColor(Palette.PANEL); c.drawPath(shape, paint);
        }
        c.restore();
    }

    /** Two halves in slightly different shades, like a real needle. */
    private void needle(Canvas c, float radius, int light, int dark) {
        for (int side = -1; side <= 1; side += 2) {
            shape.rewind();
            shape.moveTo(0, -radius * .53f); shape.lineTo(side * radius * .15f, 0); shape.lineTo(0, 0); shape.close();
            paint.setColor(side < 0 ? light : dark); c.drawPath(shape, paint);
        }
    }

    /** Letters move around the dial but stay upright. */
    private void letter(Canvas c, String text, double degrees, float radius, float size, int color) {
        double angle = Math.toRadians(degrees);
        paint.setTextSize(radius * size);
        paint.setColor(color);
        c.drawText(text, (float) Math.sin(angle) * radius * .69f, (float) -Math.cos(angle) * radius * .69f + radius * size * .36f, paint);
    }
}
