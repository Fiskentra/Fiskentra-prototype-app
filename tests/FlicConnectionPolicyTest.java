import com.fiskentra.app.model.FlicConnectionPolicy;
import com.fiskentra.app.model.FlicConnectionPolicy.State;

public final class FlicConnectionPolicyTest {
    private static int checks;

    private static void check(State actual, State expected, String message) {
        checks++;
        if (actual != expected) throw new AssertionError(message + ": " + actual);
    }

    public static void main(String[] args) {
        check(FlicConnectionPolicy.resolve(true, true, false, -1), State.CONNECTED, "Ready button");
        check(FlicConnectionPolicy.resolve(true, true, true, 0), State.CONNECTED, "One ready button is enough");
        check(FlicConnectionPolicy.resolve(true, false, true, -1), State.CONNECTING, "Button being prepared");
        check(FlicConnectionPolicy.resolve(true, false, false, 0), State.CONNECTING, "Attempt just started");
        check(FlicConnectionPolicy.resolve(true, false, false, FlicConnectionPolicy.ATTEMPT_MS - 1), State.CONNECTING, "Attempt running");
        check(FlicConnectionPolicy.resolve(true, false, false, FlicConnectionPolicy.ATTEMPT_MS), State.DISCONNECTED, "Button never answered");
        check(FlicConnectionPolicy.resolve(true, false, true, 60_000), State.CONNECTING, "Late answer");
        check(FlicConnectionPolicy.resolve(true, false, false, -1), State.DISCONNECTED, "No attempt or no button");
        check(FlicConnectionPolicy.resolve(false, true, true, 0), State.DISCONNECTED, "Bluetooth off or not allowed");
        System.out.println("FlicConnectionPolicy checks passed: " + checks);
    }
}
