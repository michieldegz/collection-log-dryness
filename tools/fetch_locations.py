"""Fetches the {{LocLine}} map data (spawn coordinates per drop version) of wiki NPC pages into a cache.

gen_all.py uses it to turn location-specific drop tables (e.g. "Jelly#Wilderness Slayer Cave") into
region-gated npc triggers: a LocLine's "dropversion" names the drop table its spawns use.

Usage: python3 fetch_locations.py pages.txt locations_cache.json
  pages.txt: one wiki page name per line (gen_all.py writes the list it needs to <out dir>/location_pages.txt)
Pages already in the cache are skipped.
"""
import json
import re
import sys
import time
import urllib.parse
import urllib.request

pages_path, out_path = sys.argv[1:3]
pages = [p.strip() for p in open(pages_path, encoding='utf-8') if p.strip()]
try:
    cache = json.load(open(out_path, encoding='utf-8'))
except FileNotFoundError:
    cache = {}


def parse_loclines(text):
    out = []
    for m in re.finditer(r'\{\{\s*LocLine(.*?)\n\}\}', text, re.S):
        fields = {}
        for line in m.group(1).split('\n'):
            f = re.match(r'\s*\|\s*(\w+)\s*=(.*)$', line)
            if f:
                fields[f.group(1)] = f.group(2).strip()
        coords = [[int(x), int(y)] for x, y in re.findall(r'x:\s*(\d+)\s*,\s*y:\s*(\d+)', m.group(1))]
        loc = re.sub(r'\{\{[^}]*\}\}', '', fields.get('location', ''))
        loc = re.sub(r'\[\[(?:[^\]|]*\|)?([^\]]*)\]\]', r'\1', loc).replace('()', '').strip()
        out.append({'name': fields.get('name', ''), 'location': loc, 'dropversion': fields.get('dropversion', ''),
                    'plane': fields.get('plane', ''), 'mapID': fields.get('mapID', ''), 'coords': coords})
    return out


for n, page in enumerate(pages):
    if page in cache:
        continue
    url = 'https://oldschool.runescape.wiki/w/%s?action=raw&redirect=yes' % urllib.parse.quote(page.replace(' ', '_'))
    req = urllib.request.Request(url, headers={'User-Agent': 'dryness-plugin-research'})
    for attempt in range(4):
        try:
            text = urllib.request.urlopen(req, timeout=30).read().decode('utf-8')
            break
        except Exception:
            time.sleep(2 * (attempt + 1))
    else:
        print('FAILED', page)
        continue
    redirect = re.match(r'#REDIRECT\s*\[\[([^\]#]+)', text, re.I)
    if redirect:
        target = redirect.group(1).strip()
        url = 'https://oldschool.runescape.wiki/w/%s?action=raw' % urllib.parse.quote(target.replace(' ', '_'))
        text = urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'dryness-plugin-research'}),
                                      timeout=30).read().decode('utf-8')
    cache[page] = parse_loclines(text)
    time.sleep(0.15)
json.dump(cache, open(out_path, 'w', encoding='utf-8'), indent=0, ensure_ascii=False)
print('done', len(cache))
