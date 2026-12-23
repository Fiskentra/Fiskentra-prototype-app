package com.fiskentra.app.weather;

/**
 * Decides when an open chart may ask for earlier years: one request at a time, and none for a while after
 * a failure, because a pinch reports many small steps and each of them would ask again.
 * Times are of a clock that only goes forward; use it from one thread.
 */
public final class ChartRequests {
    /** Pauses after "too many requests" and after any other failure. */
    public static final long BUSY_PAUSE = 60_000, ERROR_PAUSE = 5_000;

    private boolean running, closed;
    private long notBefore = Long.MIN_VALUE;

    /** Whether to ask now; if so the request counts as running until {@link #done}. */
    public boolean start(long now) {
        if (running || closed || now < notBefore) return false;
        running = true;
        return true;
    }

    /** The request has ended; failure is null when it worked. */
    public void done(long now, Exception failure) {
        running = false;
        notBefore = failure == null ? Long.MIN_VALUE
                : now + (failure instanceof ChartHistory.BusyException ? BUSY_PAUSE : ERROR_PAUSE);
    }

    /** The chart is gone: nothing more is asked for. Returns whether a request is still running. */
    public boolean close() {
        closed = true;
        return running;
    }

    public boolean closed() { return closed; }
}
