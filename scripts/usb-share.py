#!/usr/bin/env python3
"""Open TRKR's file transfer page over the connected Android USB device."""

import argparse
import os
from pathlib import Path
import plistlib
import shutil
import subprocess
import sys
import webbrowser

DEVICE_PORT = 37354
AUTOMATIC_FORWARD = """
adb=$1
serial=$2
local_port=$3
remote_port=$4
if [ "$("$adb" -s "$serial" get-state 2>/dev/null)" != device ]; then
    exit 0
fi
if "$adb" forward --list | /usr/bin/awk -v serial="$serial" -v local_port="$local_port" -v remote_port="$remote_port" '
    $1 == serial && $2 == local_port && $3 == remote_port { found = 1 }
    END { exit !found }
'; then
    exit 0
fi
exec "$adb" -s "$serial" forward --no-rebind "$local_port" "$remote_port"
"""


def command(*args):
    result = subprocess.run(args, text=True, capture_output=True, check=False)
    if result.returncode:
        raise RuntimeError(result.stderr.strip() or result.stdout.strip() or "ADB command failed")
    return result.stdout.strip()


def set_automatic_forward(port, arguments=None):
    if sys.platform != "darwin":
        raise RuntimeError("Automatic USB forwarding requires macOS.")
    label = f"com.s3g.trkr.usb-forward.{port}"
    path = Path.home() / "Library" / "LaunchAgents" / f"{label}.plist"
    domain = f"gui/{os.getuid()}"
    target = f"{domain}/{label}"
    launchctl = "/bin/launchctl"
    loaded = subprocess.run([launchctl, "print", target], capture_output=True, check=False).returncode == 0
    if arguments is None:
        if loaded:
            command(launchctl, "bootout", target)
        path.unlink(missing_ok=True)
        return

    data = plistlib.dumps({
        "Label": label,
        "ProgramArguments": ["/bin/sh", "-c", AUTOMATIC_FORWARD, label, *arguments],
        "RunAtLoad": True,
        "StartInterval": 5,
        "ThrottleInterval": 2,
    })
    path.parent.mkdir(parents=True, exist_ok=True)
    created = False
    try:
        with path.open("xb") as plist:
            created = True
            plist.write(data)
    except FileExistsError:
        if path.read_bytes() != data:
            raise RuntimeError(f"Automatic forwarding already has a setup for port {port}. Use --uninstall first.")
    if not loaded:
        try:
            command(launchctl, "bootstrap", domain, str(path))
        except RuntimeError:
            if created:
                path.unlink()
            raise


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8766, help="computer loopback port (default 8766)")
    parser.add_argument("--serial", help="ADB serial when more than one tablet is attached")
    parser.add_argument("--no-open", action="store_true", help="print the browser address")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--close", action="store_true", help="remove this computer's current forwarding rule")
    mode.add_argument("--install", action="store_true", help="restore the USB forward automatically on macOS")
    mode.add_argument("--uninstall", action="store_true", help="turn off automatic USB forwarding on macOS")
    args = parser.parse_args()
    if not 1024 <= args.port <= 65535:
        parser.error("--port must be between 1024 and 65535")
    try:
        if args.uninstall:
            set_automatic_forward(args.port)
            print("Automatic USB forwarding disabled.")
            return
        if args.install and sys.platform != "darwin":
            raise RuntimeError("Automatic USB forwarding requires macOS.")
        adb = shutil.which("adb")
        if adb is None:
            raise RuntimeError("Install Android SDK Platform Tools and put adb on PATH.")
        adb = os.path.abspath(adb)
        select = [adb, "-s", args.serial] if args.serial else [adb, "-d"]
        serial = command(*select, "get-serialno")
        device = [adb, "-s", serial]
        local = "tcp:" + str(args.port)
        remote = "tcp:" + str(DEVICE_PORT)
        existing = [line.split() for line in command(adb, "forward", "--list").splitlines()]
        correct = [serial, local, remote]
        if args.close:
            if correct in existing:
                command(*device, "forward", "--remove", local)
            return
        if correct not in existing:
            command(*device, "forward", "--no-rebind", local, remote)
        if args.install:
            set_automatic_forward(args.port, [adb, serial, local, remote])
            print("Automatic USB forwarding enabled for this Thor.")
        address = "http://127.0.0.1:" + str(args.port) + "/"
        print(address)
        if not args.no_open:
            webbrowser.open(address)
    except (OSError, RuntimeError) as error:
        parser.exit(1, str(error) + "\n")


if __name__ == "__main__":
    main()
