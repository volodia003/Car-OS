#!/usr/bin/env python3
"""
Fast Multithreaded Offline Media Pack Builder for Ray Car OS 7.x
Downloads compact 256x256 JPEG covers, soft-blurred backgrounds, real track durations,
and STRICTLY synced .lrc lyrics (no plain text fallback!).
Saves index.json incrementally every 50 tracks so progress is never lost.
"""
import argparse
import concurrent.futures
import csv
import hashlib
import json
import os
import re
import subprocess
import threading
import time
import urllib.parse
import urllib.request

USER_AGENT = "RayCarOS/7.1 (offline media sync)"
LOCK = threading.Lock()


def norm(s: str) -> str:
    s = (s or "").lower().strip()
    s = re.sub(r"\s*\((?:remastered|feat\.?[^)]*|radio edit|live|original mix)\)\s*", " ", s)
    s = re.sub(r"[^a-zа-яё0-9]+", " ", s)
    return re.sub(r"\s+", " ", s).strip()


def track_key(artist: str, title: str) -> str:
    return hashlib.sha1(f"{norm(artist)}|{norm(title)}".encode("utf-8")).hexdigest()[:16]


def http_get_json(url: str, timeout: int = 8):
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.loads(r.read().decode("utf-8", errors="ignore"))


def http_download(url: str, path: str, timeout: int = 10) -> bool:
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
    try:
        data = http_get_json(f"https://itunes.apple.com/search?term={q}&entity=song&limit=2")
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
    try:
        data = http_get_json(f"https://api.deezer.com/search?q={q}&limit=2")
        for item in data.get("data", []):
            art = item.get("album", {}).get("cover_medium", "")
            dur = int(item.get("duration", 0))
            if art:
                return art, dur
    except Exception:
        pass
    return "", 0


def fetch_synced_lrc(artist: str, title: str) -> str:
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


def make_cover_and_bg(raw_path: str, cover_out: str, bg_out: str) -> bool:
    tiny = raw_path + ".tiny.jpg"
    try:
        subprocess.run(["sips", "-s", "format", "jpeg", "-Z", "256", raw_path, "--out", cover_out],
                       check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        subprocess.run(["sips", "-s", "format", "jpeg", "-Z", "28", raw_path, "--out", tiny],
                       check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        subprocess.run(["sips", "-s", "format", "jpeg", "-Z", "240", tiny, "--out", bg_out],
                       check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        return True
    except Exception:
        return False
    finally:
        for p in (raw_path, tiny):
            try:
                if os.path.exists(p):
                    os.remove(p)
            except Exception:
                pass


def load_tracks(path: str):
    tracks = []
    with open(path, "r", encoding="utf-8", errors="ignore") as f:
        for line in f:
            line = line.strip()
            if not line:
                continue
            if " - " in line:
                a, t = line.split(" - ", 1)
                tracks.append((a.strip(), t.strip()))
    return tracks


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("input", help="Path to deduplicated Artist - Title txt")
    ap.add_argument("--out", default="./media-pack", help="Output folder")
    ap.add_argument("--workers", type=int, default=8, help="Concurrent workers")
    ap.add_argument("--limit", type=int, default=0, help="Optional cap (0 = all)")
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
    if args.limit > 0:
        tracks = tracks[:args.limit]
    total = len(tracks)
    print(f"Starting fast sync: {total} unique tracks, {args.workers} workers -> {out}", flush=True)
    t0 = time.time()
    stats = {"done": 0, "cov": 0, "lrc": 0, "skip": 0}

    def save_index():
        tmp = index_path + ".tmp"
        with open(tmp, "w", encoding="utf-8") as f:
            json.dump(index, f, ensure_ascii=False)
        os.replace(tmp, index_path)

    def process_one(item):
        artist, title = item
        na, nt = norm(artist), norm(title)
        key_id = f"{na}|{nt}"
        k = track_key(artist, title)
        cover_out = os.path.join(covers_dir, f"{k}.jpg")
        bg_out = os.path.join(bg_dir, f"{k}.jpg")
        lrc_out = os.path.join(lrc_dir, f"{k}.lrc")

        with LOCK:
            existing = index["tracks"].get(key_id)
        if existing and (not existing.get("c") or os.path.exists(cover_out)):
            with LOCK:
                stats["done"] += 1
                stats["skip"] += 1
                if existing.get("c"):
                    stats["cov"] += 1
                if existing.get("l"):
                    stats["lrc"] += 1
            return

        art_url, dur = fetch_itunes(artist, title)
        if not art_url:
            art_url, dur = fetch_deezer(artist, title)

        has_c = os.path.exists(cover_out)
        if not has_c and art_url:
            raw_tmp = os.path.join(out, f"_raw_{k}.img")
            if http_download(art_url, raw_tmp):
                has_c = make_cover_and_bg(raw_tmp, cover_out, bg_out)

        has_l = os.path.exists(lrc_out)
        if not has_l:
            lrc = fetch_synced_lrc(artist, title)
            if lrc:
                with open(lrc_out, "w", encoding="utf-8") as f:
                    f.write(lrc)
                has_l = True

        entry = {"k": k, "d": dur, "c": 1 if has_c else 0, "l": 1 if has_l else 0}
        with LOCK:
            index["tracks"][key_id] = entry
            if nt:
                index["byTitle"][nt] = entry
            stats["done"] += 1
            if has_c:
                stats["cov"] += 1
            if has_l:
                stats["lrc"] += 1
            d = stats["done"]
            if d % 50 == 0 or d == total:
                save_index()
                dt = max(0.1, time.time() - t0)
                print(
                    f"  [{d}/{total}] covers={stats['cov']} synced_lrc={stats['lrc']} "
                    f"skipped={stats['skip']} ({d/dt:.1f} tr/s, {dt:.0f}s)",
                    flush=True,
                )

    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as ex:
        list(ex.map(process_one, tracks))

    save_index()
    dt = time.time() - t0
    print(f"ALL DONE in {dt:.1f}s! covers={stats['cov']}/{total}, synced_lrc={stats['lrc']}/{total}", flush=True)


if __name__ == "__main__":
    main()
