package com.fiskentra.app.flic;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

import com.fiskentra.app.model.FlicConnectionPolicy;
import com.fiskentra.app.model.FlicPressPolicy;

import timber.log.Timber;

import io.flic.flic2libandroid.BatteryLevel;
import io.flic.flic2libandroid.Flic2Button;
import io.flic.flic2libandroid.Flic2ButtonListener;
import io.flic.flic2libandroid.Flic2Manager;
import io.flic.flic2libandroid.Flic2ScanCallback;

/** Owns foreground Flic 2 pairing, reconnect and event translation for Fiskentra v0.5. */
public final class FiskentraFlic2Manager {
    public enum Action { CATCH, WAYPOINT, TRACK_TOGGLE }

    public interface Listener {
        void onStatus(String status);
        void onButtonChanged(String name, String address, boolean connected);
        void onAction(Action action);
        default void onCapture(Action action, String eventId, long occurredAtUtc) { onAction(action); }
        void onStaleEventIgnored();
        default void onActionResult(Action action, boolean saved, String message) { }
        default void onTestAction(Action action) { }
    }

    private static final long MAX_QUEUED_EVENT_AGE_MS = 15_000L;

    private final Context context;
    private final Flic2Manager manager;
    private final Set<Flic2Button> listeningButtons = new HashSet<>();
    private final Set<Listener> listeners = new CopyOnWriteArraySet<>();
    private String lastStatus = "No Flic 2 paired with Fiskentra";
    private String lastButtonName = "Flic 2";
    private String lastButtonAddress = "";
    private boolean lastButtonConnected;
    private volatile Listener testListener;
    private volatile boolean pairing;
    /** Uptime when the library started to wait for a button; shown as "connecting" for a short time. */
    private volatile long waitingSince = -1;
    /** Direct calls to buttons by address; used on the main thread only. */
    private final java.util.Map<String, BluetoothGatt> calls = new java.util.HashMap<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final java.util.Map<String, Long> readyOffsets = new java.util.HashMap<>();
    public void setTestListener(Listener listener) { testListener = listener; }

    public FiskentraFlic2Manager(Context context) {
        this.context = context.getApplicationContext();
        this.manager = Flic2Manager.getInstance();
        IntentFilter filter = new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
        // Before the receiver of the library, which closes the link at once.
        filter.setPriority(IntentFilter.SYSTEM_HIGH_PRIORITY - 1);
        this.context.registerReceiver(bluetoothSwitch, filter);
        Timber.i("Flic stay-awake command available: %b", FlicStayAwake.available());
        attachAndConnectPairedButtons();
    }

    private final BroadcastReceiver bluetoothSwitch = new BroadcastReceiver() {
        @Override public void onReceive(Context receiverContext, Intent intent) {
            int state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR);
            if (state == BluetoothAdapter.STATE_TURNING_OFF) keepButtonsAwake();
            // The library starts its slow attempt itself; the direct call finds the button sooner.
            else if (state == BluetoothAdapter.STATE_ON) main.postDelayed(() -> callAll(), 1_000);
        }
    };

    private void keepButtonsAwake() {
        boolean sent = false;
        for (Flic2Button button : manager.getButtons()) sent |= FlicStayAwake.send(button);
        Timber.i("Bluetooth goes off, stay-awake command sent: %b", sent);
        // The library writes on its own thread and closes the link as soon as this method ends.
        if (sent) SystemClock.sleep(80);
    }

    private void callAll() {
        if (!hasPermissions() || !bluetoothOn()) return;
        boolean calling = false;
        for (Flic2Button button : manager.getButtons()) {
            if (button.getConnectionState() != Flic2Button.CONNECTION_STATE_CONNECTING) continue;
            waitingSince = SystemClock.elapsedRealtime();
            call(button, waitingSince + FlicConnectionPolicy.ATTEMPT_MS);
            calling = true;
        }
        if (calling) notifyStatus("Reconnecting to paired Flic 2…");
    }

    public void addListener(Listener listener) {
        if (listener == null || !listeners.add(listener)) return;
        listener.onStatus(lastStatus);
        if (!lastButtonAddress.isEmpty()) {
            listener.onButtonChanged(lastButtonName, lastButtonAddress, lastButtonConnected);
        }
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public boolean hasPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return context.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
                    && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
        }
        return context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    public int pairedButtonCount() {
        return manager.getButtons().size();
    }

    /**
     * Battery in percent as the button last reported it, estimated from its voltage; -1 when unknown.
     * Connected buttons go first; of several the weakest counts.
     */
    public int batteryPercent() {
        int connected = -1, known = -1;
        for (Flic2Button button : manager.getButtons()) {
            BatteryLevel level = button.getLastKnownBatteryLevel();
            if (level == null) continue;
            int percent = Math.max(0, Math.min(100, level.getEstimatedPercentage()));
            if (known < 0 || percent < known) known = percent;
            if (button.getConnectionState() == Flic2Button.CONNECTION_STATE_CONNECTED_READY
                    && (connected < 0 || percent < connected)) connected = percent;
        }
        return connected >= 0 ? connected : known;
    }

    public FlicConnectionPolicy.State connectionState() {
        boolean ready = false, starting = pairing, waiting = false;
        for (Flic2Button button : manager.getButtons()) {
            int state = button.getConnectionState();
            ready |= state == Flic2Button.CONNECTION_STATE_CONNECTED_READY;
            starting |= state == Flic2Button.CONNECTION_STATE_CONNECTED_STARTING;
            waiting |= state == Flic2Button.CONNECTION_STATE_CONNECTING;
        }
        long since = waitingSince;
        return FlicConnectionPolicy.resolve(hasPermissions() && bluetoothOn(), ready, starting,
                waiting && since >= 0 ? SystemClock.elapsedRealtime() - since : -1);
    }

    public boolean bluetoothOn() {
        BluetoothManager bluetooth = context.getSystemService(BluetoothManager.class);
        return bluetooth != null && bluetooth.getAdapter() != null && bluetooth.getAdapter().isEnabled();
    }

    public void attachAndConnectPairedButtons() {
        if (!hasPermissions()) {
            notifyStatus("Nearby devices permission needed");
            return;
        }
        List<Flic2Button> buttons = manager.getButtons();
        if (buttons.isEmpty()) {
            notifyStatus("No Flic 2 paired with Fiskentra");
            return;
        }
        for (Flic2Button button : buttons) {
            attach(button);
            try {
                if (button.getConnectionState() == Flic2Button.CONNECTION_STATE_DISCONNECTED) waitingSince = SystemClock.elapsedRealtime();
                button.connect();
                notifyButtonChanged(displayName(button), button.getBdAddr(),
                        button.getConnectionState() == Flic2Button.CONNECTION_STATE_CONNECTED_READY);
            } catch (SecurityException error) {
                notifyStatus("Nearby devices permission needed");
                return;
            }
        }
        notifyStatus("Reconnecting to paired Flic 2…");
    }

    /**
     * Starts a new attempt for every button that does not answer. The library ignores connect() while an
     * old attempt is still waiting, so that one is dropped first. A button in use is left alone.
     */
    public void reconnect() {
        if (!hasPermissions()) {
            notifyStatus("Nearby devices permission needed");
            return;
        }
        for (Flic2Button button : manager.getButtons()) {
            int state = button.getConnectionState();
            if (state == Flic2Button.CONNECTION_STATE_CONNECTED_READY
                    || state == Flic2Button.CONNECTION_STATE_CONNECTED_STARTING) continue;
            attach(button);
            try {
                button.disconnectOrAbortPendingConnection();
                button.connect();
                waitingSince = SystemClock.elapsedRealtime();
                // After the library has started its own attempt, which may take 300 ms.
                long until = waitingSince + FlicConnectionPolicy.ATTEMPT_MS;
                main.postDelayed(() -> call(button, until), 600);
            } catch (SecurityException error) {
                notifyStatus("Nearby devices permission needed");
                return;
            }
        }
        notifyStatus("Reconnecting to paired Flic 2…");
    }

    /**
     * The attempt of the library listens rarely to save power and can take minutes. A direct call listens
     * all the time. Both share one Bluetooth link, so the library gets its connection as soon as the call
     * is answered. A button that lost the phone by distance calls for a day, and one that got the
     * stay-awake command calls too; one that the phone disconnected otherwise (app update) sleeps until
     * it is pressed. Phones give up a call early, some after 10 seconds, so it is repeated.
     */
    private void call(Flic2Button button, long until) {
        String address = button.getBdAddr();
        long left = until - SystemClock.elapsedRealtime();
        if (left <= 0 || calls.containsKey(address) || button.getConnectionState() != Flic2Button.CONNECTION_STATE_CONNECTING
                || !hasPermissions() || !bluetoothOn()) return;
        try {
            BluetoothDevice device = context.getSystemService(BluetoothManager.class).getAdapter().getRemoteDevice(address);
            BluetoothGatt gatt = device.connectGatt(context, false, new BluetoothGattCallback() {
                @Override public void onConnectionStateChange(BluetoothGatt call, int status, int state) {
                    main.post(() -> {
                        if (state != BluetoothProfile.STATE_CONNECTED) {
                            if (calls.get(address) != call) return;
                            endCall(address, call);
                            main.postDelayed(() -> call(button, until), 300);
                        }
                        else main.postDelayed(() -> takeOver(button, call), 2_000);
                    });
                }
            }, BluetoothDevice.TRANSPORT_LE);
            if (gatt == null) return;
            calls.put(address, gatt);
            main.postDelayed(() -> endCall(address, gatt), left);
        } catch (SecurityException | IllegalArgumentException error) {
            Timber.w("Direct Flic call was not possible");
        }
    }

    /** The link is up. If the library did not notice, a new attempt of it finds the open link at once. */
    private void takeOver(Flic2Button button, BluetoothGatt call) {
        if (calls.get(button.getBdAddr()) != call
                || button.getConnectionState() != Flic2Button.CONNECTION_STATE_CONNECTING) return;
        try {
            button.disconnectOrAbortPendingConnection();
            button.connect();
        } catch (SecurityException error) {
            notifyStatus("Nearby devices permission needed");
        }
    }

    /** Leaves the link to the library; it closes only when nobody else uses it. */
    private void endCall(String address, BluetoothGatt call) {
        if (calls.get(address) != call) return;
        calls.remove(address);
        try { call.close(); }
        catch (SecurityException ignored) { /* The permission was taken away; Android closes the link itself. */ }
    }

    public void pairNewButton() {
        if (!hasPermissions()) {
            notifyStatus("Nearby devices permission needed");
            return;
        }
        notifyStatus("Hold the Flic 2 for 6 seconds until it glows, then keep it nearby");
        pairing = true;
        try {
            manager.startScan(new Flic2ScanCallback() {
                @Override public void onDiscoveredAlreadyPairedButton(Flic2Button button) {
                    attach(button);
                    notifyStatus("That Flic 2 is already paired with Fiskentra");
                }

                @Override public void onDiscovered(String bdAddr) {
                    notifyStatus("Flic 2 found · connecting…");
                }

                @Override public void onConnected() {
                    notifyStatus("Flic 2 connected · securing pairing…");
                }

                @Override public void onAskToAcceptPairRequest() {
                    notifyStatus("Tap Pair & connect in the Android dialog");
                }

                @Override public void onComplete(int result, int subCode, Flic2Button button) {
                    pairing = false;
                    if (result == Flic2ScanCallback.RESULT_SUCCESS && button != null) {
                        attach(button);
                        notifyButtonChanged(displayName(button), button.getBdAddr(), true);
                        notifyStatus("Flic 2 paired · press it to test Fiskentra");
                    } else {
                        notifyStatus(scanFailureMessage(result, subCode));
                    }
                }
            });
        } catch (SecurityException error) {
            pairing = false;
            notifyStatus("Nearby devices permission needed");
        }
    }

    public void reportActionResult(Action action, boolean saved, String message) {
        for (Listener listener : listeners) listener.onActionResult(action, saved, message);
    }

    public void close() {
        for (Flic2Button button : listeningButtons) button.removeListener(buttonListener);
        listeningButtons.clear();
    }

    private void attach(Flic2Button button) {
        if (listeningButtons.add(button)) button.addListener(buttonListener);
    }

    private boolean isStaleQueuedEvent(Flic2Button button, boolean wasQueued, long timestamp) {
        return wasQueued && button.getReadyTimestamp() - timestamp > MAX_QUEUED_EVENT_AGE_MS;
    }

    private final Flic2ButtonListener buttonListener = new Flic2ButtonListener() {
        @Override public void onConnect(Flic2Button button) {
            notifyStatus("Flic 2 connected · preparing button…");
            notifyButtonChanged(displayName(button), button.getBdAddr(), false);
        }

        @Override public void onReady(Flic2Button button, long timestamp) {
            readyOffsets.put(button.getBdAddr(), System.currentTimeMillis() - timestamp);
            notifyButtonChanged(displayName(button), button.getBdAddr(), true);
            notifyStatus("Flic 2 ready · single, double or hold");
            main.post(() -> { BluetoothGatt call = calls.get(button.getBdAddr()); if (call != null) endCall(button.getBdAddr(), call); });
        }

        @Override public void onDisconnect(Flic2Button button) {
            waitingSince = SystemClock.elapsedRealtime();
            notifyButtonChanged(displayName(button), button.getBdAddr(), false);
            notifyStatus("Flic 2 disconnected · reconnecting when available");
        }

        @Override public void onUnpaired(Flic2Button button) {
            listeningButtons.remove(button);
            notifyButtonChanged(displayName(button), button.getBdAddr(), false);
            notifyStatus("Flic 2 was unpaired · pair it again");
        }

        @Override public void onFailure(Flic2Button button, int errorCode, int subCode) {
            notifyStatus("Flic 2 connection error " + errorCode + ":" + subCode + " · retrying");
        }

        @Override public void onButtonSingleOrDoubleClickOrHold(
                Flic2Button button,
                boolean wasQueued,
                boolean lastQueued,
                long timestamp,
                boolean isSingleClick,
                boolean isDoubleClick,
                boolean isHold) {
            if (isStaleQueuedEvent(button, wasQueued, timestamp)) {
                for (Listener listener : listeners) listener.onStaleEventIgnored();
                return;
            }
            FlicPressPolicy.Action resolved = FlicPressPolicy.resolve(
                    isSingleClick, isDoubleClick, isHold);
            Action action = resolved == FlicPressPolicy.Action.TRACK_TOGGLE ? Action.TRACK_TOGGLE
                    : resolved == FlicPressPolicy.Action.CATCH ? Action.CATCH
                    : resolved == FlicPressPolicy.Action.WAYPOINT ? Action.WAYPOINT : null;
            if (action != null) {
                Listener testing = testListener;
                if (testing != null) { testing.onTestAction(action); return; }
                // SDK timestamps are milliseconds since the button booted. Persist an epoch across
                // reconnect/process restart; reset it only when the estimated boot changes.
                android.content.SharedPreferences epochs = context.getSharedPreferences("flic_event_epochs", 0);
                String address = button.getBdAddr();
                long offset = readyOffsets.containsKey(address) ? readyOffsets.get(address) : System.currentTimeMillis() - timestamp;
                String epoch = epochs.getString(address + "_epoch", "");
                long ready = button.getReadyTimestamp();
                long previousReady = epochs.getLong(address + "_ready", ready);
                // Clock changes on Android must not change event identity. A decreasing button
                // uptime signals a new boot; reconnects keep the namespace across process restarts.
                if (epoch.isEmpty() || ready < previousReady) {
                    epoch = java.util.UUID.randomUUID().toString();
                    if (!epochs.edit().putString(address + "_epoch", epoch).putLong(address + "_ready", ready).commit()) {
                        reportActionResult(action, false, context.getString(com.fiskentra.app.R.string.data_save_failed));
                        return;
                    }
                } else if (ready > previousReady && !epochs.edit().putLong(address + "_ready", ready).commit()) {
                    reportActionResult(action, false, context.getString(com.fiskentra.app.R.string.data_save_failed)); return;
                }
                String eventId = "flic:" + address + ":" + epoch + ":" + timestamp + ":" + action;
                long occurred = Math.min(System.currentTimeMillis(), offset + timestamp);
                for (Listener listener : listeners) listener.onCapture(action, eventId, occurred);
            }
        }
    };

    private void notifyStatus(String status) {
        lastStatus = status;
        for (Listener listener : listeners) listener.onStatus(status);
    }

    private void notifyButtonChanged(String name, String address, boolean connected) {
        lastButtonName = name;
        lastButtonAddress = address;
        lastButtonConnected = connected;
        for (Listener listener : listeners) listener.onButtonChanged(name, address, connected);
    }

    private static String displayName(Flic2Button button) {
        String name = button.getName();
        return name == null || name.trim().isEmpty() ? "Flic 2" : name.trim();
    }

    private static String scanFailureMessage(int result, int subCode) {
        switch (result) {
            case Flic2ScanCallback.RESULT_FAILED_ALREADY_RUNNING:
                return "Flic 2 pairing is already running";
            case Flic2ScanCallback.RESULT_FAILED_BLUETOOTH_OFF:
                return "Turn Bluetooth on, then try pairing again";
            case Flic2ScanCallback.RESULT_FAILED_NO_NEW_BUTTONS_FOUND:
                return "No new Flic 2 found · hold it for 6 seconds and retry";
            case Flic2ScanCallback.RESULT_FAILED_BUTTON_ALREADY_CONNECTED_TO_OTHER_DEVICE:
                return "Flic 2 is busy with another device · disconnect it there and retry";
            case Flic2ScanCallback.RESULT_SYSTEM_PAIRING_DIALOG_NOT_ACCEPTED:
                return "Android pairing was not accepted · try again";
            default:
                return String.format(Locale.US, "Flic 2 pairing failed (%d:%d) · try again", result, subCode);
        }
    }
}
