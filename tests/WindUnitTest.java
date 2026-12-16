package com.fiskentra.app.weather;

public final class WindUnitTest {
    private static int checks;

    public static void main(String[] args) {
        check(WindUnit.KMH.format(18).equals("18 km/h"), "km/h format");
        check(WindUnit.MS.format(18).equals("5 m/s"), "18 km/h is 5 m/s");
        check(WindUnit.MS.format(50).equals("14 m/s"), "near gale in m/s");
        check(WindUnit.MPH.format(100).equals("62 mph"), "mph format");
        check(WindUnit.MS.format(0).equals("0 m/s"), "calm is a value");
        check(WindUnit.MS.format(Double.NaN).equals("\u2014") && WindUnit.KMH.format(-1).equals("\u2014"), "missing value");
        check(Math.abs(WindUnit.MS.fromKmh(36) - 10) < 1e-9, "exact conversion");

        check(WindUnit.parse("MS", WindUnit.KMH) == WindUnit.MS, "stored unit");
        check(WindUnit.parse("", WindUnit.MPH) == WindUnit.MPH, "empty uses fallback");
        check(WindUnit.parse("knots", WindUnit.KMH) == WindUnit.KMH, "unknown uses fallback");

        check(WindUnit.KMH.axisMax(3) == 10 && WindUnit.KMH.axisMax(31) == 40, "km/h axis as before");
        check(WindUnit.MS.axisMax(2.2) == 4 && WindUnit.MS.axisMax(8) == 8 && WindUnit.MS.axisMax(8.1) == 12, "m/s axis");
        System.out.println("WindUnit: " + checks + " checks passed");
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }
}
