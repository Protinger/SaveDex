#!/usr/bin/env python3
"""Second matching pass for places that merge_places.py left without a WikiDex picture.

Run it AFTER tools/merge_places.py: that script rebuilds app/src/main/assets/places/wikidex.tsv from the
three research tables and would drop the rows added here. This script only ever adds rows whose
(group, spanishName) key is not already in wikidex.tsv.

Inputs:
  --files   plain list of every WikiDex file name, one per line (the `list=allimages` dump, underscores, no "File:").
  --missing the three places_missing_*.txt lists (group|spanishName|...; "#" lines are comments; hint columns ignored).
  --gen     the research tables places_gen1to5.txt and places_gen6to9.txt (used for the family rule).
  --tsv     the current wikidex.tsv (existing keys are kept and never duplicated).
Outputs:
  --audit   TSV with one line per added row: group|spanishName|file|width|height|tier|tags|url  (for review).
  --merge   also rewrites --tsv with the new rows added (sorted by group, name, as merge_places.py does).
  --cache   JSON cache of WikiDex imageinfo results (sizes), so reruns do not hit the API again.

Matching rules
- Candidate: an image file (.png, .jpg, .jpeg only) whose name, with underscores as spaces and accents and case
  folded, equals the Spanish place name, optionally followed by a game tag or up to three descriptor words.
  Numeric suffixes such as "_2" are ignored (they are variants of the same place).
- Rejected when the part after the name contains: mapa, map, objetos, interes, pinball, anime, EP<digits> or a bare
  EP token (anime episode stills), TCG/TCGP, carta, HOME, GO, Masters, Sugimori, ilustracion, artwork, arte, art,
  sprite, icono, icon, logo, cafe, manga, pelicula, concepto, concept, localizacion, ubicacion, boceto, dibujo,
  and Ash, Rumble, UNITE, Quest, Pokedex, Ranger, OST, promo. Also rejected: any all-caps code that is not in
  GAME_TAGS (VP04, PLB, 3DS, G6, ...), because its game is unknown.
- Game tags (GAME_TAGS) map to sets of group codes. For a row in group G:
    tier 0  the tag set contains G                       (same game)
    tier 1  the tag set contains SIBLING[G]               (RS<->E, DP<->PT, BW<->B2W2, SM<->USUM)
    tier 3  the tag set contains LAST_RESORT[G]           (G1 -> FRLG, C -> HGSS; used only if nothing else fits)
    otherwise rejected: tagged for another game.
- Untagged files (tier 2) are accepted when:
    * G is in an open region (BW, B2W2 Unova; XY Kalos; SM, USUM Alola; SWSH Galar; PLA Hisui; SV Paldea) and the
      name occurs in the research tables only in that region's groups; or
    * the place name appears in the research tables only in groups of one family, and that family is G's family.
      Families: Kanto {G1, FRLG, LGPE}, Johto {C, HGSS}, Hoenn {RS, E, ORAS}, Sinnoh {DP, PT, BDSP}.
- EXCLUDED_FILES lists files rejected after visual review (official painted artwork).
- Size: imageinfo must be at least 200x150 (160x144 for G1 and C groups). Candidates are tried in rank order:
  tier, then fewer descriptor words, then .png before .jpg/.jpeg, then shorter file name.
- The hint column of places_missing_g4to5.txt is not used: its game is unknown (as the list header says).

Usage:
  python tools/fill_places.py --files <files.txt> \
      --missing .claude/swarm/v3/places_missing_g1to3.txt .claude/swarm/v3/places_missing_g4to5.txt \
                .claude/swarm/v3/places_missing_g6to9.txt \
      --gen .claude/swarm/v3/places_gen1to5.txt .claude/swarm/v3/places_gen6to9.txt \
      --tsv app/src/main/assets/places/wikidex.tsv \
      --audit .claude/swarm/v3/fill_places_rows.tsv --cache .claude/swarm/v3/fill_places_sizes.json --merge

Network: uses https://www.wikidex.net/api.php (prop=imageinfo, 50 titles per call, 1 s pause, back-off on 429).
"""
import argparse
import json
import os
import re
import subprocess
import sys
import time
import unicodedata
import urllib.parse

API = "https://www.wikidex.net/api.php"
USER_AGENT = "SaveDex"
IMAGE_EXTENSIONS = (".png", ".jpg", ".jpeg")
BATCH = 50

SIBLING = {"RS": "E", "E": "RS", "DP": "PT", "PT": "DP", "BW": "B2W2", "B2W2": "BW", "SM": "USUM", "USUM": "SM"}
LAST_RESORT = {"G1": "FRLG", "C": "HGSS"}
OPEN_REGIONS = {"BW", "B2W2", "XY", "SM", "USUM", "SWSH", "PLA", "SV"}
# Groups of each open region. An untagged file is accepted only when the place name occurs in the research
# tables in these groups alone, so a generic name ("Liga Pokémon") cannot pick up another region's screenshot.
REGION_GROUPS = {
    "BW": {"BW", "B2W2"}, "B2W2": {"BW", "B2W2"}, "XY": {"XY"}, "SM": {"SM", "USUM"}, "USUM": {"SM", "USUM"},
    "SWSH": {"SWSH"}, "PLA": {"PLA"}, "SV": {"SV"},
}
# Files rejected after visual review (see the fill_check notes in the report): official painted artwork
# that the name rules cannot catch.
EXCLUDED_FILES = {"Melemele.png"}
FAMILY = {
    "G1": "kanto", "FRLG": "kanto", "LGPE": "kanto",
    "C": "johto", "HGSS": "johto",
    "RS": "hoenn", "E": "hoenn", "ORAS": "hoenn",
    "DP": "sinnoh", "PT": "sinnoh", "BDSP": "sinnoh",
}

# Normalised tag token -> group codes it belongs to. Keys are fold()ed.
GAME_TAGS = {
    "raam": {"G1"}, "ra": {"G1"}, "am": {"G1"},
    "amarillo": {"G1"}, "rojo": {"G1"}, "azul": {"G1"},
    "opc": {"C"}, "op": {"C"}, "cristal": {"C"}, "oro": {"C"}, "plata": {"C"},
    "rz": {"RS"}, "rze": {"RS", "E"}, "e": {"E"},
    "rfvh": {"FRLG"},
    "dp": {"DP"}, "dppt": {"DP", "PT"}, "pt": {"PT"},
    "hgss": {"HGSS"}, "hg": {"HGSS"}, "ss": {"HGSS"},
    "nb": {"BW"}, "bn": {"BW"}, "negro": {"BW"}, "blanco": {"BW"},
    "n2b2": {"B2W2"}, "b2n2": {"B2W2"}, "b2": {"B2W2"}, "n2": {"B2W2"},
    "xy": {"XY"}, "roza": {"ORAS"}, "sl": {"SM"}, "usul": {"USUM"},
    "lgpe": {"LGPE"}, "epec": {"SWSH"}, "dbpr": {"BDSP"}, "lpa": {"PLA"},
    "ev": {"SV"}, "sv": {"SV"},
}
# Region names in parentheses ("Ruta 3 (Alola)") tag the file with the games of that region.
REGION_TAGS = {
    "alola": {"SM", "USUM"}, "galar": {"SWSH"}, "kalos": {"XY"}, "teselia": {"BW", "B2W2"},
    "unova": {"BW", "B2W2"}, "paldea": {"SV"}, "hisui": {"PLA"},
    "kanto": {"G1", "FRLG", "LGPE"}, "johto": {"C", "HGSS"}, "hoenn": {"RS", "E", "ORAS"},
    "sinnoh": {"DP", "PT", "BDSP"},
}
# "Negro 2" / "Blanco 2" are the B2W2 versions of the BW tags.
NUMBERED_TAG_WORDS = {"negro", "blanco"}

REJECT_TOKENS = {
    "mapa", "map", "maps", "objetos", "objeto", "interes", "pinball", "anime", "tcg", "tcgp", "carta",
    "home", "go", "masters", "sugimori", "ilustracion", "artwork", "arte", "art", "sprite", "sprites",
    "icono", "icon", "logo", "cafe", "manga", "pelicula", "concepto", "concept", "localizacion", "ubicacion",
    "boceto", "dibujo", "ash", "rumble", "unite", "quest", "pokedex", "ranger", "ost", "promo",
    "ep",
}
REJECT_EP_DIGITS = re.compile(r"^ep\d+$")
MAX_DESCRIPTORS = 3
NUMERIC_SUFFIX = re.compile(r"\s+\(\d+\)$")
MIN_SIZE = (200, 150)
MIN_SIZE_G1_C = (160, 144)
GROUP_ORDER = ["G1", "C", "RS", "E", "FRLG", "DP", "PT", "HGSS", "BW", "B2W2",
               "XY", "ORAS", "SM", "USUM", "LGPE", "SWSH", "BDSP", "PLA", "SV"]


def fold(text):
    """Accent-free, case-folded form used for every comparison."""
    decomposed = unicodedata.normalize("NFKD", text)
    return "".join(ch for ch in decomposed if not unicodedata.combining(ch)).casefold()


def raw_tokens(text):
    """Letter/digit runs. Underscores, spaces, parentheses and hyphens separate tokens."""
    text = re.sub(r"RF-VH", "RFVH", text, flags=re.IGNORECASE)
    return re.findall(r"[^\W_]+", text)


def strip_ext(file_name):
    return file_name.rsplit(".", 1)[0]


def is_image(file_name):
    return file_name.lower().endswith(IMAGE_EXTENSIONS)


def split_cells(line):
    return [cell.strip() for cell in line.rstrip("\r\n").split("|")]


def read_missing(paths):
    """Rows to match. A trailing numeric suffix (" (2)") is dropped, as merge_places.py and the app do."""
    rows = []
    seen = set()
    for path in paths:
        with open(path, encoding="utf-8") as handle:
            for line in handle:
                if not line.strip() or line.startswith("#"):
                    continue
                group, name = split_cells(line)[:2]
                name = NUMERIC_SUFFIX.sub("", name)
                if name.startswith("@") or name.startswith("(") or group not in GROUP_ORDER:
                    continue
                if (group, name) not in seen:
                    seen.add((group, name))
                    rows.append((group, name))
    return rows


def read_families(paths):
    """folded name -> set of families in which the name appears in the research tables.

    The table also keeps the groups in GROUPS_BY_NAME (folded name -> set of group codes).
    """
    families = {}
    for path in paths:
        with open(path, encoding="utf-8") as handle:
            for line in handle:
                if not line.strip() or line.startswith("#"):
                    continue
                cells = split_cells(line)
                group, name = cells[0], cells[1]
                if name.startswith("@") or group not in FAMILY:
                    continue
                families.setdefault(fold(name), set()).add(FAMILY[group])
                GROUPS_BY_NAME.setdefault(fold(name), set()).add(group)
    return families


def read_existing(path):
    keys = set()
    lines = []
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            line = line.rstrip("\r\n")
            if not line:
                continue
            lines.append(line)
            group, name = split_cells(line)[:2]
            keys.add((group, name))
    return keys, lines


def index_files(files_path, needed_keys):
    """Maps each needed name key (tuple of folded tokens) to [(file, raw_rest, folded_rest)]."""
    max_len = max(len(key) for key in needed_keys)
    hits = {}
    with open(files_path, encoding="utf-8", errors="replace") as handle:
        for line in handle:
            file_name = line.rstrip("\r\n")
            if not file_name or not is_image(file_name):
                continue
            raw = raw_tokens(strip_ext(file_name))
            folded = [fold(token) for token in raw]
            for k in range(1, min(len(folded), max_len) + 1):
                key = tuple(folded[:k])
                if key in needed_keys:
                    hits.setdefault(key, []).append((file_name, raw[k:], folded[k:]))
    return hits


GROUPS_BY_NAME = {}


def evaluate(group, name_key, candidates, family_of_name):
    """Returns [(tier, rank, file, tags, descriptors)] for one row, best first."""
    results = []
    for file_name, raw_rest, folded_rest in candidates:
        if file_name in EXCLUDED_FILES:
            continue
        if any(token in REJECT_TOKENS or REJECT_EP_DIGITS.match(token) for token in folded_rest):
            continue
        tags = set()
        descriptors = 0
        unknown_code = False
        i = 0
        while i < len(folded_rest):
            token = folded_rest[i]
            if token in NUMBERED_TAG_WORDS and i + 1 < len(folded_rest) and folded_rest[i + 1] == "2":
                tags.add("B2W2")
                i += 2
                continue
            if token in GAME_TAGS:
                tags.update(GAME_TAGS[token])
            elif token in REGION_TAGS:
                tags.update(REGION_TAGS[token])
            elif token.isdigit():
                pass
            elif re.fullmatch(r"[A-Z0-9]{2,}", raw_rest[i]) and not raw_rest[i].isdigit():
                unknown_code = True
            else:
                descriptors += 1
            i += 1
        if unknown_code or descriptors > MAX_DESCRIPTORS:
            continue
        if tags:
            if group in tags:
                tier = 0
            elif SIBLING.get(group) in tags:
                tier = 1
            elif LAST_RESORT.get(group) in tags:
                tier = 3
            else:
                continue  # tagged for another game
        else:
            in_region = group in OPEN_REGIONS and GROUPS_BY_NAME.get(name_key, set()) <= REGION_GROUPS[group]
            allowed = in_region or (group in FAMILY and family_of_name == {FAMILY[group]})
            if not allowed:
                continue
            tier = 2
        extension_rank = 0 if file_name.lower().endswith(".png") else 1
        results.append((tier, (tier, descriptors, extension_rank, len(file_name)), file_name, sorted(tags), descriptors))
    results.sort(key=lambda item: item[1])
    return [(tier, file_name, tags, descriptors) for tier, _, file_name, tags, descriptors in results]


def imageinfo_batch(titles):
    """titles: list of 'File:...' strings. Returns {requested_title: imageinfo dict or None}.

    Uses curl (the system trust store works there; Python's urllib may lack the CA bundle on Windows).
    """
    form = urllib.parse.urlencode({
        "action": "query", "prop": "imageinfo", "iiprop": "size|url", "titles": "|".join(titles),
        "format": "json", "formatversion": "2",
    })
    delay = 10
    for attempt in range(8):
        completed = subprocess.run(
            ["curl", "-s", "-w", "\n%{http_code}", "-A", USER_AGENT, "--data", form, API],
            capture_output=True, text=True, encoding="utf-8", check=False,
        )
        body, _, status = completed.stdout.rpartition("\n")
        if status == "200":
            payload = json.loads(body)
            break
        if status not in ("429", "500", "502", "503", "504", "000") or attempt == 7:
            raise SystemExit(f"WikiDex API failed with HTTP {status}")
        print(f"  HTTP {status}, waiting {delay}s", file=sys.stderr)
        time.sleep(delay)
        delay = min(delay * 2, 240)
    query = payload.get("query", {})
    canonical = {item["from"]: item["to"] for item in query.get("normalized", [])}
    results = {}
    for page in query.get("pages", []):
        info = None
        if not page.get("missing") and page.get("imageinfo"):
            info = page["imageinfo"][0]
        results[page["title"]] = info
    return {title: results.get(canonical.get(title, title)) for title in titles}


def fetch_sizes(files, cache, cache_path):
    todo = [f for f in files if f not in cache]
    for start in range(0, len(todo), BATCH):
        chunk = todo[start:start + BATCH]
        titles = ["File:" + f.replace("_", " ") for f in chunk]
        answers = imageinfo_batch(titles)
        for file_name, title in zip(chunk, titles):
            info = answers.get(title)
            cache[file_name] = (
                {"w": info["width"], "h": info["height"], "url": info["url"]} if info else None
            )
        with open(cache_path, "w", encoding="utf-8") as handle:
            json.dump(cache, handle, ensure_ascii=False, indent=0)
        print(f"  sizes: {min(start + BATCH, len(todo))}/{len(todo)}", file=sys.stderr)
        time.sleep(1)


def size_ok(group, info):
    if not info:
        return False
    min_w, min_h = MIN_SIZE_G1_C if group in ("G1", "C") else MIN_SIZE
    return info["w"] >= min_w and info["h"] >= min_h


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--files", required=True)
    parser.add_argument("--missing", nargs="+", required=True)
    parser.add_argument("--gen", nargs="+", required=True)
    parser.add_argument("--tsv", default=os.path.join("app", "src", "main", "assets", "places", "wikidex.tsv"))
    parser.add_argument("--audit", default=os.path.join(".claude", "swarm", "v3", "fill_places_rows.tsv"))
    parser.add_argument("--cache", default=os.path.join(".claude", "swarm", "v3", "fill_places_sizes.json"))
    parser.add_argument("--merge", action="store_true", help="write the new rows into --tsv")
    parser.add_argument("--no-network", action="store_true", help="use only the cache (no size lookups)")
    args = parser.parse_args()

    existing_keys, existing_lines = read_existing(args.tsv)
    missing = [row for row in read_missing(args.missing) if row not in existing_keys]
    families = read_families(args.gen)
    print(f"missing rows to try: {len(missing)}")

    needed = {}
    for group, name in missing:
        needed.setdefault(tuple(fold(t) for t in raw_tokens(name)), []).append((group, name))
    hits = index_files(args.files, set(needed))

    # Candidate lists per row, in rank order. Sizes are resolved in rounds, one candidate per row per round.
    pending = {}
    for key, rows in needed.items():
        for group, name in rows:
            ranked = evaluate(group, fold(name), hits.get(key, []), families.get(fold(name)))
            pending[(group, name)] = ranked
    cache = {}
    if os.path.exists(args.cache):
        with open(args.cache, encoding="utf-8") as handle:
            cache = json.load(handle)
    chosen = {}
    depth = 0
    while pending and depth < 12:
        wanted = []
        for row, ranked in pending.items():
            if depth < len(ranked):
                wanted.append(ranked[depth][1])
        if wanted and not args.no_network:
            fetch_sizes(sorted(set(wanted)), cache, args.cache)
        still = {}
        for row, ranked in pending.items():
            if depth >= len(ranked):
                continue
            tier, file_name, tags, _ = ranked[depth]
            info = cache.get(file_name)
            if size_ok(row[0], info):
                chosen[row] = (file_name, tier, tags, info)
            else:
                still[row] = ranked
        pending = still
        depth += 1

    new_rows = []
    audit_lines = ["group|spanishName|file|width|height|tier|tags|url"]
    for (group, name), (file_name, tier, tags, info) in sorted(chosen.items()):
        new_rows.append(f"{group}|{name}|{file_name}")
        audit_lines.append(f"{group}|{name}|{file_name}|{info['w']}|{info['h']}|{tier}|{'+'.join(tags)}|{info['url']}")
    with open(args.audit, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("\n".join(audit_lines) + "\n")

    counts = {}
    for group, _ in chosen:
        counts[group] = counts.get(group, 0) + 1
    print(f"added {len(chosen)} of {len(missing)} missing rows; still missing {len(missing) - len(chosen)}")
    for group in GROUP_ORDER:
        if group in counts:
            print(f"  {group}: +{counts[group]}")

    if args.merge and new_rows:
        rows = existing_lines + new_rows
        rows.sort(key=lambda line: tuple(split_cells(line)[:2]))
        with open(args.tsv, "w", encoding="utf-8", newline="\n") as handle:
            handle.write("\n".join(rows) + "\n")
        print(f"wrote {len(rows)} rows to {args.tsv}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
