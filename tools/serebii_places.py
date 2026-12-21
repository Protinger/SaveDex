#!/usr/bin/env python3
"""Adds in-game Serebii PokéEarth screenshots to app/src/main/assets/places/wikidex.tsv.

Serebii's PokéEarth pages (https://www.serebii.net/pokearth/<region>/<slug>.shtml) show the in-game map of each
place. The first "/pokearth/maps/<folder>/<file>" image on a page is the place picture. Each region maps to the
folder of the game it was captured from:

  kanto -> kanto-lgpe (LGPE)     johto -> johto-hgss (HGSS)     hoenn -> hoenn-oras (ORAS)
  sinnoh -> sinnoh-bdsp (BDSP)   unova -> unova (BW, B2W2)      kalos -> kalos (XY)
  alola -> alola (SM, USUM)      galar -> galar (SWSH)          paldea -> paldea (SV)
  hisui -> hisui (PLA)

Rows are written as "group|spanishName|serebii:pokearth/maps/<folder>/<file>". The app downloads them with
PlaceNames.urlFor (PlacePicture.kt). WikiDex rows keep their bare file names.

Pipeline (each stage is cached under --work, so reruns make no new requests):
1. Read the research tables (group|spanishName|englishName) and map each English name to a Serebii slug from the
   region index. Names are normalised: accents removed, case folded, only [a-z0-9] kept, so "Route 4" -> route4,
   "Mt. Moon" -> mtmoon, "Diglett's Cave" -> diglettscave. A trailing parenthetical is tried as a fallback.
2. Fetch each page and take its first maps image. The folder must be the group's game folder; other folders are
   logged and skipped.
3. Download each picked image, check HTTP 200 and an image content type, read its width and height from the file
   header, and drop images under 200x150.
4. Merge into the table, one row per (group, spanishName):
   - missing row                                   -> added
   - row from the untagged pass (fill_places_rows.tsv) with tier 1, 2 or 3 (sibling, untagged, last resort)
                                                   -> replaced
   - row from the untagged pass with tier 0 (same game tagged) -> kept, unless it is a guide scan (the Alola route
     maps "(Alola)" with "(p. N)" callouts, "_full" scans) -> replaced
   - research row whose file name carries only a sibling game's tag (BW<->B2W2, SM<->USUM, RS<->E, DP<->PT)
                                                   -> replaced
   - anything else                                 -> kept
   Serebii picks never replace rows of another group. Output is sorted by (group, spanishName), as merge_places.py.

Usage:
  python tools/serebii_places.py --probe-older            # check older-generation PokéEarth folders
  python tools/serebii_places.py                          # dry run: fetch, verify, report, no table change
  python tools/serebii_places.py --write                  # also rewrite the table
  python tools/serebii_places.py --sample 24              # copy a sample of picks into <work>/check for viewing

Requests to serebii.net are limited to one per second and send a browser User-Agent, as Serebii requires.
"""
import argparse
import json
import random
import re
import shutil
import sys
import time
import unicodedata
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DEFAULT_WORK = ROOT / ".claude" / "swarm" / "v3" / "serebii_check"
TABLE = ROOT / "app" / "src" / "main" / "assets" / "places" / "wikidex.tsv"
GEN_FILES = [ROOT / ".claude" / "swarm" / "v3" / "places_gen1to5.txt",
             ROOT / ".claude" / "swarm" / "v3" / "places_gen6to9.txt"]
FILL_FILE = ROOT / ".claude" / "swarm" / "v3" / "fill_places_rows.tsv"

BASE = "https://www.serebii.net"
USER_AGENT = "Mozilla/5.0"
DELAY_SECONDS = 1.1
MIN_SIZE = (200, 150)
SEREBII_PREFIX = "serebii:"

# Group code -> (Serebii region, folder under /pokearth/maps/ that holds that game's screenshots).
GROUP_SOURCE = {
    "LGPE": ("kanto", "kanto-lgpe"),
    "HGSS": ("johto", "johto-hgss"),
    "ORAS": ("hoenn", "hoenn-oras"),
    "BDSP": ("sinnoh", "sinnoh-bdsp"),
    "BW": ("unova", "unova"),
    "B2W2": ("unova", "unova"),
    "XY": ("kalos", "kalos"),
    "SM": ("alola", "alola"),
    "USUM": ("alola", "alola"),
    "SWSH": ("galar", "galar"),
    "SV": ("paldea", "paldea"),
    "PLA": ("hisui", "hisui"),
}

# Game tags in WikiDex file names that belong to a sibling game (the same mapping as tools/fill_places.py SIBLING).
SIBLING = {"RS": "E", "E": "RS", "DP": "PT", "PT": "DP", "BW": "B2W2", "B2W2": "BW", "SM": "USUM", "USUM": "SM"}
# Name tokens that identify a game in a WikiDex file name, mapped to the groups they belong to.
FILE_GAME_TOKENS = {
    "rubi": {"RS"}, "zafiro": {"RS"}, "rojofuego": {"FRLG"}, "verdehoja": {"FRLG"}, "platino": {"PT"},
    "corazonoro": {"HGSS"}, "almaplata": {"HGSS"}, "omegarubi": {"ORAS"}, "alfazafiro": {"ORAS"},
    "negro2": {"B2W2"}, "blanco2": {"B2W2"}, "n2b2": {"B2W2"}, "b2n2": {"B2W2"}, "ultrasol": {"USUM"},
    "ultraluna": {"USUM"}, "escarlata": {"SV"}, "leyendasarceus": {"PLA"},
}
# Ambiguous words ("negro", "blanco", "sol", "x", "oro", ...) are deliberately left out: they are common in
# Spanish place names. Files named with them keep their row.

PAGE_CACHE = "pages"
IMAGE_CACHE = "img"
_last_request = [0.0]


def fold(text):
    """Lower-case ASCII with accents removed."""
    decomposed = unicodedata.normalize("NFKD", text)
    return "".join(ch for ch in decomposed if not unicodedata.combining(ch)).lower()


def norm(text):
    """Key used to match English place names with Serebii slugs: only [a-z0-9] survive."""
    return re.sub(r"[^a-z0-9]", "", fold(text))


def throttle():
    wait = DELAY_SECONDS - (time.monotonic() - _last_request[0])
    if wait > 0:
        time.sleep(wait)
    _last_request[0] = time.monotonic()


def http_get(url):
    """Returns (status, content_type, body) using curl. Non-2xx responses are returned, not raised.

    curl is used instead of urllib because Python's bundled certificate store rejects serebii.net on the machine
    this was written on (self-signed chain), while curl uses the system store. Status 0 means no response.
    """
    throttle()
    with tempfile.TemporaryDirectory() as scratch:
        body_path = Path(scratch) / "body"
        result = subprocess.run(
            ["curl", "-s", "-L", "-m", "60", "-A", USER_AGENT, "-o", str(body_path),
             "-w", "%{http_code}\n%{content_type}", url],
            capture_output=True, text=True, check=False)
        if result.returncode != 0:
            return 0, "", b""
        status_text, _, content_type = result.stdout.partition("\n")
        body = body_path.read_bytes() if body_path.exists() else b""
        return int(status_text or 0), content_type.strip(), body


def cached_get(work, folder, url, name):
    """GET with an on-disk cache. Returns (status, content_type, body)."""
    path = work / folder / name
    meta = path.with_suffix(path.suffix + ".meta.json")
    if path.exists() and meta.exists():
        info = json.loads(meta.read_text(encoding="utf-8"))
        return info["status"], info["content_type"], path.read_bytes()
    status, content_type, body = http_get(url)
    if status == 200:
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(body)
        meta.write_text(json.dumps({"status": status, "content_type": content_type, "url": url}), encoding="utf-8")
    return status, content_type, body


def image_size(data):
    """Width and height from a PNG, GIF or JPEG header, or None."""
    if data[:8] == b"\x89PNG\r\n\x1a\n" and len(data) >= 24:
        return int.from_bytes(data[16:20], "big"), int.from_bytes(data[20:24], "big")
    if data[:6] in (b"GIF87a", b"GIF89a") and len(data) >= 10:
        return int.from_bytes(data[6:8], "little"), int.from_bytes(data[8:10], "little")
    if data[:2] == b"\xff\xd8":
        i = 2
        while i + 9 < len(data):
            if data[i] != 0xFF:
                i += 1
                continue
            marker = data[i + 1]
            if marker == 0xFF:
                i += 1
                continue
            if marker in (0xD8, 0x01) or 0xD0 <= marker <= 0xD7:
                i += 2
                continue
            length = int.from_bytes(data[i + 2:i + 4], "big")
            if marker in (0xC0, 0xC1, 0xC2, 0xC3, 0xC5, 0xC6, 0xC7, 0xC9, 0xCA, 0xCB, 0xCD, 0xCE, 0xCF):
                height = int.from_bytes(data[i + 5:i + 7], "big")
                width = int.from_bytes(data[i + 7:i + 9], "big")
                return width, height
            i += 2 + length
    return None


def load_region_slugs(work, region):
    """Map of normalised slug -> Serebii page path, read from the region index page."""
    status, _, body = cached_get(work, PAGE_CACHE, f"{BASE}/pokearth/{region}/", f"index_{region}.html")
    if status != 200:
        raise SystemExit(f"region index {region} returned {status}")
    html = body.decode("latin-1")
    slugs = {}
    for match in re.finditer(rf'pokearth/{region}/([^"\s<>]+?)\.shtml', html):
        slug = match.group(1)
        if slug == "index":
            continue
        slugs.setdefault(norm(slug), f"/pokearth/{region}/{slug}.shtml")
    return slugs


IMAGE_PATH = re.compile(r"pokearth/maps/([^/\"'\s<>]+)/([^\"'\s<>]+\.(?:png|jpg|jpeg|gif))", re.IGNORECASE)


def first_map_image(html):
    match = IMAGE_PATH.search(html)
    return (match.group(1), match.group(2)) if match else None


def read_research_rows():
    """(group, spanishName, englishName) from both research tables, first occurrence wins."""
    rows = {}
    for path in GEN_FILES:
        for line in path.read_text(encoding="utf-8").splitlines():
            if not line.strip():
                continue
            group, spanish, english = line.split("|")
            rows.setdefault((group, strip_numeric(spanish)), english)
    return rows


def strip_numeric(name):
    return re.sub(r"\s+\(\d+\)$", "", name.strip())


def resolve(slugs, english):
    """Serebii page path for an English name, trying the full name, then without a trailing parenthetical."""
    for candidate in (english, re.sub(r"\s*\([^()]*\)\s*$", "", english)):
        key = norm(candidate)
        if key and key in slugs:
            return slugs[key]
    return None


def collect_picks(work, research):
    """One record per research row: the page, the picked image and the reason when there is none."""
    region_slugs = {}
    page_images = {}
    picks = []
    for (group, spanish), english in sorted(research.items()):
        if group not in GROUP_SOURCE:
            continue
        region, folder = GROUP_SOURCE[group]
        if region not in region_slugs:
            region_slugs[region] = load_region_slugs(work, region)
        record = {"group": group, "spanish": spanish, "english": english, "region": region,
                  "folder": folder, "page": "", "image": "", "status": ""}
        page = resolve(region_slugs[region], english)
        if page is None:
            record["status"] = "no-page"
            picks.append(record)
            continue
        record["page"] = page
        if page not in page_images:
            name = "page_" + re.sub(r"[^A-Za-z0-9.]+", "_", page.strip("/")) + ".html"
            status, _, body = cached_get(work, PAGE_CACHE, BASE + page, name)
            page_images[page] = first_map_image(body.decode("latin-1")) if status == 200 else None
        image = page_images[page]
        if image is None:
            record["status"] = "no-image"
        elif image[0] != folder:
            record["status"] = f"other-folder:{image[0]}"
            record["image"] = f"{image[0]}/{image[1]}"
        else:
            record["image"] = f"{image[0]}/{image[1]}"
            record["status"] = "candidate"
        picks.append(record)
    return picks


def verify_images(work, picks):
    """Downloads each candidate image, checks status, content type and size, and stores the result on the record."""
    checked = {}
    for record in picks:
        if record["status"] != "candidate":
            continue
        image = record["image"]
        if image not in checked:
            folder, name = image.split("/", 1)
            url = f"{BASE}/pokearth/maps/{image}"
            path_name = f"{folder}__{name}"
            status, content_type, body = cached_get(work, IMAGE_CACHE, url, path_name)
            size = image_size(body) if status == 200 else None
            ok_type = content_type.lower().startswith("image/")
            if status != 200 or not ok_type:
                verdict = f"http-{status}-{content_type or 'none'}"
            elif size is None:
                verdict = "unreadable"
            elif size[0] < MIN_SIZE[0] or size[1] < MIN_SIZE[1]:
                verdict = "too-small"
            else:
                verdict = "ok"
            checked[image] = {"verdict": verdict, "width": size[0] if size else 0,
                              "height": size[1] if size else 0, "bytes": len(body),
                              "content_type": content_type, "file": f"{IMAGE_CACHE}/{path_name}"}
        result = checked[image]
        record["status"] = result["verdict"]
        record.update({"width": result["width"], "height": result["height"], "bytes": result["bytes"],
                       "content_type": result["content_type"], "file": result["file"]})
    return picks


def read_fill_tiers():
    """(group, spanish) -> (file, tier) for rows of the untagged pass."""
    tiers = {}
    lines = FILL_FILE.read_text(encoding="utf-8").splitlines()
    for line in lines[1:]:
        if not line.strip():
            continue
        cells = line.split("|")
        tiers[(cells[0], cells[1])] = (cells[2], cells[5])
    return tiers


def is_sibling_file(group, file_name):
    """True when the file name names only games that are not this group's game (and a sibling game)."""
    tokens = re.split(r"[^a-z0-9]+", fold(Path(file_name).stem))
    owners = set()
    for token in tokens:
        owners |= FILE_GAME_TOKENS.get(token, set())
    return bool(owners) and group not in owners and SIBLING.get(group) in owners


GUIDE_SCAN = re.compile(r"\(Alola\)|_full\.|numeradas|Mezcla_de_R|Planta_baja", re.IGNORECASE)


def is_guide_scan(file_name):
    """Annotated strategy-guide maps and scans, which the brief replaces even when tagged: the Alola route maps
    with "(p. N)" callouts ("Ruta 10 (Alola).png"), and "_full" scans such as "Ruta_17_full.jpg"."""
    return bool(GUIDE_SCAN.search(file_name))


def read_table():
    rows = {}
    for line in TABLE.read_text(encoding="utf-8").splitlines():
        if not line.strip():
            continue
        group, spanish, file_name = line.split("|")
        rows[(group, spanish)] = file_name
    return rows


def merge(table, fill_tiers, picks):
    """Returns (new table, change records)."""
    usable = {(p["group"], p["spanish"]): p for p in picks if p["status"] == "ok"}
    result = dict(table)
    changes = []
    for key, pick in sorted(usable.items()):
        group, spanish = key
        new_value = SEREBII_PREFIX + "pokearth/maps/" + pick["image"]
        if key not in table:
            result[key] = new_value
            changes.append((group, spanish, "added", "", new_value))
            continue
        old_value = table[key]
        if key in fill_tiers:
            tier = fill_tiers[key][1]
            if tier != "0":
                result[key] = new_value
                changes.append((group, spanish, f"replaced-fill-tier-{tier}", old_value, new_value))
            elif is_guide_scan(old_value):
                result[key] = new_value
                changes.append((group, spanish, "replaced-guide-scan", old_value, new_value))
            continue
        if is_sibling_file(group, old_value):
            result[key] = new_value
            changes.append((group, spanish, "replaced-sibling-file", old_value, new_value))
    return dict(sorted(result.items())), changes


def write_table(table):
    text = "".join(f"{group}|{spanish}|{file_name}\n" for (group, spanish), file_name in table.items())
    TABLE.write_text(text, encoding="utf-8", newline="\n")


def probe_older(work):
    """Looks for older-generation PokéEarth folders. Returns the folders that serve an image."""
    folders = ["kanto-frlg", "kanto-rby", "kanto-rbgy", "johto-gs", "johto-gsc", "johto-c", "hoenn-rse",
               "hoenn-rs", "hoenn-e", "sinnoh-dp", "sinnoh-dppt", "sinnoh-pt", "unova-bw", "unova-b2w2",
               "alola-sm", "alola-usum", "kalos-xy", "galar-swsh", "paldea-sv", "hisui-pla"]
    found = []
    for folder in folders:
        for name in ("4.jpg", "4.png", "1.jpg", "1.png"):
            status, content_type, _ = http_get(f"{BASE}/pokearth/maps/{folder}/{name}")
            if status == 200 and content_type.startswith("image/"):
                found.append(f"{folder}/{name}")
                break
    (work / "older_probe.txt").write_text("\n".join(found) + "\n", encoding="utf-8")
    return found


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--work", type=Path, default=DEFAULT_WORK, help="scratch folder for caches and reports")
    parser.add_argument("--write", action="store_true", help="rewrite app/src/main/assets/places/wikidex.tsv")
    parser.add_argument("--sample", type=int, default=0, help="copy this many picks into <work>/check")
    parser.add_argument("--probe-older", action="store_true", help="only probe older-generation folders")
    args = parser.parse_args(argv)
    work = args.work
    work.mkdir(parents=True, exist_ok=True)

    if args.probe_older:
        print("older folders with an image:", probe_older(work) or "none")
        return 0

    research = read_research_rows()
    picks = verify_images(work, collect_picks(work, research))
    with (work / "serebii_picks.tsv").open("w", encoding="utf-8", newline="\n") as handle:
        handle.write("group|spanish|english|region|folder|page|image|status|width|height|bytes\n")
        for p in picks:
            handle.write("|".join(str(p.get(k, "")) for k in
                                  ("group", "spanish", "english", "region", "folder", "page", "image",
                                   "status", "width", "height", "bytes")) + "\n")

    table = read_table()
    fill_tiers = read_fill_tiers()
    merged, changes = merge(table, fill_tiers, picks)
    with (work / "changes.tsv").open("w", encoding="utf-8", newline="\n") as handle:
        handle.write("group|spanish|action|old|new\n")
        for change in changes:
            handle.write("|".join(change) + "\n")

    counts = {}
    for p in picks:
        counts[p["status"]] = counts.get(p["status"], 0) + 1
    print("research rows:", len(research), "| status:", dict(sorted(counts.items())))
    actions = {}
    for change in changes:
        actions[(change[0], change[2])] = actions.get((change[0], change[2]), 0) + 1
    for (group, action), n in sorted(actions.items()):
        print(f"  {group:6} {action:26} {n}")

    if args.sample:
        check = work / "check"
        check.mkdir(exist_ok=True)
        usable = [p for p in picks if p["status"] == "ok"]
        for p in random.Random(7).sample(usable, min(args.sample, len(usable))):
            source = work / p["file"]
            target = check / f"{p['group']}_{re.sub(r'[^A-Za-z0-9]+', '_', p['spanish'])}_{source.name}"
            shutil.copyfile(source, target)
        print("sample copied to", check)

    if args.write:
        write_table(merged)
        print("table rows:", len(merged), "written to", TABLE)
    else:
        print("dry run; table not written (use --write)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
