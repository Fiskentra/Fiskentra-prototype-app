package com.fiskentra.app.flic;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.flic.flic2libandroid.Flic2Button;
import timber.log.Timber;

/**
 * Tells a connected Flic 2 to drop the link itself and to keep calling for the phone. Without it the
 * button sleeps after the phone closes the link, until somebody presses it. The command is part of the
 * published protocol (ForceBtDisconnectInd with restart_adv), but the library has no public method for
 * it. When another version of the library names things differently, nothing is sent and the button
 * simply needs a press again.
 */
final class FlicStayAwake {
    private static final FlicStayAwake INSTANCE = create();

    private final Field callback;
    private final Method session, established, send;
    private final Constructor<?> command;

    private FlicStayAwake() throws ReflectiveOperationException {
        String library = "io.flic.flic2libandroid.";
        callback = Flic2Button.class.getDeclaredField("currentGattCb");
        session = Class.forName(library + "Flic2Manager$FlicGattCallback").getDeclaredMethod("getSession");
        Class<?> sessionClass = Class.forName(library + "Flic2Button$Session");
        established = sessionClass.getDeclaredMethod("isEstablished");
        send = sessionClass.getDeclaredMethod("sendSignedPacket", Class.forName(library + "TxPacket"));
        command = Class.forName(library + "TxPacket$ForceBtDisconnectInd").getDeclaredConstructor(boolean.class);
        callback.setAccessible(true);
        session.setAccessible(true);
        established.setAccessible(true);
        send.setAccessible(true);
        command.setAccessible(true);
    }

    private static FlicStayAwake create() {
        try {
            return new FlicStayAwake();
        } catch (ReflectiveOperationException | RuntimeException error) {
            Timber.w(error, "This Flic library has no known stay-awake command");
            return null;
        }
    }

    static boolean available() { return INSTANCE != null; }

    /** Call on the thread of the library (the main thread). True when the command was handed over. */
    static boolean send(Flic2Button button) {
        if (INSTANCE == null || button.getConnectionState() != Flic2Button.CONNECTION_STATE_CONNECTED_READY) return false;
        try {
            Object callback = INSTANCE.callback.get(button);
            Object session = callback == null ? null : INSTANCE.session.invoke(callback);
            if (session == null || !Boolean.TRUE.equals(INSTANCE.established.invoke(session))) return false;
            INSTANCE.send.invoke(session, INSTANCE.command.newInstance(true));
            return true;
        } catch (ReflectiveOperationException | RuntimeException error) {
            Timber.w(error, "The Flic stay-awake command was not sent");
            return false;
        }
    }
}
