# Prints the centre "x y" of the first node in a uiautomator dump whose text or content-desc matches.
import re, sys, xml.etree.ElementTree as ET
want = sys.argv[2]
for n in ET.parse(sys.argv[1]).iter("node"):
    if want in (n.get("content-desc") or "") or want == (n.get("text") or "") or (n.get("text") or "").startswith(want + " ·"):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        print((x1 + x2) // 2, (y1 + y2) // 2); break
