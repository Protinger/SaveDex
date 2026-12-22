"""Cuts Fusion Pixel 10px (SIL OFL 1.1) down to what each language needs.

Usage: python cjk.py <folder with fusion-pixel-10px-proportional-*.otf> <app/src/main/res/font>
Letters left out fall back to the system font.
"""
import sys
from pathlib import Path

from fontTools import subset
from fontTools.ttLib import TTFont


def of_codec(codec, leads, trails):
    out = set()
    for a in leads:
        for b in trails:
            try:
                out.update(map(ord, bytes((a, b)).decode(codec)))
            except UnicodeDecodeError:
                pass
    return out


LATIN = set(range(0x20, 0x250)) | set(range(0x2010, 0x2060)) | {0x2190, 0x2191, 0x2192, 0x2193, 0x2640, 0x2642, 0x20BD}
FULL_WIDTH = set(range(0x3000, 0x3100)) | set(range(0xFF00, 0xFFF0))
EUC = range(0xA1, 0xFF)
KEEP = {
    "ja": LATIN | FULL_WIDTH | of_codec("euc_jp", EUC, EUC),
    "ko": LATIN | FULL_WIDTH | set(range(0x3131, 0x318F)) | set(range(0xAC00, 0xD7A4)),
    "zh_hans": LATIN | FULL_WIDTH | of_codec("gb2312", EUC, EUC) | set(map(ord, "废枭栎椪潟瞭菫赝")),  # the last ones appear in names
}

source, target = map(Path, sys.argv[1:])
for language, letters in KEEP.items():
    font = TTFont(source / f"fusion-pixel-10px-proportional-{language}.otf")
    cut = subset.Subsetter(subset.Options(layout_features=["kern"], notdef_outline=True))
    cut.populate(unicodes=letters)
    cut.subset(font)
    for record in font["name"].names:
        if record.nameID in (1, 3, 4, 6, 16):
            record.string = f"SaveDexPixel-{language}" if record.nameID == 6 else f"SaveDex Pixel {language}"
    path = target / f"savedex_pixel_{language[:2]}.otf"
    font.save(path)
    print(path.name, path.stat().st_size, len(font.getBestCmap()), font["head"].unitsPerEm, font["hhea"].ascent, font["hhea"].descent)
