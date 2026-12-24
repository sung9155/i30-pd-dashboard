"""docs/install/kit/en.json: the app's own English for the words its renderer (dash.js) can show.  python en.py"""
import json, pathlib
R = pathlib.Path(__file__).resolve().parents[3]; K = R / "docs/install/kit"
js = (K / "dash.js").read_text(encoding="utf-8")
en = json.loads((R / "translations/en.json").read_text(encoding="utf-8"))
used = {k: v for k, v in en.items() if k != v and any(json.dumps(k, ensure_ascii=a) in js for a in (False, True))}
(K / "en.json").write_text(json.dumps(used, ensure_ascii=False, separators=(",", ":")), encoding="utf-8", newline="\n")
print(len(used), "of", len(en), "words", (K / "en.json").stat().st_size, "B")
