package com.fiskentra.app.ui;

/** Colours of the whole app: black surfaces with a lime accent. */
public final class Palette {
    public static final int BACKGROUND = 0xff080908, PANEL = 0xff101210, SURFACE = 0xff1b1f18, LINE = 0xff454d3a;
    public static final int INK = 0xfff5f8ee, MUTED = 0xffaab3a0;
    /** Lime is light, so text and icons on it use ON_ACCENT. */
    public static final int ACCENT = 0xffc6f135, ON_ACCENT = 0xff141a05;
    /** The point the guidance leads to and its circle; the line to it is ACCENT. */
    public static final int DESTINATION = 0xffff3ea5;
    /** Distances on the map: under the points, and the fill of the label at the destination. */
    public static final int DISTANCE = 0xffff9f1c, DESTINATION_DISTANCE = 0xff2fd35b;
    /** Fill of a selected item that keeps its light text; give it an ACCENT border. */
    public static final int SELECTED = 0xff2c3812;
    public static final int RIPPLE = 0x44c6f135;
    /** The plus of the add button, on lime. */
    public static final int ADD = 0xffd3121b;
    public static final int AMBER = 0xffffb53e, ALERT = 0xffff8a7d;
    /** For data that must differ from the accent: rain, water, trips in the calendar. */
    public static final int SKY = 0xff5db4ff;
    public static final int NORTH = 0xffff574e, SOUTH = 0xff4da3ff;
    /** State of the Flic button. */
    public static final int CONNECTED = 0xff3ddc68, CONNECTING = 0xff4da3ff, DISCONNECTED = 0xffff574e;
    /** Around text and icons drawn straight on the map. */
    public static final int OUTLINE = 0xdd101210;

    private Palette() { }
}
