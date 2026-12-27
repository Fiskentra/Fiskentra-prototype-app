package com.fiskentra.app.model;

/** Camera input arbitration, independent of Android animations and sensor callbacks. */
public final class MapCameraPolicy {
    public enum Mode { FREE, FOLLOW_POSITION, FOLLOW_HEADING }
    private Mode mode = Mode.FREE;
    private boolean course;
    private boolean orientationAvailable;
    private double stable = Double.NaN;
    public static final long HEADING_MAX_AGE_MILLIS = 3000;
    public boolean orientationAvailable() { return orientationAvailable; }
    public static boolean sensorFresh(long sampledAt,long now) { return sampledAt>0 && now>=sampledAt && now-sampledAt<=HEADING_MAX_AGE_MILLIS; }
    public Mode mode() { return mode; }
    public void restore(String value) { try { mode=Mode.valueOf(value); } catch(Exception e) { mode=Mode.FREE; } }
    public void gesture() { mode=Mode.FREE; }
    public void locate(boolean headingAvailable) {
        mode=mode==Mode.FOLLOW_POSITION && headingAvailable ? Mode.FOLLOW_HEADING : Mode.FOLLOW_POSITION;
    }
    /** Locating from far away also comes closer; a zoom that already shows the surroundings stays. */
    public static double locateZoom(double zoom) { return zoom<15.5?16:zoom; }
    public void north() { if(mode==Mode.FOLLOW_HEADING)mode=Mode.FOLLOW_POSITION; }
    public double orientation(double speed, double bearing, double sensor, boolean sensorReliable) {
        if(!Double.isFinite(speed)||speed<1.2)course=false;
        else if(speed>=1.7)course=true;
        double target=course&&Double.isFinite(bearing)?bearing:sensorReliable?sensor:Double.NaN;
        orientationAvailable=Double.isFinite(target);
        if(!orientationAvailable && mode==Mode.FOLLOW_HEADING)mode=Mode.FOLLOW_POSITION;
        // Keep smoothing history internally, but never expose an old angle as a live heading.
        if(!Double.isFinite(target))return Double.NaN;
        target=normalize(target);
        if(!Double.isFinite(stable))stable=target;
        else { double delta=delta(stable,target); if(Math.abs(delta)>=5)stable=normalize(stable+delta*.3); }
        return stable;
    }
    public double orientation(double speed,double bearing,double sensor,boolean sensorReliable,long sampledAt,long now) {
        return orientation(speed,bearing,sensor,sensorReliable&&sensorFresh(sampledAt,now));
    }
    /** Whole degrees and the nearest of eight directions, for example "40° NE". */
    public static String directionLabel(double degrees) {
        int whole=(int)Math.round(normalize(degrees))%360;
        return whole+"\u00b0 "+new String[]{"N","NE","E","SE","S","SW","W","NW"}[(whole+22)/45%8];
    }
    public static double normalize(double angle) { return (angle%360+360)%360; }
    public static double delta(double from,double to) { return (to-from+540)%360-180; }
}
