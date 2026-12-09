"""
Fetches the item id of every tracked item (plus a few group icons) from the OSRS Wiki, for the panel's icons.

Usage: python3 fetch_item_ids.py ../src/main/resources/com/skillingdryness/sources.json \
           ../src/main/resources/com/skillingdryness/item_ids.json \
           [../src/main/resources/com/skillingdryness/run_sources.json ...]
Item names in sources.json are wiki page names, so ids are looked up by page name.
"""
import json
import sys
import time
import urllib.parse
import urllib.request

EXTRA = ['Reward casket (master)', 'Slayer helmet', 'Coins']  # group icons

sources_path, out_path = sys.argv[1:3]
# Run models (raids, Barrows, ...) are in their own file: their items need icons too
names = sorted({i for path in [sources_path] + sys.argv[3:] for s in json.load(open(path))['sources'] for i in s['items']}
               | set(EXTRA))
try:
    ids = json.load(open(out_path))
except FileNotFoundError:
    ids = {}


def query(field, value):
    q = "bucket('infobox_item').select('item_id','page_name','item_name','default_version').where(%s,%s).run()" % (
        json.dumps(field), json.dumps(value))
    url = 'https://oldschool.runescape.wiki/api.php?action=bucket&format=json&query=' + urllib.parse.quote(q)
    req = urllib.request.Request(url, headers={'User-Agent': 'dryness-plugin-research'})
    for attempt in range(4):
        try:
            return json.load(urllib.request.urlopen(req, timeout=30)).get('bucket', [])
        except Exception:
            time.sleep(2 * (attempt + 1))
    return []


def pick(rows):
    """First numeric id, preferring the default version."""
    rows = sorted(rows, key=lambda r: not r.get('default_version'))
    for r in rows:
        for i in r.get('item_id') or []:
            if str(i).isdigit():
                return int(i)
    return None


missing = []
for n, name in enumerate(names):
    if name in ids:
        continue
    item_id = pick(query('page_name', name)) or pick(query('item_name', name))
    if item_id:
        ids[name] = item_id
    else:
        missing.append(name)
    if n % 100 == 0:
        json.dump(ids, open(out_path, 'w'), indent=0, sort_keys=True)
        print(n, len(names), flush=True)
    time.sleep(0.1)
json.dump(ids, open(out_path, 'w'), indent=0, sort_keys=True)
print('ids', len(ids), 'missing', len(missing), missing[:20])
