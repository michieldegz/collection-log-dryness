"""Lists collection log sections and items from the wiki "Collection log" page wikitext.

Takes the Bosses, Raids, Clues, Minigames and Other tabs. gen_all.py decides which sections are tracked.

Usage: python3 clog_items.py clog.txt clog_sections.json
Output: {"<section name>": {"tab": "<tab name>", "items": ["<item>", ...]}, ...}
"""
import json
import re
import sys

TABS = ['Bosses', 'Raids', 'Clues', 'Minigames', 'Other']

t = open(sys.argv[1], encoding='utf-8').read()
start = t.index('\n==Bosses==')
end = t.index('\n==Duplicate entries==')
body = t[start:end]
out = {}
for tab in re.finditer(r'\n==([^=]+)==\n(.*?)(?=\n==[^=]|\Z)', body, re.S):
    tab_name = tab.group(1).strip()
    if tab_name not in TABS:
        continue
    for m in re.finditer(r'\n===([^=]+)===\n(.*?)(?=\n===|\Z)', '\n' + tab.group(2), re.S):
        name = m.group(1).strip()
        items = list(dict.fromkeys(i.strip() for i in re.findall(r'\{\{plinkt?\|([^}|]+)', m.group(2))))
        out[name] = {'tab': tab_name, 'items': items}
json.dump(out, open(sys.argv[2], 'w', encoding='utf-8'), indent=1, ensure_ascii=False)
print(len(out), 'sections', sum(len(v['items']) for v in out.values()), 'items')
