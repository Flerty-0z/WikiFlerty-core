import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(__file__))
ROOT = sys.argv[1]
OUT = sys.argv[2]
CYR = re.compile(r"[А-Яа-яЁё]")


def unescape(src):
    out = []
    i = 0
    while i < len(src):
        c = src[i]
        if c == "\\" and i + 1 < len(src):
            n = src[i + 1]
            m = {"n": "\n", "t": "\t", "r": "\r", "b": "\b"}
            if n == "u":
                out.append(chr(int(src[i + 2:i + 6], 16)))
                i += 6
                continue
            out.append(m.get(n, n))
            i += 2
            continue
        out.append(c)
        i += 1
    return "".join(out)


lit = r'"((?:[^"\\\n]|\\.)*)"'
patterns = [
    re.compile(r"\btr\(\s*" + lit),
    re.compile(r"Lang\.plural\([^,]+,\s*" + lit + r"\s*,\s*" + lit + r"\s*,\s*" + lit),
    re.compile(r"^\s+[A-Z][A-Za-z]+\(\"[a-z]+\",\s*" + lit + r"\s*,\s*" + lit, re.M),
]
keys = {}
for dp, _, fs in os.walk(ROOT):
    for f in fs:
        if not f.endswith(".kt"):
            continue
        code = open(os.path.join(dp, f), encoding="utf-8").read()
        for p in patterns:
            for m in p.finditer(code):
                for g in m.groups():
                    if g is None:
                        continue
                    k = unescape(g)
                    if CYR.search(k):
                        keys[k] = 1
                        if "$" in g:
                            print("TEMPLATE LEFT", f, g[:60])
json.dump(sorted(keys), open(OUT, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
print(len(keys))
