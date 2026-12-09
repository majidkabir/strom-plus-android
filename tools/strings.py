"""Writes app/src/main/res/values/strings.xml (English) and values-da/strings.xml (Danish).

English comes from tools/strings_en.txt ("key = text", \\n for new lines) and the iOS app's explanations
(tools/ios_explain.swift). Danish comes from the iOS app's translation table (tools/ios_da.py) so both apps
say the same thing, then tools/strings_da.txt for what the iOS app doesn't have. Missing Danish is listed.

    python3 -I tools/strings.py
"""
import os, re, sys

here = os.path.dirname(os.path.abspath(__file__))
root = os.path.dirname(here)
ns = {}
exec(open(os.path.join(here, "ios_da.py"), encoding="utf-8").read(), ns)
DA, EXPLAIN = ns["DA"], ns["EXPLAIN"]


def read_pairs(name):
    out = {}
    for line in open(os.path.join(here, name), encoding="utf-8"):
        line = line.rstrip("\n")
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        key, _, text = line.partition(" = ")
        out[key.strip()] = text.replace("\\n", "\n")
    return out


def explain_en():
    src = open(os.path.join(here, "ios_explain.swift"), encoding="utf-8").read()
    out = {}
    for m in re.finditer(r'static let (\w+) = String\(localized: """\n(.*?)\n\s*"""\)', src, re.S):
        body = "\n".join(l[4:] if l.startswith("    ") else l for l in m.group(2).split("\n"))
        out[m.group(1)] = body.replace("\\\n", "")
    return out


def to_ios(text):
    """Android placeholders back to iOS ones, to look a string up in the iOS table."""
    t = re.sub(r"%\d+\$s", "%@", text).replace("%s", "%@")
    t = re.sub(r"%\d+\$d", "%lld", t).replace("%d", "%lld")
    return t


def to_android(text, en):
    """iOS placeholders to Android ones, numbered when there are several."""
    n = len(re.findall(r"(?<!%)%(?:\d+\$)?(?:@|lld|s|d)", en))
    i = 0

    def sub(m):
        nonlocal i
        i += 1
        kind = "d" if m.group(0).endswith(("lld", "d")) else "s"
        return f"%{i}${kind}" if n > 1 else f"%{kind}"
    out = re.sub(r"(?<!%)%(?:\d+\$)?(?:@|lld|s|d)", lambda m: "\0" + sub(m) + "\0", text)
    # A lone % (as in "12 %") must be doubled when the string is formatted.
    parts = out.split("\0")
    return "".join(p if i % 2 else p.replace("%%", "\1").replace("%", "%%").replace("\1", "%%") for i, p in enumerate(parts))


def escape(t):
    t = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    t = t.replace("\\", "\\\\").replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n")
    if t.startswith("@") or t.startswith("?"):
        t = "\\" + t
    return t


def write(path, items):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n<!-- Written by tools/strings.py: edit tools/strings_en.txt and tools/strings_da.txt. -->\n<resources>\n')
        for k, v in items:
            plain = "%" in v and not re.search(r"%(\d+\$)?[sd]", v)
            attr = ' formatted="false"' if plain else ""
            if plain:
                v = v.replace("%%", "%")
            f.write(f'    <string name="{k}"{attr}>{escape(v)}</string>\n')
        f.write("</resources>\n")


en = read_pairs("strings_en.txt")
da_extra = read_pairs("strings_da.txt")
explain = explain_en()
en_items, da_items, missing = [], [], []
for k, text in en.items():
    en_items.append((k, to_android(text, text) if "%@" in text or "%lld" in text else text))
    if k in da_extra:
        da_items.append((k, to_android(da_extra[k], text)))
    elif to_ios(text) in DA:
        da_items.append((k, to_android(DA[to_ios(text)], to_ios(text))))
    elif text in DA:
        da_items.append((k, DA[text]))
    else:
        missing.append((k, text))
for name, text in explain.items():
    k = "explain_" + re.sub(r"(?<!^)(?=[A-Z])", "_", name).lower()
    en_items.append((k, text))
    if name in EXPLAIN:
        da_items.append((k, EXPLAIN[name]))
    else:
        missing.append((k, text))
write(os.path.join(root, "app/src/main/res/values/strings.xml"), en_items)
write(os.path.join(root, "app/src/main/res/values-da/strings.xml"), da_items)
print(f"{len(en_items)} strings, {len(da_items)} in Danish")
for k, t in missing:
    print(f"MISSING da: {k} = {t!r}")
