package app.ray.player.bridge;

/** One HFP call. Caller ID packets may precede ringing or arrive after pickup. */
public final class CallSession {
    public static final int IDLE=0, RINGING=1, ONLINE=2, OUTGOING=3;
    private volatile int state;
    private volatile int generation;
    private int direction;
    private String name="", number="";
    private long pendingAt;
    private int pendingDirection;
    private long commandUntil;

    public int state() { return state; }
    public int generation() { return generation; }
    public String label() {
        if (state == IDLE) return "";
        return name.isEmpty() || name.equals(number) ? number :
            number.isEmpty() ? name : name + " • " + number;
    }
    public void begin(int type, long now) {
        if (state != IDLE) return;
        if (pendingDirection != type || now - pendingAt > 1500) name = number = "";
        direction = state = type;
        generation++;
    }
    public void identity(int type, String newName, String newNumber, long now) {
        if (state == IDLE) {
            if (pendingDirection != type || now - pendingAt > 1500) name = number = "";
            pendingDirection = type;
            pendingAt = now;
        } else if (direction != 0 && type != direction) return;
        if (newName != null && !newName.trim().isEmpty()) name = newName.trim();
        if (newNumber != null && !newNumber.trim().isEmpty()) number = newNumber.trim();
    }
    public void online(long now) {
        if (state == ONLINE) return;
        if (state == IDLE) begin(pendingDirection, now);
        state = ONLINE;
        generation++;
    }
    public void end() {
        state = direction = pendingDirection = 0;
        commandUntil = pendingAt = 0;
        name = number = "";
        generation++;
    }
    public synchronized boolean allowCommand(boolean answer, long now) {
        if (state == IDLE || (answer && state != RINGING) || now < commandUntil) return false;
        commandUntil = now + 800;
        return true;
    }
}
