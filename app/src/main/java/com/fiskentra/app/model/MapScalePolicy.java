package com.fiskentra.app.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Round distances for the scale bar and the distance ring. */
public final class MapScalePolicy {
    private static final double METERS_PER_DP_AT_ZOOM_0 = 156543.03392, FOOT = 0.3048, MILE = 1609.344;

    /** Marks at round distances; the first one is zero. */
    public static final class Ruler {
        public final double stepDp;
        private final double step;
        private final boolean miles, feet;
        Ruler(double stepDp, double step, boolean feet, boolean miles) {
            this.stepDp = stepDp; this.step = step; this.feet = feet; this.miles = miles;
        }
        public String label(int mark) {
            double value = step * mark;
            if (mark == 0) return "0";
            if (feet) return number(value) + " ft";
            if (miles) return number(value) + " mi";
            return value < 1000 ? number(value) + " m" : number(value / 1000) + " km";
        }
    }

    private MapScalePolicy() { }

    /** Rounds down to 1, 2 or 5 times a power of ten. */
    public static double niceDistance(double value) {
        if (!(value > 0) || !Double.isFinite(value)) return 0;
        double power = Math.pow(10, Math.floor(Math.log10(value))), factor = value / power;
        return (factor >= 5 ? 5 : factor >= 2 ? 2 : 1) * power;
    }

    public static String number(double value) {
        if (Math.abs(value - Math.rint(value)) < 1e-9) return String.valueOf(Math.round(value));
        return new BigDecimal(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /** The smallest round step at least minStepDp wide, or null when the map position is unknown. */
    public static Ruler ruler(double latitude, double zoom, double minStepDp, boolean imperial) {
        double metersPerDp = METERS_PER_DP_AT_ZOOM_0 * Math.cos(Math.toRadians(latitude)) / Math.pow(2, zoom);
        double least = metersPerDp * minStepDp;
        if (!(least > 0) || !Double.isFinite(least)) return null;
        boolean feet = imperial && niceAtLeast(least / FOOT) <= 1000;
        double unit = feet ? FOOT : imperial ? MILE : 1, step = niceAtLeast(least / unit);
        return new Ruler(step * unit / metersPerDp, step, feet, imperial && !feet);
    }

    /** Rounds up to 1, 2 or 5 times a power of ten. */
    private static double niceAtLeast(double value) {
        double power = Math.pow(10, Math.floor(Math.log10(value))), factor = value / power;
        return (factor <= 1 ? 1 : factor <= 2 ? 2 : factor <= 5 ? 5 : 10) * power;
    }
}
