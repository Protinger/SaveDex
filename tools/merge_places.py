#!/usr/bin/env python3
"""Merges the WikiDex place research tables into app/src/main/assets/places/wikidex.tsv.

Output lines: group|spanishName|file   (facts only: group code, Spanish place name, WikiDex file name).

Rules:
- Rows with confidence "low" are dropped when a better row exists for the same group and name.
- Names are stored without a trailing numeric suffix (" (2)"), the way the bridge's Places.New.CleanName
  trims them. Names with other parentheticals are kept whole; the app also tries the name without its
  trailing parenthetical, so both forms match.
- Special rows (@centro, @tienda, @gimnasio:<town>) are kept as they are.
- One row per (group, name): high beats medium beats low; first occurrence wins on ties.

Usage:
  python tools/merge_places.py <g1to3.tsv> <g4to5.tsv> <g6to9.tsv> [-o app/src/main/assets/places/wikidex.tsv]
"""
import argparse
import os
import re
import sys

RANK = {"high": 0, "medium": 1, "low": 2}
NUMERIC_SUFFIX = re.compile(r"\s+\(\d+\)$")


def read_rows(path):
    with open(path, encoding="utf-8") as handle:
        lines = [line.rstrip("\n") for line in handle if line.strip()]
    header = lines[0].split("|")
    for line in lines[1:]:
        cells = line.split("|")
        if len(cells) != len(header):
            raise SystemExit(f"{path}: bad column count: {line!r}")
        yield dict(zip(header, cells))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("inputs", nargs=3)
    parser.add_argument("-o", "--out", default=os.path.join("app", "src", "main", "assets", "places", "wikidex.tsv"))
    args = parser.parse_args()

    best = {}   # (group, name) -> (rank, order, file)
    order = 0
    for path in args.inputs:
        for row in read_rows(path):
            group = row["group"].strip()
            name = row["spanishName"].strip()
            file_name = row["file"].strip()
            confidence = row["confidence"].strip().lower()
            if not name.startswith("@"):
                name = NUMERIC_SUFFIX.sub("", name)
            if not group or not name or not file_name or "|" in name or "|" in file_name:
                raise SystemExit(f"invalid row in {path}: {row}")
            key = (group, name)
            candidate = (RANK.get(confidence, 2), order, file_name)
            order += 1
            if key not in best or candidate[:2] < best[key][:2]:
                best[key] = candidate

    lines = sorted(
        (f"{group}|{name}|{file_name}" for (group, name), (_, _, file_name) in best.items()),
        key=lambda line: (line.split("|")[0], line.split("|")[1]),
    )
    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    with open(args.out, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("\n".join(lines) + "\n")

    groups = {}
    for line in lines:
        groups[line.split("|")[0]] = groups.get(line.split("|")[0], 0) + 1
    print(f"wrote {len(lines)} rows to {args.out}")
    for group in sorted(groups):
        print(f"  {group}: {groups[group]}")


if __name__ == "__main__":
    sys.exit(main())
