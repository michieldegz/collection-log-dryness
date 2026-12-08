"""Validates sources.json the same way SourcesJsonTest does, so data problems show up without running Gradle.

Usage: python3 validate.py [path/to/sources.json]
Exit code 0 when valid; otherwise every problem is printed and the exit code is 1.

Checks:
  - source ids are unique; every source has a name and a known category; iconSkill (if any) is a Skill name
  - every trigger has exactly one kind: pattern | npc | loot | menuOption (with menuTarget and xp, or objectIds
    and consumes) | xp-only
  - every trigger has a non-empty "label"
  - xp is a RuneLite Skill enum name; regions / excludeRegions are lists of ints
  - patterns compile (Python re) and use no syntax Java's Pattern rejects or reads differently;
    rollsGroup (if any) is within the pattern's groups
  - every trigger has rolls; every roll has exactly one of oneIn (>= 1) or base + skill (Skill enum name,
    base > 99 * 25 so the chance stays positive at level 99)
  - every rolled item is listed in its source's "items"
"""
import json
import os
import re
import sys

# net.runelite.api.Skill (RUNECRAFT, not RUNECRAFTING; SAILING since the Sailing release)
SKILLS = {'ATTACK', 'DEFENCE', 'STRENGTH', 'HITPOINTS', 'RANGED', 'PRAYER', 'MAGIC', 'COOKING', 'WOODCUTTING',
          'FLETCHING', 'FISHING', 'FIREMAKING', 'CRAFTING', 'SMITHING', 'MINING', 'HERBLORE', 'AGILITY', 'THIEVING',
          'SLAYER', 'FARMING', 'RUNECRAFT', 'HUNTER', 'CONSTRUCTION', 'SAILING'}
CATEGORIES = {'Skilling', 'Minigame', 'Boss', 'Clue', 'Slayer', 'Other', 'Sailing'}
KINDS = ('pattern', 'npc', 'loot', 'menuOption')


def java_pattern_problems(p):
    """Constructs that compile in Python but fail or mean something else in java.util.regex.Pattern."""
    problems = []
    if '(?P' in p:
        problems.append('Python-only named group syntax (?P...)')
    if re.search(r'\(\?\(', p):
        problems.append('conditional group (?(...)...) is not supported by Java')
    if '\\N{' in p:
        problems.append('\\N{...} named characters')
    # A '{' that does not start a quantifier is "Illegal repetition" in Java
    for m in re.finditer(r'(?<!\\)\{', p):
        if not re.match(r'\{\d+(,\d*)?\}', p[m.start():]):
            problems.append("unescaped '{' that is not a quantifier")
            break
    # Inside a character class Java treats '[' as a nested class and '&&' as intersection
    for cls in re.findall(r'(?<!\\)\[((?:\\.|[^\]\\])*)\]', p):
        body = cls[1:] if cls.startswith('^') else cls
        if re.search(r'(?<!\\)\[', body) or '&&' in body:
            problems.append("'[' or '&&' inside a character class")
            break
    return problems


def validate(path):
    errors = []
    data = json.load(open(path, encoding='utf-8'))
    sources = data.get('sources')
    if not sources:
        return ['no sources']
    ids = set()
    for source in sources:
        sid = source.get('id')
        if not sid:
            errors.append('source without id')
            continue
        if sid in ids:
            errors.append('duplicate id ' + sid)
        ids.add(sid)
        if not source.get('name'):
            errors.append(sid + ' has no name')
        if source.get('category') not in CATEGORIES:
            errors.append('%s: category %r is not one of %s' % (sid, source.get('category'), sorted(CATEGORIES)))
        if source.get('iconSkill') is not None and source['iconSkill'] not in SKILLS:
            errors.append('%s: iconSkill %r is not a Skill' % (sid, source['iconSkill']))
        items = source.get('items', [])
        for n, t in enumerate(source.get('triggers', [])):
            where = '%s trigger %d (%s)' % (sid, n, t.get('label') or t.get('pattern') or t.get('npc') or t.get('loot'))
            xp_only = t.get('xp') is not None and t.get('menuOption') is None
            kinds = sum(t.get(k) is not None for k in KINDS) + (1 if xp_only else 0)
            # A computed trigger without a Loot Tracker event is started by the plugin itself
            computed_alone = t.get('computed') is not None and kinds == 0
            if t.get('computed') is not None and not (computed_alone or t.get('loot') is not None
                                                     or t.get('pattern') is not None):
                errors.append(where + ': computed triggers go with a loot event or stand alone')
            if kinds != 1 and not computed_alone:
                errors.append(where + ': needs exactly one of pattern, npc, loot, menuOption or xp')
            if t.get('menuOption') is not None:
                if t.get('menuTarget') is None:
                    errors.append(where + ': menu trigger needs a menuTarget')
                if sum(t.get(k) is not None for k in ('xp', 'consumes', 'gainsAny')) != 1:
                    errors.append(where + ': menu trigger needs exactly one confirmation: xp, consumes or gainsAny')
                # consumes works with objectIds (a chest) or the menuTarget alone (an inventory item)
            label = t.get('label')
            if not isinstance(label, str) or not label.strip():
                errors.append(where + ': no label')
            if t.get('xp') is not None and t['xp'] not in SKILLS:
                errors.append('%s: xp %r is not a Skill' % (where, t['xp']))
            for key in ('regions', 'excludeRegions'):
                if key in t and (not isinstance(t[key], list) or
                                 not all(isinstance(r, int) and not isinstance(r, bool) for r in t[key])):
                    errors.append('%s: %s must be a list of ints' % (where, key))
            pattern = t.get('pattern')
            groups = 0
            if pattern is not None:
                try:
                    groups = re.compile(pattern, re.I).groups
                except re.error as e:
                    errors.append('%s: pattern does not compile: %s' % (where, e))
                for problem in java_pattern_problems(pattern):
                    errors.append('%s: pattern %r: %s' % (where, pattern, problem))
            if t.get('rollsGroup') is not None and t['rollsGroup'] > groups:
                errors.append('%s: rollsGroup beyond the groups in %s' % (where, pattern))
            rolls = t.get('rolls') or {}
            if not rolls:
                errors.append(where + ': trigger without rolls')
            if (t.get('varbit') is None) != (t.get('rollsByVarbit') is None):
                errors.append(where + ': varbit and rollsByVarbit go together')
            all_rolls = list(rolls.items())
            for value, by_value in (t.get('rollsByVarbit') or {}).items():
                if not value.isdigit() or not by_value:
                    errors.append('%s: rollsByVarbit needs varbit values with rolls, got %r' % (where, value))
                    continue
                if not set(by_value) <= set(rolls):
                    errors.append('%s: rollsByVarbit %s rolls items not in rolls' % (where, value))
                all_rolls += list(by_value.items())
            for item, roll in all_rolls:
                rw = '%s/%s' % (sid, item)
                has_one_in = roll.get('oneIn') is not None
                has_base = roll.get('base') is not None
                if has_one_in == has_base:
                    errors.append(rw + ' must have exactly one of oneIn or base')
                elif has_one_in:
                    if not isinstance(roll['oneIn'], (int, float)) or roll['oneIn'] < 1:
                        errors.append(rw + ' oneIn must be >= 1')
                    if roll.get('skill') is not None and roll['skill'] not in SKILLS:
                        errors.append('%s skill must be a Skill, got %r' % (rw, roll['skill']))
                else:
                    if roll.get('skill') not in SKILLS:
                        errors.append('%s pet roll needs a valid skill, got %r' % (rw, roll.get('skill')))
                    if not isinstance(roll['base'], int) or roll['base'] <= 99 * 25:
                        errors.append(rw + ' base too small')
                if item not in items:
                    errors.append(rw + " is not listed in the source's items")
    return errors


if __name__ == '__main__':
    default = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'com',
                           'skillingdryness', 'sources.json')
    path = sys.argv[1] if len(sys.argv) > 1 else default
    problems = validate(path)
    for p in problems:
        print(p)
    data = json.load(open(path, encoding='utf-8'))
    n_triggers = sum(len(s.get('triggers', [])) for s in data['sources'])
    print('%s: %d sources, %d triggers, %d problems' % (os.path.normpath(path), len(data['sources']), n_triggers,
                                                       len(problems)))
    sys.exit(1 if problems else 0)
