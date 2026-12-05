"""Fetches every wiki drop source (dropsline bucket) for the collection log items in clog_sections.json.

Usage: python3 fetch_drops.py clog_sections.json drops_cache.json
Items already in the cache are skipped; delete the cache (or an entry) to refetch.
"""
import json, sys, time, urllib.parse, urllib.request
from item_aliases import ITEM_ALIASES
sections = json.load(open(sys.argv[1]))
out_path = sys.argv[2]
try:
    cache = json.load(open(out_path))
except FileNotFoundError:
    cache = {}
items = sorted({i for k, v in sections.items() if k != 'All Pets'
                for i in (v['items'] if isinstance(v, dict) else v)})
items = sorted(set(items) | {ITEM_ALIASES[i] for i in items if i in ITEM_ALIASES})
for n, item in enumerate(items):
    if item in cache:
        continue
    q = "bucket('dropsline').select('page_name','drop_json').where('item_name',%s).limit(500).run()" % json.dumps(item).replace('"', "'") if "'" not in item else \
        "bucket('dropsline').select('page_name','drop_json').where('item_name',\"%s\").limit(500).run()" % item
    url = 'https://oldschool.runescape.wiki/api.php?action=bucket&format=json&query=' + urllib.parse.quote(q)
    req = urllib.request.Request(url, headers={'User-Agent': 'dryness-plugin-research'})
    for attempt in range(4):
        try:
            d = json.load(urllib.request.urlopen(req, timeout=30))
            break
        except Exception as e:
            time.sleep(2 * (attempt + 1))
    else:
        print('FAILED', item); continue
    if 'error' in d:
        print('ERR', item, d['error']); continue
    cache[item] = [json.loads(r['drop_json']) for r in d.get('bucket', [])]
    if n % 50 == 0:
        json.dump(cache, open(out_path, 'w')); print(n, len(items), flush=True)
    time.sleep(0.15)
json.dump(cache, open(out_path, 'w'))
print('done', len(cache))
