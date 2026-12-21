#!/usr/bin/env python3
"""Generates app/src/main/assets/dex/move_types.tsv: the type of every move, with the earlier types it had.

One line per move, tab separated:
  <move id> TAB <Spanish name, exactly as PKHeX writes it> TAB <current Spanish type> TAB <earlier types>

<earlier types> is a comma separated list of <last generation>:<type> pairs, meaning that in every generation up to
and including that one the move had that type (e.g. Bite is "1:Normal", Curse is "4:???", Charm is "5:Normal").
A generation not covered by any pair uses the current type. Empty when the type never changed.

Sources (facts only, no artwork):
  - Spanish names: PKHeX.Core resources, text_Moves_es.txt at the tag the project uses (26.08.26 = NuGet 26.8.26).
    Line n+1 of the file is move id n. The file is GPL-licensed upstream; only the names are used.
  - Types and their changes: PokeAPI data/v2/csv/{moves,move_changelog,version_groups,types}.csv (BSD-3-Clause,
    github.com/PokeAPI/pokeapi). move_changelog.type_id is the type the move had BEFORE the listed version group.

Usage:
  python tools/gen_move_types.py                                  # downloads everything at the pinned revisions
  python tools/gen_move_types.py --pkhex-es <file> --csv <folder> # offline, already downloaded
"""
import argparse
import csv
import sys
import urllib.request
from pathlib import Path

PKHEX_SHA = "74b88906e935e4a52d6d9243b8e373056409c738"  # tag 26.08.26
PKHEX_ES = (
    f"https://raw.githubusercontent.com/kwsch/PKHeX/{PKHEX_SHA}/"
    "PKHeX.Core/Resources/text/other/es/text_Moves_es.txt"
)
POKEAPI_SHA = "acf7a9d3a061c6865648e8dc6ce970ae664962fc"
POKEAPI_BASE = f"https://raw.githubusercontent.com/PokeAPI/pokeapi/{POKEAPI_SHA}/data/v2/csv/"
CSV_FILES = ["moves", "move_changelog", "version_groups", "types"]

# PokeAPI type identifier -> the Spanish name the app receives in PokemonInfo.types (PKHeX Spanish strings).
SPANISH_TYPES = {
    "normal": "Normal", "fighting": "Lucha", "flying": "Volador", "poison": "Veneno", "ground": "Tierra",
    "rock": "Roca", "bug": "Bicho", "ghost": "Fantasma", "steel": "Acero", "fire": "Fuego", "water": "Agua",
    "grass": "Planta", "electric": "Eléctrico", "psychic": "Psíquico", "ice": "Hielo", "dragon": "Dragón",
    "dark": "Siniestro", "fairy": "Hada", "unknown": "???", "stellar": "Estelar",
}


def read_text(url: str) -> str:
    request = urllib.request.Request(url, headers={"User-Agent": "SaveDex-move-generator"})
    return urllib.request.urlopen(request, timeout=60).read().decode("utf-8")


def read_csv(name: str, folder: str | None) -> list[dict]:
    if folder:
        text = (Path(folder) / f"{name}.csv").read_text(encoding="utf-8")
    else:
        text = read_text(POKEAPI_BASE + name + ".csv")
    return list(csv.DictReader(text.splitlines()))


def earlier_types(moves: list[dict], changelog: list[dict], groups: dict[int, int], types: dict[int, str]) -> dict[int, list[tuple[int, str]]]:
    """For each move id: [(last generation, type)] taken from the changelog, lowest generation first."""
    result: dict[int, list[tuple[int, str]]] = {}
    for row in changelog:
        type_id = row["type_id"]
        if not type_id:
            continue  # this version group did not change the type
        group = int(row["changed_in_version_group_id"])
        generation = groups[group]
        result.setdefault(int(row["move_id"]), []).append((generation - 1, types[int(type_id)]))
    for pairs in result.values():
        pairs.sort()
    return result


def build(pkhex_lines: list[str], moves: list[dict], changelog: list[dict], groups: dict[int, int], types: dict[int, str]) -> list[str]:
    history = earlier_types(moves, changelog, groups, types)
    out = ["id\tname\ttype\tearlier"]
    seen: dict[str, tuple[int, str]] = {}
    for move in moves:
        move_id = int(move["id"])
        if move_id >= len(pkhex_lines):
            continue  # PokeAPI's Z-moves (ids from 10001) have no PKHeX name
        name = pkhex_lines[move_id].rstrip("\r\n")
        if not name:
            continue
        current = types[int(move["type_id"])]
        if name in seen and seen[name][1] != current:
            print(f"warning: '{name}' is move {seen[name][0]} ({seen[name][1]}) and move {move_id} ({current})", file=sys.stderr)
        seen.setdefault(name, (move_id, current))
        earlier = ",".join(f"{gen}:{kind}" for gen, kind in history.get(move_id, []))
        out.append(f"{move_id}\t{name}\t{current}\t{earlier}")
    return out


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--pkhex-es", help="text_Moves_es.txt already downloaded")
    parser.add_argument("--csv", help="folder with the already downloaded PokeAPI CSV files")
    parser.add_argument("--out", default=str(Path(__file__).resolve().parent.parent / "app/src/main/assets/dex/move_types.tsv"))
    args = parser.parse_args()

    pkhex_text = Path(args.pkhex_es).read_text(encoding="utf-8") if args.pkhex_es else read_text(PKHEX_ES)
    # Line 0 is the "(None)" entry; line n is move n.
    pkhex_lines = pkhex_text.splitlines()

    data = {name: read_csv(name, args.csv) for name in CSV_FILES}
    groups = {int(r["id"]): int(r["generation_id"]) for r in data["version_groups"]}
    types = {int(r["id"]): SPANISH_TYPES[r["identifier"]] for r in data["types"] if r["identifier"] in SPANISH_TYPES}
    lines = build(pkhex_lines, data["moves"], data["move_changelog"], groups, types)

    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")
    print(f"wrote {len(lines) - 1} moves to {out}")


if __name__ == "__main__":
    main()
