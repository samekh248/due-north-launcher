"""
Builds the workout timer's font files from Kanit (SIL Open Font License).

    pip install fonttools
    python3 tools/make_timer_font.py Kanit-ExtraBoldItalic.ttf app/src/main/res/font/kanit_timer_w800_italic.ttf
    python3 tools/make_timer_font.py Kanit-BoldItalic.ttf      app/src/main/res/font/kanit_timer_w700_italic.ttf

Source files: https://github.com/google/fonts/tree/main/ofl/kanit

What it changes, and why:
- Keeps Latin letters, digits and punctuation only (drops Thai), so the app stays small.
  Anything else falls back to the system font.
- Makes the digits tabular: Kanit has no "tnum" feature, so "1" is much narrower than "0"
  and a centred countdown would wobble sideways every second. Every digit gets the width
  of the widest one, with its shape centred in that width.
- Renames the family to "Kanit Timer", as the licence asks of a modified copy.
"""
import sys

from fontTools import subset
from fontTools.ttLib import TTFont

src, out = sys.argv[1], sys.argv[2]
font = TTFont(src)

# 1. Latin subset.
options = subset.Options()
options.layout_features = ["*"]
options.name_IDs = ["*"]
options.notdef_outline = True
subsetter = subset.Subsetter(options)
subsetter.populate(unicodes=list(range(0x20, 0x7F)) + list(range(0xA0, 0x180)) + [0x2013, 0x2014, 0x2018, 0x2019, 0x201C, 0x201D, 0x2022, 0x2026, 0x00D7, 0x2212])
subsetter.subset(font)

# 2. Tabular digits.
cmap = font.getBestCmap()
glyf, hmtx = font["glyf"], font["hmtx"]
digits = [cmap[ord(d)] for d in "0123456789"]
widest = max(hmtx[g][0] for g in digits)
for name in digits:
    advance, lsb = hmtx[name]
    shift = (widest - advance) // 2
    glyph = glyf[name]
    if shift and glyph.numberOfContours != 0:
        if glyph.isComposite():
            for component in glyph.components:
                component.x += shift
        else:
            glyph.coordinates.translate((shift, 0))
        glyph.recalcBounds(glyf)
    hmtx[name] = (widest, lsb + shift)

# 3. New family name.
for record in font["name"].names:
    if record.nameID in (1, 3, 4, 6, 16):
        text = record.toUnicode()
        text = text.replace("Kanit", "Kanit Timer" if record.nameID != 6 else "KanitTimer")
        record.string = text
font.save(out)
print(f"{out}: digits {widest} units wide")
