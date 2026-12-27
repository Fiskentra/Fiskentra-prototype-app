package com.fiskentra.app.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Round distances for the scale bar and the distance ring. */
public final class MapScalePolicy {
    private static final double METERS_PER_DP_AT_ZOOM_0 = 156543.03392, FOOT = 0.3048, MILE = 1609.344;

    public static final class Scale {
        public final double widthDp;
        public final String label;
        Scale(double widthDp, String label) { this.widthDp = widthDp; this.label = label; }
    }

    private MapScalePolicy() { }

    /** Rounds down to 1, 2 or 5 times a power of ten. */
    public static double niceDistance(double value) {
        if (!(value > 0) || !Double.isFinite(value)) return 0;
        double power = Math.pow(10, Math.floor(Math.log10(value))), factor = value / power;
        return (factor >= 5 ? 5 : factor >= 2 ? 2 : 1) * power;
    }

    /** Closer steps than niceDistance, so that the bar never gets shorter than two thirds of its room. */
    private static double closeStep(double value) {
        double power = Math.pow(10, Math.floor(Math.log10(value))), step = 1;
        for (double next : new double[]{1.5, 2, 3, 4, 6, 8}) if (value / power >= next) step = next;
        return step * power;
    }

    public static String number(double value) {
        if (Math.abs(value - Math.rint(value)) < 1e-9) return String.valueOf(Math.round(value));
        return new BigDecimal(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /** The longest round distance that fits into maxWidthDp, or null when the map position is unknown. */
    public static Scale scale(double latitude, double zoom, double maxWidthDp, boolean imperial) {
        double metersPerDp = METERS_PER_DP_AT_ZOOM_0 * Math.cos(Math.toRadians(latitude)) / Math.pow(2, zoom);
        double widest = metersPerDp * maxWidthDp;
        if (!(widest > 0) || !Double.isFinite(widest)) return null;
        double unit = imperial ? widest < MILE ? FOOT : MILE : widest < 1000 ? 1 : 1000;
        double round = closeStep(widest / unit);
        String name = unit == FOOT ? " ft" : unit == MILE ? " mi" : unit == 1 ? " m" : " km";
        return new Scale(round * unit / metersPerDp, number(round) + name);
    }
}
