package com.fiskentra.app.model;

/** Hue 0–360, saturation and brightness 0–1. Free of Android classes, so the tests can run it. */
public final class HsvColor {
    private HsvColor() { }

    /** Always opaque, so the result is never 0, which stands for the colour of the point type. */
    public static int toColor(float hue, float saturation, float value) {
        float h = ((hue % 360) + 360) % 360, s = unit(saturation), v = unit(value);
        return 0xff000000 | channel(5, h, s, v) << 16 | channel(3, h, s, v) << 8 | channel(1, h, s, v);
    }

    private static int channel(int n, float h, float s, float v) {
        float k = (n + h / 60) % 6;
        return Math.round(255 * (v - v * s * Math.max(0, Math.min(1, Math.min(k, 4 - k)))));
    }

    /** {hue, saturation, brightness}; a gray has hue 0. */
    public static float[] fromColor(int color) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        int max = Math.max(r, Math.max(g, b)), range = max - Math.min(r, Math.min(g, b));
        float hue = 0;
        if (range > 0) {
            if (max == r) hue = 60f * (g - b) / range;
            else if (max == g) hue = 120 + 60f * (b - r) / range;
            else hue = 240 + 60f * (r - g) / range;
            if (hue < 0) hue += 360;
        }
        return new float[]{hue, max == 0 ? 0 : range / (float) max, max / 255f};
    }

    private static float unit(float value) { return Math.max(0, Math.min(1, value)); }
}
