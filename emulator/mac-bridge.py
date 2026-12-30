#!/usr/bin/env python3
"""Local duplex connection to the K2001 AVD. No LAN listener."""
import fcntl
import json
from pathlib import Path
import socket
import signal
import subprocess
import sys
import time

SERIAL = "emulator-5554"
SCRIPT = Path(__file__).with_name("mac-media.js")


def adb(*args):
    return subprocess.check_output(["adb", "-s", SERIAL, *args], text=True, timeout=6).strip()


def session(port):
    source, actions, last = "", [], None
    with socket.create_connection(("127.0.0.1", port), timeout=3) as sock, sock.makefile("rb") as stream:
        while True:
            result = subprocess.run(["osascript", "-l", "JavaScript", str(SCRIPT), source, *actions],
                                    text=True, stdout=subprocess.PIPE, timeout=6, check=True)
            state = json.loads(result.stdout)
            source = state["source"]
            summary = (source, state["playing"], state["volume"], state["muted"])
            if summary != last:
                print("Mac connected:", summary, flush=True)
                last = summary
            sock.sendall(json.dumps(state).encode() + b"\n")
            actions = []
            while True:
                line = stream.readline(64)
                if line == b".\n":
                    break
                if not line or len(actions) >= 32:
                    raise ConnectionError("Android disconnected")
                action = line.decode().strip()
                if action in ("toggle", "pause", "next", "prev", "mute", "unmute") or action in VOLUMES:
                    actions.append(action)
            if not actions:
                time.sleep(0.25)


VOLUMES = {"volume " + str(i) for i in range(41)}


def main():
    lock = open(Path.home() / ".android" / "ray-mac.lock", "a")
    try:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
    except BlockingIOError:
        sys.exit("Mac bridge already running")
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(0))
    while True:
        port = None
        try:
            if SERIAL + "\tdevice" not in subprocess.check_output(["adb", "devices"], text=True).splitlines():
                print("Emulator stopped")
                return
            if adb("emu", "avd", "name").splitlines()[:1] != ["K2001_HeadUnit"]:
                sys.exit("Expected K2001_HeadUnit")
            port = int(adb("forward", "tcp:0", "localabstract:ray.mac.media"))
            session(port)
        except (OSError, ValueError, subprocess.SubprocessError) as error:
            print("Waiting for K2001:", error, file=sys.stderr, flush=True)
        finally:
            if port:
                try:
                    adb("forward", "--remove", "tcp:" + str(port))
                except subprocess.SubprocessError:
                    pass
        time.sleep(2)


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        pass
