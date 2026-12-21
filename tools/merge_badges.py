#!/usr/bin/env python3
"""Converts the badge research table into app/src/main/assets/badges/wikidex.tsv.

Input  (research, git-ignored): group|index|spanishName|url|crop|palette|notes
Output (committed):             group|index|spanishName|file

Only the WikiDex file name is kept. The app computes the URL with WikiDex.url(file), which uses the MD5 of the
underscored name; this script checks that the computed URL equals the url column of every row and stops if not.
Rows whose crop is not "full" are rejected: the app draws each file as one badge.

Usage:
  python tools/merge_badges.py <badges.tsv> [-o app/src/main/assets/badges/wikidex.tsv]
"""
import argparse
import hashlib
import os
import sys
import urllib.parse

CDN = "https://images.wikidexcdn.net/mwuploads/wikidex/"


def wikidex_url(file_name):
    """Same algorithm as WikiDex.url in RemoteFiles.kt (URLEncoder, '+' as %20, '/' kept)."""
    name = file_name.strip().replace(" ", "_")
    digest = hashlib.md5(name.encode("utf-8")).hexdigest()
    encoded = urllib.parse.quote_plus(name, safe="*")
    encoded = encoded.replace("+", "%20").replace("%2F", "/")
    return f"{CDN}{digest[0]}/{digest[:2]}/{encoded}"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("input")
    parser.add_argument("-o", "--out", default=os.path.join("app", "src", "main", "assets", "badges", "wikidex.tsv"))
    args = parser.parse_args()

    out_lines = []
    seen = set()
    with open(args.input, encoding="utf-8") as handle:
        header = handle.readline().rstrip("\n").split("|")
        for raw in handle:
            if not raw.strip():
                continue
            cells = dict(zip(header, raw.rstrip("\n").split("|")))
            group, index, name = cells["group"].strip(), cells["index"].strip(), cells["spanishName"].strip()
            url, crop = cells["url"].strip(), cells["crop"].strip()
            if crop != "full":
                raise SystemExit(f"unsupported crop {crop!r} for {group} {index}")
            prefix = CDN
            if not url.startswith(prefix):
                raise SystemExit(f"unexpected URL for {group} {index}: {url}")
            file_name = urllib.parse.unquote(url.rsplit("/", 1)[1])
            if wikidex_url(file_name) != url:
                raise SystemExit(f"WikiDex.url mismatch for {group} {index}: {file_name}\n  {wikidex_url(file_name)}\n  {url}")
            key = (group, int(index))
            if key in seen:
                raise SystemExit(f"duplicate badge {group} {index}")
            seen.add(key)
            out_lines.append(f"{group}|{index}|{name}|{file_name}")

    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    with open(args.out, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("\n".join(out_lines) + "\n")
    groups = {}
    for line in out_lines:
        group = line.split("|")[0]
        groups[group] = groups.get(group, 0) + 1
    print(f"wrote {len(out_lines)} badge rows to {args.out}; every computed URL matches the research url column")
    for group in groups:
        print(f"  {group}: {groups[group]}")


if __name__ == "__main__":
    sys.exit(main())
