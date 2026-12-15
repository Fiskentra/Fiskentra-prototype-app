package com.fiskentra.app.weather;

/** Display units for wind on the forecast page. Forecast data and bite scores stay in km/h. */
public enum WindUnit {
    KMH("km/h", "km/h (kilometres per hour)", 1, 10),
    MS("m/s", "m/s (metres per second)", 1 / 3.6, 4),
    MPH("mph", "mph (miles per hour)", 0.621371, 10);

    public final String symbol;
    public final String label;
    private final double perKmh;
    private final double axisStep;

    WindUnit(String symbol, String label, double perKmh, double axisStep) {
        this.symbol = symbol;
        this.label = label;
        this.perKmh = perKmh;
        this.axisStep = axisStep;
    }

    public double fromKmh(double kmh) {
        return kmh * perKmh;
    }

    /** "18 km/h", "5 m/s", "11 mph", or "—" for a missing or invalid value. */
    public String format(double kmh) {
        if (!Double.isFinite(kmh) || kmh < 0) return "—";
        return Math.round(fromKmh(kmh)) + " " + symbol;
    }

    /** Round chart top at or above {@code max} (in this unit), whose half is a whole number too. */
    public double axisMax(double max) {
        return Math.max(axisStep, Math.ceil(max / axisStep) * axisStep);
    }

    /** Stored name to unit; {@code fallback} for an unknown or empty name. */
    public static WindUnit parse(String name, WindUnit fallback) {
        if (name != null) {
            for (WindUnit unit : values()) if (unit.name().equals(name)) return unit;
        }
        return fallback;
    }
}
