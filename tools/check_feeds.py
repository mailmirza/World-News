"""Checks each feed address: does it load, is it RSS/Atom, how many stories,
newest date, and whether stories carry photos. Prints one GitHub notice."""
import re, sys, urllib.request, xml.etree.ElementTree as ET
from email.utils import parsedate_to_datetime
from datetime import datetime, timezone

UA = "Mozilla/5.0 (Linux; Android 9; Android TV) AppleWebKit/537.36 Chrome/120.0 Safari/537.36 NewsFeedsTV/1.0"

def check(url):
    try:
        req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "application/rss+xml, application/xml, text/xml, */*"})
        with urllib.request.urlopen(req, timeout=20) as r:
            code, body = r.status, r.read()
    except Exception as e:
        return f"FAIL {type(e).__name__}: {str(e)[:60]}"
    start = body.find(b"<")
    try:
        root = ET.fromstring(body[start:])
    except Exception as e:
        return f"HTTP {code} not XML ({str(e)[:40]})"
    items = [el for el in root.iter() if el.tag.split('}')[-1] in ("item", "entry")]
    title = next((el.text for el in root.iter() if el.tag.split('}')[-1] == "title" and el.text), "?")
    dates = []
    for it in items:
        for ch in it:
            t = ch.tag.split('}')[-1]
            if t in ("pubDate", "published", "updated", "date") and ch.text:
                try:
                    d = parsedate_to_datetime(ch.text.strip()) if t == "pubDate" else datetime.fromisoformat(ch.text.strip().replace("Z", "+00:00"))
                    if d.tzinfo is None: d = d.replace(tzinfo=timezone.utc)
                    dates.append(d)
                except Exception:
                    pass
                break
    photos = 0
    for it in items:
        s = ET.tostring(it, encoding="unicode")
        if re.search(r"(media:content|media:thumbnail|\}content|\}thumbnail|enclosure)[^>]*(url=)", s) or re.search(r"<img|&lt;img", s, re.I):
            photos += 1
    newest = max(dates).strftime("%Y-%m-%d") if dates else "no dates"
    return f"OK {len(items)} items, newest {newest}, photos {photos}/{len(items)}, title '{title.strip()[:40]}'"

lines = []
for raw in open(sys.argv[1]):
    u = raw.strip()
    if not u or u.startswith("#"):
        continue
    res = check(u)
    print(u, "->", res)
    lines.append(f"{res} <- {u}")
msg = "%0A".join(l.replace("%", "%25").replace("\n", " ") for l in lines)
print(f"::notice title=Feed check::{msg}")
