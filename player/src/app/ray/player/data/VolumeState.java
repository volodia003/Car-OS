package app.ray.player.data;

/** Main-thread arbitration between local requests and asynchronous MCU/host reports. */
final class VolumeState {
    private static final long WAIT_MS = 850;
    private int pending = -1;
    private long deadline;

    void request(int target, long now) {
        pending = target;
        deadline = now + WAIT_MS;
    }

    int observe(int reported, long now) {
        if (pending >= 0 && reported != pending && now < deadline) return pending;
        cancel();
        return reported;
    }

    void cancel() { pending = -1; }
}
