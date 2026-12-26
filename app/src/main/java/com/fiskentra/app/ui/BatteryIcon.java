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
        float dp = getResources().getDisplayMetrics().density, line = 1.3f * dp;
        float right = getWidth() - 2.5f * dp, bottom = getHeight();
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(line); paint.setColor(percent <= LOW ? Palette.ALERT : Palette.INK);
        c.drawRoundRect(line / 2, line / 2, right - line / 2, bottom - line / 2, 2.5f * dp, 2.5f * dp, paint);
        paint.setStyle(Paint.Style.FILL);
        c.drawRoundRect(right + .5f * dp, bottom * .3f, getWidth(), bottom * .7f, dp, dp, paint);
        paint.setColor(percent <= LOW ? Palette.ALERT : Palette.ACCENT);
        float inset = line + dp, width = Math.max(1.5f * dp, (right - 2 * inset) * percent / 100f);
        if (percent > 0) c.drawRoundRect(inset, inset, inset + width, bottom - inset, dp, dp, paint);
    }
}
