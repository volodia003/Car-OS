#!/usr/bin/env python3
"""
Offline Media Pack Builder for Ray Car OS 7.0
Downloads compact album art (256x256), pre-blurred background (240x140),
real track duration, and ONLY synced .lrc lyrics (no plain text!).

Usage:
  python3 sync-media-pack.py [tracks.txt | spotify.csv] [--out ./media-pack] [--push]
If no input file is given, uses a starter list of tracks recently played on the head unit.
"""
import argparse
import csv
import hashlib
import json
import os
import re
import subprocess
import sys
import urllib.parse
import urllib.request

USER_AGENT = "RayCarOS/7.0 (offline media sync)"

DEFAULT_TRACKS = [
    ("Animal ДжаZ", "Ангел (Remastered)"),
    ("Дурной Вкус", "Думаешь ты"),
    ("Beamon", "NIGHTMARES ON MY FLEECE"),
    ("Papa Roach", "Getting Away With Murder"),
    ("Linkin Park", "Numb"),
    ("Кино", "Группа крови"),
]


def norm(s: str) -> str:
    s = (s or "").lower().strip()
    s = re.sub(r"\s*\((?:remastered|feat\.?[^)]*|radio edit|live|original mix)\)\s*", " ", s)
    s = re.sub(r"[^a-zа-яё0-9]+", " ", s)
    return re.sub(r"\s+", " ", s).strip()


def track_key(artist: str, title: str) -> str:
    raw = f"{norm(artist)}|{norm(title)}"
    return hashlib.sha1(raw.encode("utf-8")).hexdigest()[:16]


def http_get_json(url: str, timeout: int = 10):
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.loads(r.read().decode("utf-8", errors="ignore"))


def http_download(url: str, path: str, timeout: int = 12) -> bool:
    try:
        req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
        with urllib.request.urlopen(req, timeout=timeout) as r:
            data = r.read()
        if not data or len(data) < 512:
            return False
        with open(path, "wb") as f:
            f.write(data)
        return True
    except Exception:
        return False


def fetch_itunes(artist: str, title: str):
    q = urllib.parse.quote(f"{artist} {title}")
    url = f"https://itunes.apple.com/search?term={q}&entity=song&limit=3"
    try:
        data = http_get_json(url)
        for item in data.get("results", []):
            art = item.get("artworkUrl100", "").replace("100x100bb", "300x300bb")
            dur = int(round(item.get("trackTimeMillis", 0) / 1000))
            if art:
                return art, dur
    except Exception:
        pass
    return "", 0


def fetch_deezer(artist: str, title: str):
    q = urllib.parse.quote(f"{artist} {title}")
    url = f"https://api.deezer.com/search?q={q}&limit=3"
    try:
        data = http_get_json(url)
        for item in data.get("data", []):
            art = item.get("album", {}).get("cover_medium", "")
            dur = int(item.get("duration", 0))
            if art:
                return art, dur
    except Exception:
        pass
    return "", 0


def fetch_synced_lrc(artist: str, title: str) -> str:
    # Strictly syncedLyrics ONLY (no plainLyrics fallback!)
    clean_title = re.sub(r"\s*\(.*?\)\s*", " ", title).strip()
    params = urllib.parse.urlencode({"artist_name": artist, "track_name": clean_title})
    try:
        data = http_get_json(f"https://lrclib.net/api/get?{params}")
        lrc = (data.get("syncedLyrics") or "").strip()
        if lrc and "[" in lrc:
            return lrc
    except Exception:
        pass
    try:
        q = urllib.parse.quote(f"{artist} {clean_title}")
        items = http_get_json(f"https://lrclib.net/api/search?q={q}")
        if isinstance(items, list):
            for it in items:
                lrc = (it.get("syncedLyrics") or "").strip()
                if lrc and "[" in lrc:
                    return lrc
    except Exception:
        pass
    return ""


def make_cover_and_bg(raw_path: str, cover_out: str, bg_out: str):
    try:
        from PIL import Image, ImageFilter, ImageEnhance
        im = Image.open(raw_path).convert("RGB")
        # 256x256 square cover
        sq = im.resize((256, 256), Image.LANCZOS)
        sq.save(cover_out, "JPEG", quality=82)
        # Pre-blurred dark background (zero CPU load on Allwinner T3!)
        bg = im.resize((240, 144), Image.LANCZOS)
        bg = bg.filter(ImageFilter.GaussianBlur(radius=9))
        bg = ImageEnhance.Brightness(bg).enhance(0.55)
        bg.save(bg_out, "JPEG", quality=76)
        return True
    except Exception:
        # Fallback using macOS sips: tiny downscale -> upscale creates smooth soft blur with zero deps!
        try:
            tiny = raw_path + ".tiny.jpg"
            subprocess.run(["sips", "-s", "format", "jpeg", "-Z", "256", raw_path, "--out", cover_out],
                           check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            subprocess.run(["sips", "-s", "format", "jpeg", "-Z", "28", raw_path, "--out", tiny],
                           check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            subprocess.run(["sips", "-s", "format", "jpeg", "-Z", "240", tiny, "--out", bg_out],
                           check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            if os.path.exists(tiny):
                os.remove(tiny)
            return True
        except Exception:
            return False


def load_tracks(path: str):
    if not path:
        return DEFAULT_TRACKS
    tracks = []
    if path.lower().endswith(".csv"):
        with open(path, "r", encoding="utf-8-sig", errors="ignore") as f:
            reader = csv.DictReader(f)
            for row in reader:
                title = (row.get("Track Name") or row.get("Title") or row.get("title") or "").strip()
                artist = (row.get("Artist Name(s)") or row.get("Artist") or row.get("artist") or "").strip()
                if artist and ";" in artist:
                    artist = artist.split(";")[0].strip()
                if title:
                    tracks.append((artist, title))
    else:
        with open(path, "r", encoding="utf-8", errors="ignore") as f:
            for line in f:
                line = line.strip()
                if not line or line.startswith("#"):
                    continue
                for sep in (" - ", " — ", " – "):
                    if sep in line:
                        a, t = line.split(sep, 1)
                        tracks.append((a.strip(), t.strip()))
                        break
    return tracks


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("input", nargs="?", default="", help="Optional .txt (Artist - Title) or Spotify .csv")
    ap.add_argument("--out", default="./media-pack", help="Output folder")
    ap.add_argument("--push", action="store_true", help="Push directly to /sdcard/RayMedia/ via adb")
    ap.add_argument("--adb", default="SERIAL", help="ADB device serial")
    args = ap.parse_args()

    out = os.path.abspath(args.out)
    covers_dir = os.path.join(out, "covers")
    bg_dir = os.path.join(out, "bg")
    lrc_dir = os.path.join(out, "lyrics")
    for d in (covers_dir, bg_dir, lrc_dir):
        os.makedirs(d, exist_ok=True)

    index_path = os.path.join(out, "index.json")
    index = {"tracks": {}, "byTitle": {}}
    if os.path.exists(index_path):
        try:
            with open(index_path, "r", encoding="utf-8") as f:
                old = json.load(f)
                index["tracks"].update(old.get("tracks", {}))
                index["byTitle"].update(old.get("byTitle", {}))
        except Exception:
            pass

    tracks = load_tracks(args.input)
    print(f"Syncing {len(tracks)} tracks -> {out}")
    ok_cov = ok_lrc = 0
    raw_tmp = os.path.join(out, "_raw.img")

    for i, (artist, title) in enumerate(tracks, 1):
        k = track_key(artist, title)
        cover_out = os.path.join(covers_dir, f"{k}.jpg")
        bg_out = os.path.join(bg_dir, f"{k}.jpg")
        lrc_out = os.path.join(lrc_dir, f"{k}.lrc")

        art_url, dur = fetch_itunes(artist, title)
        if not art_url:
            art_url, dur = fetch_deezer(artist, title)

        has_c = os.path.exists(cover_out)
        if not has_c and art_url and http_download(art_url, raw_tmp):
            has_c = make_cover_and_bg(raw_tmp, cover_out, bg_out)
        if has_c:
            ok_cov += 1

        has_l = os.path.exists(lrc_out)
        if not has_l:
            lrc = fetch_synced_lrc(artist, title)
            if lrc:
                with open(lrc_out, "w", encoding="utf-8") as f:
                    f.write(lrc)
                has_l = True
        if has_l:
            ok_lrc += 1

        entry = {"k": k, "d": dur, "c": 1 if has_c else 0, "l": 1 if has_l else 0}
        index["tracks"][f"{norm(artist)}|{norm(title)}"] = entry
        if norm(title):
            index["byTitle"][norm(title)] = entry

        print(f"  [{i}/{len(tracks)}] {artist} - {title}: cover={'OK' if has_c else '-'}, lrc={'OK' if has_l else '-'}, dur={dur}s")

    if os.path.exists(raw_tmp):
        os.remove(raw_tmp)

    with open(index_path, "w", encoding="utf-8") as f:
        json.dump(index, f, ensure_ascii=False, indent=1)

    print(f"Done! covers={ok_cov}/{len(tracks)}, synced_lrc={ok_lrc}/{len(tracks)}")

    if args.push:
        print(f"Pushing to {args.adb}:/sdcard/RayMedia/ ...")
        subprocess.run(["adb", "-s", args.adb, "shell", "mkdir -p /sdcard/RayMedia/covers /sdcard/RayMedia/bg /sdcard/RayMedia/lyrics"], check=True)
        subprocess.run(["adb", "-s", args.adb, "push", out + "/.", "/sdcard/RayMedia/"], check=True)
        print("Push complete!")


if __name__ == "__main__":
    main()
