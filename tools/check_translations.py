#!/usr/bin/env python3
"""Checks every translation against values/strings.xml and lists English still typed into Kotlin."""
import re, sys, glob, pathlib, xml.etree.ElementTree as ET
root = pathlib.Path(__file__).resolve().parent.parent / "app/src/main"

def load(path):
    out = {}
    for e in ET.parse(path).getroot():
        text = " ".join("".join(x.itertext()) for x in (e if len(e) else [e]))
        out[e.get("name")] = sorted(set(re.findall(r"%(?:\d\$)?[.\d]*[sdf]", text)))
    return out

base, failed = load(root / "res/values/strings.xml"), False
for path in sorted(root.glob("res/values-*/strings.xml")):
    name = path.parent.name
    if name.startswith("values-en"):  # spelling overrides only
        continue
    other = load(path)
    problems = [f"missing {k}" for k in base if k not in other and k != "app_name"]
    problems += [f"unknown {k}" for k in other if k not in base]
    problems += [f"placeholders differ {k}" for k in other if k in base and other[k] != base[k]]
    failed |= bool(problems)
    print(f"{name}: {len(problems)} problem(s)", *problems, sep="\n  ")

def values(path):
    return {e.get("name"): "".join(e.itertext()) for e in ET.parse(path).getroot() if e.tag == "string"}

def plain(v):
    v = v[1:-1] if len(v) > 1 and v[0] == v[-1] == '"' else v.strip()
    return v.replace("\\'", "'").replace('\\"', '"')

def rules(file, name):
    """The (words looked for, icon) lines of an icon chooser in Kotlin."""
    text = (root / "kotlin/app/avefiles" / file).read_text(encoding="utf-8")
    body = text[text.index(f"fun {name}("):]
    lines = [l.strip().split("->", 1) for l in body[:body.index("\n}\n")].split("\n") if "->" in l and "fun " not in l]
    if len(lines) < 10:
        sys.exit(f"cannot read {name}; update tools/check_translations.py")
    return lines

def icon(chooser, label):
    word = label.lower()
    for test, result in chooser:
        py = re.sub(r"has\(([^)]*)\)", r"any(p in l for p in [\1])", test.strip())
        py = re.sub(r"'(.)' in word", r"'\1' in l", py).replace('word.endsWith("×")', 'l.endswith("×")')
        py = py.replace("word ==", "l ==").replace("l.length", "len(l)").replace("||", " or ").replace("&&", " and ")
        if py == "else" or eval(py, {"l": word}):
            return result + str("resize" in word) if "resize" in result else result

choosers = [rules("ui/Parts.kt", "iconFor"), rules("ui/screens/ImageEditor.kt", "pillIcon")]
english = {k: plain(v) for k, v in values(root / "res/values/strings.xml").items()}
for path in sorted(root.glob("res/values*/strings.xml")):
    name, problems = path.parent.name, []
    for key, v in re.findall(r'name="([^"]+)"[^>]*>(.*?)</(?:string|item)>', path.read_text(encoding="utf-8")):
        if not (v.startswith('"') and v.endswith('"')) and (v != v.strip() or "  " in v):
            problems.append(f"spaces would be lost, add double quotes: {key}")
    if name != "values" and not name.startswith("values-en") and path.name == "strings.xml":
        other = {k: plain(v) for k, v in values(path).items()}
        # The same reverse lookup as Words.english.
        same = {}
        for key, source in english.items():
            text = other.get(key, source)
            if "%" not in text:
                same.setdefault(text, []).append(source)
        back = {text: max(all_, key=all_.count) for text, all_ in same.items()}
        for key, source in english.items():
            text = other.get(key, source)
            if "%" not in text and any(icon(c, back[text]) != icon(c, source) for c in choosers):
                problems.append(f'wrong icon for {key}: "{text}" reads back as "{back[text]}", not "{source}"')
        lang = name.split("-")[1]
        policy, own = root / "assets/privacy.txt", root / f"assets/privacy-{lang}.txt"
        heads = lambda f: sum(l.startswith("## ") for l in f.read_text(encoding="utf-8").splitlines())
        if not own.exists() or heads(own) != heads(policy):
            problems.append(f"assets/privacy-{lang}.txt is missing or has different headings")
    if problems:
        failed = True
        print(f"{name}:", *problems, sep="\n  ")

for f in glob.glob(str(root / "kotlin/**/*.kt"), recursive=True):
    for bad in re.findall(r'"[^"\n]*%[,.0-9]*[df][^"\n]*"\.format\((?![^)\n]*(?:Locale|locale))', open(f, encoding="utf-8").read()):
        failed = True
        print(f"{pathlib.Path(f).name}: number formatted without Words.locale(): {bad}")

# A rough count: quoted text that starts with a capital and has a space in it.
left = {}
for f in glob.glob(str(root / "kotlin/**/*.kt"), recursive=True):
    n = len(re.findall(r'"[A-Z][a-z’]* [^"\n]+"', open(f, encoding="utf-8").read()))
    if n:
        left[pathlib.Path(f).name] = n
print(f"Possible hardcoded English: {sum(left.values())} in {len(left)} files")
for f, n in sorted(left.items(), key=lambda x: -x[1]):
    print(f"  {n:4} {f}")
sys.exit(failed)
