"""Audit Android copy without a device. Run from repository root with Python 3."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

base = Path("app/src/main")
def strings(folder):
    root = ET.parse(base / "res" / folder / "strings.xml")
    values = {}
    for entry in root.findall("string"):
        key = entry.attrib["name"]
        assert key not in values, key
        values[key] = "".join(entry.itertext())
    return values

en, de = strings("values"), strings("values-de")
assert en.keys() == de.keys(), en.keys() ^ de.keys()
def tokens(value):
    return sorted(re.findall(r"%(?:\d+\$)?(?:\.\d+)?[dfs]", value))
src = "\n".join(p.read_text() for p in (base / "kotlin").rglob("*.kt"))
for key in en:
    assert tokens(en[key]) == tokens(de[key]), key
    if key.startswith(("faq_", "help_")):
        assert en[key].strip() and de[key].strip(), key
        assert re.search(r"R\.string\." + key + r"\b",src), key
for key in re.findall(r"(?<!android\.)R\.string\.(\w+)",src):
    assert key in en, key
print(len(en),"matched DE/EN strings with matching format parameters")
