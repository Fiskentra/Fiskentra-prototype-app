package com.fiskentra.app.ui;

import android.graphics.*;

import com.fiskentra.app.model.MapCameraPolicy;

/**
 * The position of the user on the map: an arrow in a compass ring.
 * The ring and its N and S follow the map. The arrow, the dashed line and the label follow the course or the phone.
 */
final class PositionCompass {
    private static final float RING = 44, LETTER = 31, LINE_FROM = 19, LINE_TO = 76, LABEL = 87;
    private static final int CASING = 0xcc101210;
    private final float density;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private final DashPathEffect dash;

    PositionCompass(float density) {
        this.density = density;
        dash = new DashPathEffect(new float[]{dp(5.5f), dp(4)}, 0);
        arrow.moveTo(0, -dp(16)); arrow.lineTo(dp(11), dp(12)); arrow.lineTo(0, dp(6.5f)); arrow.lineTo(-dp(11), dp(12)); arrow.close();
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    /** Pass NaN as the heading when no reliable direction is known: a dot replaces the arrow. Without the ring only the arrow or dot is drawn. */
    void draw(Canvas c, float x, float y, float mapBearing, double heading, boolean live, boolean ring) {
        c.save();
        c.translate(x, y);
        paint.setStyle(Paint.Style.STROKE);
        for (int pass = 0; ring && pass < 2; pass++) {
            boolean casing = pass == 0;
            paint.setColor(casing ? CASING : live ? Color.WHITE : 0xffb0b0b0);
            paint.setStrokeWidth(dp(casing ? 4 : 1.8f));
            c.drawCircle(0, 0, dp(RING), paint);
            c.save();
            c.rotate(-mapBearing);
            for (int i = 0; i < 12; i++) {
                boolean main = i % 3 == 0;
                paint.setStrokeWidth(dp((main ? 1.8f : 1.2f) + (casing ? 2 : 0)));
                c.drawLine(0, -dp(RING), 0, -dp(main ? RING - 6 : RING - 4), paint);
                c.rotate(30);
            }
            c.restore();
        }
        boolean directed = live && Double.isFinite(heading);
        float turn = (float) heading - mapBearing;
        if (directed && ring) {
            c.save();
            c.rotate(turn);
            paint.setPathEffect(dash);
            paint.setColor(CASING); paint.setStrokeWidth(dp(4)); c.drawLine(0, -dp(LINE_FROM), 0, -dp(LINE_TO), paint);
            paint.setColor(Color.WHITE); paint.setStrokeWidth(dp(2)); c.drawLine(0, -dp(LINE_FROM), 0, -dp(LINE_TO), paint);
            paint.setPathEffect(null);
            c.restore();
        }
        // Over the line, so that they stay readable when the user faces north or south.
        if (ring) {
            letter(c, "N", -mapBearing, Palette.NORTH);
            letter(c, "S", 180 - mapBearing, Palette.SOUTH);
        }

        int fill = live ? Palette.ACCENT : 0xff778899;
        c.save();
        if (directed) c.rotate(turn);
        for (int pass = 0; pass < 3; pass++) {
            paint.setStyle(pass < 2 ? Paint.Style.STROKE : Paint.Style.FILL);
            paint.setStrokeWidth(dp(pass == 0 ? 6 : 3.5f));
            paint.setColor(pass == 0 ? CASING : pass == 1 ? Color.WHITE : fill);
            if (directed) c.drawPath(arrow, paint); else c.drawCircle(0, 0, dp(8), paint);
        }
        c.restore();
        if (directed && ring) label(c, MapCameraPolicy.directionLabel(heading), Math.toRadians(turn));
        c.restore();
    }

    private void letter(Canvas c, String text, double degrees, int color) {
        double angle = Math.toRadians(degrees);
        float x = (float) Math.sin(angle) * dp(LETTER), y = (float) -Math.cos(angle) * dp(LETTER) + dp(4.7f);
        paint.setTextSize(dp(13));
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(3)); paint.setColor(CASING); c.drawText(text, x, y, paint);
        paint.setStyle(Paint.Style.FILL); paint.setColor(color); c.drawText(text, x, y, paint);
    }

    /** Black without a background; the thin white outline keeps it readable on dark water. */
    private void label(Canvas c, String text, double angle) {
        paint.setTextSize(dp(15));
        // A wide text needs more room beside the ring than above it.
        double distance = dp(LABEL) + Math.abs(Math.sin(angle)) * Math.max(0, paint.measureText(text) / 2 - dp(8));
        float x = (float) (Math.sin(angle) * distance), y = (float) (-Math.cos(angle) * distance) + dp(5.4f);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(3)); paint.setColor(Color.WHITE); c.drawText(text, x, y, paint);
        paint.setStyle(Paint.Style.FILL); paint.setColor(Color.BLACK); c.drawText(text, x, y, paint);
    }

    private float dp(float value) { return value * density; }
}
