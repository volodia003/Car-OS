// JavaScript for Automation. Read only the active player's metadata.
function run(args) {
    const host = Application.currentApplication();
    host.includeStandardAdditions = true;
    const players = ["Spotify", "Music"];
    const previous = args.shift();
    for (const action of args) {
        if (/^volume ([0-9]|[1-3][0-9]|40)$/.test(action)) {
            host.setVolume(null, {outputVolume: Math.round(Number(action.slice(7)) * 2.5)});
        } else if (action === "mute" || action === "unmute") {
            host.setVolume(null, {outputMuted: action === "mute"});
        } else if (players.indexOf(previous) >= 0) {
            const player = Application(previous);
            if (!player.running()) continue;
            if (action === "toggle") player.playpause();
            if (action === "pause") player.pause();
            if (action === "next") player.nextTrack();
            if (action === "prev") player.previousTrack();
        }
    }
    const audio = host.getVolumeSettings();
    const result = {volume: Math.round(audio.outputVolume / 2.5), muted: audio.outputMuted,
        available: false, source: "", playing: false, artist: "", title: "", duration: 0, position: 0};
    let best = -1;
    for (const name of players) {
        try {
            const player = Application(name);
            if (!player.running()) continue;
            const state = player.playerState();
            const score = (state === "playing" ? 4 : state === "paused" ? 2 : 0) + (name === previous ? 1 : 0);
            if (score <= best) continue;
            let track = {artist: "", title: "", duration: 0, position: 0};
            if (state !== "stopped") {
                const item = player.currentTrack;
                track = {artist: item.artist() || "", title: item.name() || "",
                    duration: Math.round(item.duration() / (name === "Spotify" ? 1000 : 1)),
                    position: Math.round(player.playerPosition() * 1000)};
            }
            Object.assign(result, track, {available: true, source: name, playing: state === "playing"});
            best = score;
        } catch (error) {
            console.log(name + " " + error);
        }
    }
    return JSON.stringify(result);
}
