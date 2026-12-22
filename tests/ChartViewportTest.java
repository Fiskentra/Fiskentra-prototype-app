package com.fiskentra.app.weather;

public final class ChartViewportTest {
    private static int checks;
    private static final long H = ChartViewport.HOUR;

    public static void main(String[] args) {
        // 16 days of data, 5 days shown first.
        ChartViewport view = new ChartViewport(0, 384 * H, 0, 120 * H);
        check(view.start() == 0 && view.span() == 120 * H, "first window kept");
        view.zoom(2, 0.5);
        check(view.span() == 60 * H && view.start() == 30 * H, "zoom in around the middle");
        view.zoom(2, 0);
        check(view.span() == 30 * H && view.start() == 30 * H, "left edge stays under the fingers");
        for (int i = 0; i < 20; i++) view.zoom(3, 0.5);
        check(view.span() == ChartViewport.MIN_SPAN, "closest zoom is six hours");
        for (int i = 0; i < 20; i++) view.zoom(0.3, 0.5);
        check(view.start() == 0 && view.end() == 384 * H, "widest zoom is all the data");
        view.set(0, 48 * H);
        view.pan(-10 * H);
        check(view.start() == 0 && view.span() == 48 * H, "cannot drag before the data");
        view.pan(1000 * H);
        check(view.end() == 384 * H && view.span() == 48 * H, "cannot drag past the data");
        view.zoom(Double.NaN, 0.5);
        check(view.span() == 48 * H, "bad zoom factor ignored");
        ChartViewport small = new ChartViewport(0, 3 * H, 0, 3 * H);
        check(small.span() == 3 * H, "short data shows all of it");

        check(ChartViewport.timeStep(6 * H, 6) == H, "hourly labels close up");
        check(ChartViewport.timeStep(24 * H, 6) == 6 * H, "six-hour labels for a day");
        check(ChartViewport.timeStep(120 * H, 6) == 24 * H, "daily labels for five days");
        check(ChartViewport.timeStep(336 * H, 7) == 48 * H, "two-day labels for two weeks");

        check(ChartViewport.timeStep(37 * 24 * H, 5) == 168 * H, "weekly labels for the river");

        ChartViewport daily = new ChartViewport(0, 37 * 24 * H, 0, 37 * 24 * H, 5 * 24 * H);
        for (int i = 0; i < 20; i++) daily.zoom(3, 0.5);
        check(daily.span() == 5 * 24 * H, "own closest zoom for daily values");

        check(near(ChartViewport.niceStep(10, 5), 2), "step 2 for range 10");
        check(near(ChartViewport.niceStep(0.6, 5), 0.2), "step 0.2 for range 0.6");
        check(near(ChartViewport.niceStep(37, 5), 10), "step 10 for range 37");

        long[] times = {0, H, 2 * H, 3 * H, 4 * H, 5 * H};
        double[] temps = {-5, -2, 1, 8, 12, 30};
        double[] all = ChartViewport.valueAxis(times, temps, 0, 5 * H, 4, 5);
        check(all[0] <= -5 && all[1] >= 30, "axis covers all values");
        double[] part = ChartViewport.valueAxis(times, temps, 2 * H, 3 * H, 4, 5);
        check(part[0] <= -2 && part[1] >= 12 && part[1] < 30, "axis fits the window and its edge points");
        double[] flat = ChartViewport.valueAxis(new long[]{0, H}, new double[]{1013, 1013}, 0, H, 4, 5);
        check(flat[1] - flat[0] >= 4, "flat stretch keeps the minimum range");
        double steps = (all[1] - all[0]) / all[2];
        check(Math.abs(steps - Math.round(steps)) < 1e-6, "whole steps");
        check(ChartViewport.valueAxis(times, new double[]{Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN,
                Double.NaN}, 0, 5 * H, 4, 5) == null, "no axis without data");
        check(ChartViewport.valueAxis(times, temps, 100 * H, 110 * H, 4, 5) == null, "no axis outside the data");

        double[] calm = ChartViewport.valueAxis(times, new double[]{0, 1, 1, 0, 1, 0}, null, 0, 5 * H, 10, 5, 0, Double.NaN);
        check(near(calm[0], 0) && calm[1] >= 10, "calm wind never shows a negative scale");
        double[] gusts = ChartViewport.valueAxis(times, new double[]{5, 6, 5, 6, 5, 6}, new double[]{20, 30, 41, 30, 20, 20},
                0, 5 * H, 10, 5, 0, Double.NaN);
        check(gusts[0] <= 5 && gusts[1] >= 41, "axis covers the second line");
        double[] cloudy = ChartViewport.valueAxis(times, new double[]{100, 98, 100, 97, 100, 99}, null, 0, 5 * H, 20, 5, 0, 100);
        check(near(cloudy[1], 100) && cloudy[0] <= 80 && cloudy[0] >= 0, "percent stops at 100");
        double[] storm = ChartViewport.valueAxis(times, new double[]{0, 9, 9, 5, 1, 0}, null, 0, 5 * H, 3, 5, 0, 9);
        check(near(storm[0], 0) && near(storm[1], 9), "Kp stays within 0 to 9");
        check(ChartViewport.valueAxis(times, new double[]{Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN,
                Double.NaN}, temps, 0, 5 * H, 4, 5, Double.NaN, Double.NaN) != null, "second line alone still has an axis");

        long[] blocks = {0, 3 * H, 9 * H};
        check(ChartViewport.block(blocks, 3 * H, 2 * H) == 0 && ChartViewport.block(blocks, 3 * H, 3 * H) == 1, "block at a time");
        check(ChartViewport.block(blocks, 3 * H, 7 * H) == -1 && ChartViewport.block(blocks, 3 * H, 12 * H) == -1
                && ChartViewport.block(blocks, 3 * H, -H) == -1, "no block in a gap or outside");
        check(ChartViewport.nearest(times, temps, 2 * H + H / 3) == 2, "nearest point");
        check(ChartViewport.nearest(times, new double[]{1, Double.NaN, Double.NaN, 4, 5, 6}, H) == 0, "skips missing values");
        System.out.println("ChartViewport: " + checks + " checks passed");
    }

    private static boolean near(double a, double b) { return Math.abs(a - b) < 1e-9; }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }
}
