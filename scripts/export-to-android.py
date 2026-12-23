#!/usr/bin/env python3
"""
One-step Mac -> Android exporter for SearchDroid.
Reads Search data from ~/Library/Application Support/Search/ (and any Search export
files on Desktop/Downloads) and bundles everything into a single file:
    ~/Desktop/SearchDroid-Mac-Transfer.json
"""

import csv
import json
import os
import re
import subprocess
import sys
from pathlib import Path

HOME = Path.home()
APP_SUPPORT = HOME / "Library" / "Application Support" / "Search"
OUT_FILE = HOME / "Desktop" / "SearchDroid-Mac-Transfer.json"


def read_json(path: Path):
    try:
        if path.exists():
            return json.loads(path.read_text(encoding="utf-8"))
    except Exception:
        pass
    return None


def parse_bookmarks_html(path: Path):
    if not path.exists():
        return []
    html = path.read_text(encoding="utf-8", errors="ignore")
    pattern = re.compile(r'<A\s+[^>]*HREF="([^"]+)"[^>]*>(.*?)</A>', re.I | re.S)
    items = []
    for url, title in pattern.findall(html):
        url = url.strip()
        clean_title = re.sub(r"<[^>]+>", "", title).strip() or url
        if url.startswith(("http://", "https://")):
            items.append({"title": clean_title, "url": url, "folder": "", "profileId": "default"})
    return items


def parse_passwords_csv(path: Path):
    if not path.exists():
        return []
    accounts = []
    with path.open("r", encoding="utf-8", errors="ignore", newline="") as f:
        reader = csv.reader(f)
        rows = list(reader)
        for row in rows[1:]:
            if len(row) >= 4 and row[1].strip() and row[3]:
                accounts.append({
                    "siteName": row[0].strip() or row[1].strip(),
                    "url": row[1].strip(),
                    "username": row[2].strip(),
                    "password": row[3],
                })
    return accounts


def main():
    bundle = {
        "format": "searchdroid-backup",
        "version": 1,
        "settings": {},
        "profiles": [{"id": "default", "name": "Personal"}],
        "spaces": [{"id": "default-space", "name": "General", "colour": 0, "profileId": "default"}],
        "tabs": [],
        "bookmarks": [],
        "history": [],
        "hidden": {},
        "accounts": [],
    }

    # 1. Settings (from Search Settings.json on Desktop/Downloads if exported)
    for folder in [HOME / "Desktop", HOME / "Downloads", APP_SUPPORT]:
        s = read_json(folder / "Search Settings.json")
        if isinstance(s, dict) and s.get("format") == "search-settings":
            bundle["settings"] = s
            break

    # 2. Hidden elements (Curtain)
    for name in ["curtain.json", "Curtain.json", "hidden.json"]:
        h = read_json(APP_SUPPORT / name)
        if isinstance(h, dict):
            bundle["hidden"].update(h)

    # 3. History
    for folder in [HOME / "Desktop", HOME / "Downloads", APP_SUPPORT]:
        for name in ["History.json", "history.json"]:
            hist = read_json(folder / name)
            if isinstance(hist, dict) and isinstance(hist.get("history"), list):
                bundle["history"] = hist["history"]
                break

    # 4. Bookmarks HTML
    for folder in [HOME / "Desktop", HOME / "Downloads", APP_SUPPORT]:
        for name in ["Search Bookmarks.html", "Bookmarks.html"]:
            bms = parse_bookmarks_html(folder / name)
            if bms:
                bundle["bookmarks"].extend(bms)

    # 5. Spaces & Tabs
    for folder in [HOME / "Desktop", HOME / "Downloads", APP_SUPPORT]:
        for name in ["Search Spaces.json", "Spaces.json", "spaces.json"]:
            sp = read_json(folder / name)
            if isinstance(sp, dict) and sp.get("format") == "search-spaces":
                profiles, spaces, tabs = [], [], []
                for pi, p in enumerate(sp.get("profiles", [])):
                    pid = f"mac-profile-{pi}"
                    profiles.append({"id": pid, "name": p.get("name", "Personal")})
                    for si, s in enumerate(p.get("spaces", [])):
                        sid = f"mac-space-{pi}-{si}"
                        spaces.append({"id": sid, "name": s.get("name", "Space"), "colour": s.get("colour", 0), "profileId": pid})
                        for pin in s.get("pins", []):
                            if pin.get("url"):
                                tabs.append({"url": pin["url"], "title": pin.get("title", pin["url"]), "isPinned": True, "spaceId": sid})
                        for tab in s.get("tabs", []):
                            if tab.get("url"):
                                tabs.append({"url": tab["url"], "title": tab.get("title", tab["url"]), "isPinned": False, "spaceId": sid})
                if profiles:
                    bundle["profiles"] = profiles
                if spaces:
                    bundle["spaces"] = spaces
                bundle["tabs"].extend(tabs)
                break

    # 6. Optional Passwords CSV (passed as argument or on Desktop/Downloads)
    csv_candidates = [Path(a) for a in sys.argv[1:] if a.endswith(".csv")] + [
        HOME / "Desktop" / "Passwords.csv",
        HOME / "Downloads" / "Passwords.csv",
    ]
    for csv_path in csv_candidates:
        accs = parse_passwords_csv(csv_path)
        if accs:
            bundle["accounts"].extend(accs)
            break

    OUT_FILE.write_text(json.dumps(bundle, indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"Created {OUT_FILE}")
    print(
        f"  Spaces: {len(bundle['spaces'])}, Tabs: {len(bundle['tabs'])}, "
        f"Bookmarks: {len(bundle['bookmarks'])}, History: {len(bundle['history'])}, "
        f"Accounts: {len(bundle['accounts'])}"
    )

    # Optional: auto-push to Android Download/ if adb device is connected
    try:
        res = subprocess.run(["adb", "get-state"], capture_output=True, text=True, timeout=2)
        if res.returncode == 0 and "device" in res.stdout:
            subprocess.run(["adb", "push", str(OUT_FILE), "/sdcard/Download/SearchDroid-Mac-Transfer.json"], check=True)
            print("Pushed directly to connected Android phone (/sdcard/Download/SearchDroid-Mac-Transfer.json)!")
    except Exception:
        pass

    print("\nNext: Send SearchDroid-Mac-Transfer.json to your phone (AirDrop/Drive/USB) and tap 'Import Mac File' in SearchDroid Settings.")


if __name__ == "__main__":
    main()
