#!/usr/bin/env python3
"""Writes the listed extensions into the website's extensions page, so crawlers that run no scripts see them.

The Website workflow runs this just before it publishes site/; the page's own script then draws the same list
again from catalog.json. Nothing it writes is committed.
"""
import html
import json
import pathlib
import re

SITE = pathlib.Path(__file__).resolve().parent.parent / "site" / "extensions"
MARK = "<!-- extensions -->"


def card(x, websites):
    e = lambda s: html.escape(str(s))
    out = ['<article class="ext">']
    icon = x.get("icon", "")
    if icon.startswith("icons/") and (SITE / icon).is_file():
        out.append(f'<img src="{e(icon)}" alt="" width="64" height="64">')
    by = "By " + x["author"] + (", " + x["license"] if x.get("license") else "")
    price = x.get("price") or ("On Google Play" if x.get("distribution") == "play" else "Free")
    out.append(f'<div class="body"><h3>{e(x["name"])}</h3><div class="by">{e(by)}</div>')
    out.append(f'<div class="price">{e(price)}</div><p class="desc">{e(x["description"])}</p>')
    for label, key in (("Asks to", "capabilities"), ("Tags", "tags")):
        if x.get(key):
            out.append(f'<p class="by">{label}: {e(", ".join(x[key]))}</p>')
    website = websites.get(x.get("package"))
    if website:
        out.append(f'<a href="{e(website)}" rel="noopener">Website</a> &middot; ')
    if str(x.get("source", "")).startswith("https://"):
        out.append(f'<a href="{e(x["source"])}" rel="noopener">Source</a>')
    out.append("</div></article>")
    return "".join(out)


def main():
    catalog = json.loads((SITE / "catalog.json").read_text(encoding="utf-8"))
    # A line naming a package and no version withdraws the whole extension.
    revoked = {r.get("package") for r in catalog.get("revoked", []) if "version_code" not in r}
    listed = [x for x in catalog.get("extensions", []) if x.get("package") not in revoked]
    page = SITE / "index.html"
    text = page.read_text(encoding="utf-8")
    if MARK not in text:
        raise SystemExit(f"{page}: no {MARK} marker")
    websites = json.loads(re.search(r"var WEBSITES = (\{.*?\});", text).group(1))
    text = text.replace(MARK, "\n".join(card(x, websites) for x in listed))
    text = text.replace("Loading the list…", f"{len(listed)} listed")
    page.write_text(text, encoding="utf-8")
    print(f"rendered {len(listed)} extensions")


if __name__ == "__main__":
    main()
