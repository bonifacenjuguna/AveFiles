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
