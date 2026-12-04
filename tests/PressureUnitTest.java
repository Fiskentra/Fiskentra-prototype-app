package com.fiskentra.app.weather;

public final class PressureUnitTest {
    private static int checks;

    public static void main(String[] args) {
        check(PressureUnit.HPA.format(1030.4).equals("1030 hPa"), "hPa format");
        check(PressureUnit.MMHG.format(1013.25).equals("760 mmHg"), "standard atmosphere is 760 mmHg");
        check(PressureUnit.MMHG.format(1030).equals("773 mmHg"), "1030 hPa in mmHg");
        check(PressureUnit.INHG.format(1013.25).equals("29.92 inHg"), "standard atmosphere is 29.92 inHg");
        check(PressureUnit.MMHG.format(Double.NaN).equals("—") && PressureUnit.HPA.format(0).equals("—"), "missing value");
        check(PressureUnit.HPA.formatDelta(-2.5).equals("-2.5 hPa"), "hPa delta");
        check(PressureUnit.MMHG.formatDelta(4).equals("+3.0 mmHg"), "mmHg delta");
        check(PressureUnit.INHG.formatDelta(1).equals("+0.030 inHg"), "inHg delta");
        check(PressureUnit.MMHG.formatDelta(0).equals("0 mmHg"), "no change");
        check(PressureUnit.MMHG.formatDelta(Double.NaN).equals("—"), "unknown change");

        check(PressureUnit.parse("MMHG", PressureUnit.HPA) == PressureUnit.MMHG, "stored unit");
        check(PressureUnit.parse("", PressureUnit.INHG) == PressureUnit.INHG, "empty uses fallback");
        check(PressureUnit.parse("bar", PressureUnit.HPA) == PressureUnit.HPA, "unknown uses fallback");

        checkRange(1006, 1036, 5, 1005, 1045);
        checkRange(755, 777, 5, 755, 785);
        checkRange(1020, 1021, 5, 1015, 1025);
        checkRange(29.71, 30.58, 0.1, 29.7, 30.7);
        checkRange(1010, 1020, 5, 1010, 1020);
        check(PressureUnit.axisRange(Double.NaN, 1, 5) == null, "no range without data");
        System.out.println("PressureUnit: " + checks + " checks passed");
    }

    private static void checkRange(double min, double max, double step, double low, double high) {
        double[] range = PressureUnit.axisRange(min, max, step);
        check(range != null && Math.abs(range[0] - low) < 1e-6 && Math.abs(range[1] - high) < 1e-6,
                "axis " + min + ".." + max + " -> " + (range == null ? "null" : range[0] + ".." + range[1]));
        double steps = (range[1] - range[0]) / step;
        check(Math.abs(steps - Math.round(steps)) < 1e-6 && Math.round(steps) % 2 == 0 && range[0] <= min
                && range[1] >= max, "even whole steps that cover the data");
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }
}
