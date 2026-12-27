package com.fiskentra.app.model;

/** What the Bluetooth icon tells about the Flic button. */
public final class FlicConnectionPolicy {
    public enum State { CONNECTED, CONNECTING, DISCONNECTED }

    /**
     * The Flic library keeps waiting for a button that is out of range or switched off. That is
     * shown as an attempt only this long, so the icon does not promise a connection forever.
     */
    public static final long ATTEMPT_MS = 20_000L;

    private FlicConnectionPolicy() { }

    /**
     * @param available Bluetooth is on and allowed
     * @param ready a button is connected and can be pressed
     * @param starting a button answered and is being prepared, or a new one is being paired
     * @param waitingMs how long the library has been waiting for a button, negative when it is not
     */
    public static State resolve(boolean available, boolean ready, boolean starting, long waitingMs) {
        if (!available) return State.DISCONNECTED;
        if (ready) return State.CONNECTED;
        return starting || waitingMs >= 0 && waitingMs < ATTEMPT_MS ? State.CONNECTING : State.DISCONNECTED;
    }
}
