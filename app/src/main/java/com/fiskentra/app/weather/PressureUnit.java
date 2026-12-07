package com.fiskentra.app.weather;

import java.util.Locale;

/** Display units for atmospheric pressure. Forecast data stays in hPa. */
public enum PressureUnit {
    HPA("hPa", "hPa (hectopascals)", 1, 0, 5),
    MMHG("mmHg", "mmHg (millimetres of mercury)", 0.750062, 0, 5),
    INHG("inHg", "inHg (inches of mercury)", 0.0295300, 2, 0.1);

    public final String symbol;
    public final String label;
    private final double perHpa;
    private final int decimals;
    /** Grid step for charts in this unit. */
    public final double axisStep;

    PressureUnit(String symbol, String label, double perHpa, int decimals, double axisStep) {
        this.symbol = symbol;
        this.label = label;
        this.perHpa = perHpa;
        this.decimals = decimals;
        this.axisStep = axisStep;
    }

    public double fromHpa(double hpa) {
        return hpa * perHpa;
    }

    /** "1030 hPa", "773 mmHg", "30.42 inHg", or "—" for a missing or invalid value. */
    public String format(double hpa) {
        if (!Double.isFinite(hpa) || hpa <= 0) return "—";
        return number(fromHpa(hpa), decimals) + " " + symbol;
    }

    /** Signed change with one more decimal than {@link #format}, e.g. "+0.8 mmHg". */
    public String formatDelta(double hpa) {
        if (!Double.isFinite(hpa)) return "—";
        if (hpa == 0) return "0 " + symbol;
        return String.format(Locale.US, "%+." + (decimals + 1) + "f", fromHpa(hpa)) + " " + symbol;
    }

    /** Axis label without the unit. */
    public String axisLabel(double value) {
        return number(value, decimals);
    }

    /** Stored name to unit; {@code fallback} for an unknown or empty name. */
    public static PressureUnit parse(String name, PressureUnit fallback) {
        if (name != null) {
            for (PressureUnit unit : values()) if (unit.name().equals(name)) return unit;
        }
        return fallback;
    }

    /**
     * Round axis bounds around [min, max] in display units: multiples of {@code step}, at least two
     * steps apart and an even number of steps so the middle grid line is also a multiple.
     */
    public static double[] axisRange(double min, double max, double step) {
        if (!Double.isFinite(min) || !Double.isFinite(max) || step <= 0 || max < min) return null;
        long low = (long) Math.floor(min / step + 1e-9), high = (long) Math.ceil(max / step - 1e-9);
        if (high - low < 2) {
            long middle = Math.round((min + max) / 2 / step);
            low = middle - 1;
            high = middle + 1;
        }
        if ((high - low) % 2 != 0) high++;
        return new double[]{low * step, high * step};
    }

    private static String number(double value, int decimals) {
        return decimals == 0 ? String.valueOf(Math.round(value)) : String.format(Locale.US, "%." + decimals + "f", value);
    }
}
