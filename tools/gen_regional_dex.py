#!/usr/bin/env python3
"""Generates the Pokédex assets from PokeAPI's CSV data (BSD-3-Clause, github.com/PokeAPI/pokeapi).

Writes, under app/src/main/assets/dex/:
  species.tsv   national number, Spanish name, Spanish type(s):   <n> TAB <name> TAB <type1> [TAB <type2>]
  regional.tsv  one line per regional Pokédex, species in regional order (the regional number is the first number plus the position; Black and White start at 0 with Victini):
                <key> TAB <Spanish title> TAB <first regional number> TAB <national,numbers,comma,separated>

Only facts (numbers, names, types) are written; no artwork. The CSV data is PokeAPI's, under its BSD-3-Clause
license (https://github.com/PokeAPi/pokeapi/blob/master/LICENSE.md); keep that credit if the files are redistributed. Usage:
  python tools/gen_regional_dex.py                 # downloads the CSVs from raw.githubusercontent.com
  python tools/gen_regional_dex.py --csv <folder>  # uses already downloaded CSVs (offline)

Source files: data/v2/csv/{pokedexes,pokemon_dex_numbers,pokemon_species_names,pokemon_types,type_names}.csv
"""
import argparse
import csv
import io
import sys
import urllib.request
from pathlib import Path

BASE = "https://raw.githubusercontent.com/PokeAPI/pokeapi/master/data/v2/csv/"
FILES = ["pokedexes", "pokemon_dex_numbers", "pokemon_species_names", "pokemon_types", "type_names"]
SPANISH = "7"  # PokeAPI local_language_id for "es"
MAX_SPECIES = 1025

# PokeAPI identifier -> title shown in the app. The mapping from game to Pokédex lives in the app (RegionalDex.kt).
REGIONAL = {
    "kanto": "Kanto",
    "original-johto": "Johto",
    "updated-johto": "Johto (HeartGold y SoulSilver)",
    "hoenn": "Hoenn",
    "updated-hoenn": "Hoenn (Rubí Omega y Zafiro Alfa)",
    "original-sinnoh": "Sinnoh",
    "extended-sinnoh": "Sinnoh (Platino)",
    "original-unova": "Teselia",
    "updated-unova": "Teselia (Negro 2 y Blanco 2)",
    "kalos-central": "Kalos Central",
    "kalos-coastal": "Kalos Costera",
    "kalos-mountain": "Kalos Montañosa",
    "original-alola": "Alola",
    "updated-alola": "Alola (Ultrasol y Ultraluna)",
    "letsgo-kanto": "Kanto (Let's Go)",
    "galar": "Galar",
    "isle-of-armor": "Isla de la Armadura",
    "crown-tundra": "Nevada Corona",
    "hisui": "Hisui",
    "paldea": "Paldea",
    "kitakami": "Kitakami",
    "blueberry": "Academia Arándano",
}


def read(name, csv_dir):
    if csv_dir:
        text = (Path(csv_dir) / f"{name}.csv").read_text(encoding="utf-8")
    else:
        request = urllib.request.Request(BASE + name + ".csv", headers={"User-Agent": "SaveDex-dex-generator"})
        text = urllib.request.urlopen(request, timeout=60).read().decode("utf-8")
    return list(csv.DictReader(io.StringIO(text)))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--csv", help="folder with the already downloaded CSV files")
    parser.add_argument("--out", default=str(Path(__file__).resolve().parent.parent / "app/src/main/assets/dex"))
    args = parser.parse_args()
    data = {name: read(name, args.csv) for name in FILES}

    names = {int(r["pokemon_species_id"]): r["name"] for r in data["pokemon_species_names"] if r["local_language_id"] == SPANISH}
    type_names = {r["type_id"]: r["name"] for r in data["type_names"] if r["local_language_id"] == SPANISH}
    types = {}
    for r in sorted(data["pokemon_types"], key=lambda r: (int(r["pokemon_id"]), int(r["slot"]))):
        types.setdefault(int(r["pokemon_id"]), []).append(type_names[r["type_id"]])

    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)

    missing = [n for n in range(1, MAX_SPECIES + 1) if n not in names or n not in types]
    if missing:
        sys.exit(f"no Spanish name or type for species {missing}")
    with open(out / "species.tsv", "w", encoding="utf-8", newline="\n") as f:
        for n in range(1, MAX_SPECIES + 1):
            f.write("\t".join([str(n), names[n], *types[n]]) + "\n")

    ids = {r["identifier"]: r["id"] for r in data["pokedexes"]}
    by_dex = {}
    for r in data["pokemon_dex_numbers"]:
        by_dex.setdefault(r["pokedex_id"], []).append((int(r["pokedex_number"]), int(r["species_id"])))
    with open(out / "regional.tsv", "w", encoding="utf-8", newline="\n") as f:
        for key, title in REGIONAL.items():
            entries = sorted(by_dex[ids[key]])
            numbers = [number for number, _ in entries]
            first = numbers[0]
            if first not in (0, 1) or numbers != list(range(first, first + len(entries))):
                sys.exit(f"{key}: regional numbers are not consecutive from 0 or 1")
            species = [s for _, s in entries]
            if any(s < 1 or s > MAX_SPECIES for s in species) or len(set(species)) != len(species):
                sys.exit(f"{key}: species out of range or repeated")
            f.write("\t".join([key, title, str(first), ",".join(map(str, species))]) + "\n")
            print(f"{key}: {len(species)}")
    print(f"species.tsv: {MAX_SPECIES} species; written to {out}")


if __name__ == "__main__":
    main()
