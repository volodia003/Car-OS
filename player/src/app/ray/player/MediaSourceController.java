package app.ray.player;

import app.ray.player.bridge.*;
import app.ray.player.data.*;
import app.ray.player.ui.layouts.UsbMusicLayout;

/** Owns source transitions. Settings and apps do not change the current source. */
final class MediaSourceController {
    static final int BT = 0, FM = 1, USB = 7;
    private final PrefsStore prefs;
    private final RadioBridge radio;
    private final GocBridge goc;
    private final KernelBridge kernel;
    private final UsbPlayer usb;
    private final UsbMusicLayout usbLayout;
    private int current = -1;
    private boolean inCall;
    void setInCall(boolean active) { inCall = active; }

    MediaSourceController(PrefsStore prefs, RadioBridge radio, GocBridge goc,
                          KernelBridge kernel, UsbPlayer usb, UsbMusicLayout page) {
        this.prefs = prefs;
        this.radio = radio;
        this.goc = goc;
        this.kernel = kernel;
        this.usb = usb;
        this.usbLayout = page;
    }

    static boolean isSource(int tab) { return tab == BT || tab == FM || tab == USB; }
    int current() { return current; }

    void select(int tab, boolean btPlaying) {
        if (!isSource(tab)) return;
        boolean changed = current != tab;
        current = tab;
        if (inCall) return;
        prefs.setLastSourceTab(tab);
        if (tab != USB) usb.suspendPlayback();
        if (tab != FM && radio.isActive()) radio.powerOff();
        if (tab != BT && btPlaying) goc.pause();
        if (tab == FM) radio.powerOn();
        if (tab == USB) usbLayout.onOpen();
        if (tab == BT && changed) {
            kernel.requestBtMusicSource();
            goc.claimBtAudioSource();
        }
    }

    // Returns false for BT so the activity can provide its animated feedback.
    boolean transport(int direction) {
        return transport(current, usb, radio, direction);
    }

    static boolean transport(int current, UsbPlayer usb, RadioBridge radio, int direction) {
        if (current == BT) return false;
        if (current == USB) {
            if (direction == 0) usb.togglePlayPause();
            else if (direction > 0) usb.next();
            else usb.prev();
        } else if (current == FM) {
            // Play/pause is consumed here. FM follows the selected audio source.
            if (direction != 0) radio.nextPreset(direction);
        }
        return true;
    }
}
