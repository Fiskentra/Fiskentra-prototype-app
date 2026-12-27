package com.fiskentra.app.ui;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** A small battery filled to its level; red when it is time to replace it. */
final class BatteryIcon extends View {
    static final int LOW = 20;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int percent;

    BatteryIcon(Context context) { super(context); }

    void setPercent(int value) { percent = value; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float dp = getResources().getDisplayMetrics().density, line = dp;
        // A dark plate just behind the battery keeps it readable straight on the map.
        paint.setStyle(Paint.Style.FILL); paint.setColor(Palette.OUTLINE);
        c.drawRoundRect(0, 0, getWidth() - 2 * dp, getHeight(), 3 * dp, 3 * dp, paint);
        c.drawRoundRect(getWidth() - 4 * dp, getHeight() * .2f, getWidth(), getHeight() * .8f, 1.5f * dp, 1.5f * dp, paint);
        c.save(); c.translate(dp, dp);
        float width = getWidth() - 2 * dp, right = width - 2 * dp, bottom = getHeight() - 2 * dp;
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(line); paint.setColor(percent <= LOW ? Palette.ALERT : Palette.INK);
        c.drawRoundRect(line / 2, line / 2, right - line / 2, bottom - line / 2, 2 * dp, 2 * dp, paint);
        paint.setStyle(Paint.Style.FILL);
        c.drawRoundRect(right + .5f * dp, bottom * .3f, width, bottom * .7f, dp, dp, paint);
        paint.setColor(percent <= LOW ? Palette.ALERT : Palette.ACCENT);
        float inset = line + .8f * dp, level = Math.max(1.5f * dp, (right - 2 * inset) * percent / 100f);
        if (percent > 0) c.drawRoundRect(inset, inset, inset + level, bottom - inset, .6f * dp, .6f * dp, paint);
        c.restore();
    }
}
