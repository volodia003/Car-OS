package app.ray.player;

import app.ray.player.core.Motion;
import app.ray.player.core.Theme;
import app.ray.player.data.AudioController;
import app.ray.player.ui.components.IconButton;
import app.ray.player.ui.components.VolumeBar;

final class VolumeController {
    private final AudioController audioCtrl;
    private final IconButton muteBtn;
    private final VolumeBar volumeBar;
    private Boolean lastMutedUi;

    VolumeController(AudioController audio, IconButton button, VolumeBar bar) {
        audioCtrl = audio;
        muteBtn = button;
        volumeBar = bar;
    }

    void updateMuteUi() {
        boolean muted = audioCtrl != null && audioCtrl.isMuted();
        muteBtn.setIcon(muted ? IconButton.ICON_VOL_OFF : IconButton.ICON_VOL_ON);
        muteBtn.setBgColor(muted ? 0xFF3E181A : Theme.BG_BTN);
        muteBtn.setBorderColor(muted ? Theme.CALL_RED : Theme.STROKE_SUBTLE);
        muteBtn.setFgColor(muted ? 0xFFFF8A8D : Theme.TEXT_MAIN);
        if (lastMutedUi != null && lastMutedUi.booleanValue() != muted) {
            Motion.bouncePop(muteBtn, 0.84f, Motion.MUTE_PULSE_MS);
        }
        lastMutedUi = Boolean.valueOf(muted);
    }


    void toggleMute() {
        audioCtrl.toggleMute();
        updateMuteUi();
        updateVolumeUi();
    }

    void setRealVolume(int volume) {
        int vol = audioCtrl.setVolume(volume);
        updateMuteUi();
        if (volumeBar != null) volumeBar.setState(vol, audioCtrl.getMaxVolume(), audioCtrl.isMuted());
    }

    private int getRealMaxVolume() {
        return audioCtrl.getMaxVolume();
    }

    private int getRealVolume() {
        return audioCtrl.getVolume();
    }

    void adjustVolume(int delta) {
        setRealVolume(getRealVolume() + delta);
    }

    void updateVolumeUi() {
        int vol = getRealVolume();
        int max = getRealMaxVolume();
        if (volumeBar == null) return;
        volumeBar.setState(vol, max, audioCtrl.isMuted());
    }

}
