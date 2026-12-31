#!/usr/bin/env python3
"""Finds out which tags name something else, such as an object, a text or a model, and writes data/references.json.

A tag counts as a reference when nearly all of its values in the published data are names of one kind. Only the tag, its
context, the kind and the position of the names leave this script.

Usage: mine_references.py <folder with Base/Data and FoC/Data> [folder with mastertextfile_english.dat ...]
"""
import json
import os
import re
import struct
import sys
from collections import Counter, defaultdict

from mine_usage import Contexts, parse, xml_files

HERE = os.path.dirname(os.path.abspath(__file__))
TOKEN = re.compile(r'<!--.*?-->|<(/?)([A-Za-z_][\w.\-:]*)((?:\s+[^<>]*?)?)(/?)>', re.S)
NAME = re.compile(r'\bname\s*=\s*"([^"]*)"', re.I)
NUMBER = re.compile(r'^[+-]?(\d+\.?\d*|\.\d+)f?%?$')
# Elements with a list of their own. All other named ones below the root are game objects.
OWN = {'sfxevent': 'sfx', 'speechevent': 'speech', 'musicevent': 'music', 'hardpoint': 'hardpoint', 'faction': 'faction',
       'movie': 'movie', 'campaign': 'campaign', 'surfacefx': 'surfacefx', 'lightningeffect': 'lightning',
       'commandbarcomponent': 'component', 'priority_set': 'priorities', 'traderoute': 'traderoute',
       'mousepointer': 'pointer', 'lightsource': 'light', 'decal': 'decal', 'dynamictrack': 'track',
       'tacticalcamera': 'camera', 'traderouteline': 'tradeline', 'lensflare': 'flare', 'material': 'blob'}
SKIPPED_ROOTS = {'guidialogs', 'weather_scenarios', 'weathermodifies', 'blackmarketitems', 'hero_clashes', 'radarmap',
                 'difficulty_adjustments', 'starwars3dtextscroll', 'eventparams', 'story'}
# Names whose form alone tells what they are, also if the file they belong to is not there
SHAPES = {'text': re.compile(r'text_\w+$'), 'texture': re.compile(r'[^\\/]+\.(tga|dds)$'), 'model': re.compile(r'[^\\/]+\.alo$'),
          'script': re.compile(r'[^\\/]+\.lua$')}
NEVER = re.compile(r'(?!)')
MINIMUM, SHARE = 3, 0.9


def definitions(folders):
    names = defaultdict(set, {kind: set() for kind in SHAPES})
    for folder in folders:
        for path in xml_files(os.path.join(folder, 'XML')):
            with open(path, 'rb') as f:
                text = f.read().decode('latin-1')
            depth, root = 0, None
            for m in TOKEN.finditer(text):
                if not m.group(2):
                    continue
                if m.group(1):
                    depth -= 1
                    continue
                if depth == 0:
                    root = m.group(2).lower()
                name = NAME.search(m.group(3) or '')
                if name and depth == 1 and root not in SKIPPED_ROOTS:
                    names[OWN.get(m.group(2).lower(), 'object')].add(name.group(1).strip().lower())
                elif name and depth > 1:
                    names['ability'].add(name.group(1).strip().lower())
                if not m.group(4):
                    depth += 1
        for directory, _, files in os.walk(folder):
            for file in files:
                stem, ext = os.path.splitext(file.lower())
                if ext == '.alo':
                    names['model'].update((stem, stem + '.alo'))
                elif ext in ('.dds', '.tga'):
                    names['texture'].update((stem, stem + '.dds', stem + '.tga'))
                elif ext == '.lua':
                    names['script'].update((stem, stem + '.lua'))
                elif ext == '.mtd':
                    names['texture'].update(atlas(os.path.join(directory, file)))
    return names


def atlas(path):
    with open(path, 'rb') as f:
        data = f.read()
    count, = struct.unpack_from('<I', data)
    return {data[4 + i * 81:4 + i * 81 + 64].split(b'\0')[0].decode('latin-1').lower() for i in range(count)}


def texts(path):
    with open(path, 'rb') as f:
        data = f.read()
    count, = struct.unpack_from('<I', data)
    sizes = [struct.unpack_from('<III', data, 4 + 12 * i) for i in range(count)]
    position = 4 + 12 * count + sum(s[1] * 2 for s in sizes)
    keys = set()
    for _, _, length in sizes:
        keys.add(data[position:position + length].decode('latin-1').lower())
        position += length
    return keys


POSITIONS = {'all': lambda v: v, 'even': lambda v: v[0::2], 'odd': lambda v: v[1::2]}
# Kinds whose names are ordinary words, so that a match alone proves nothing
NAMED = {'ability': 'abilit', 'script': 'script|^name$', 'priorities': 'priorit', 'component': 'component', 'pointer': 'pointer',
         'light': 'light', 'blob': 'blob|material', 'decal': 'decal', 'track': 'track', 'camera': 'camera',
         'traderoute': 'trade', 'tradeline': 'line', 'flare': 'flare', 'campaign': 'campaign'}


def main():
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    folders = [os.path.join(sys.argv[1], s, 'Data') for s in ('Base', 'FoC')]
    names = definitions(folders)
    for folder in sys.argv[2:]:
        for directory, _, files in os.walk(folder):
            for file in files:
                if file.lower() == 'mastertextfile_english.dat':
                    names['text'].update(texts(os.path.join(directory, file)))
                elif file.lower() == 'mt_commandbar.mtd':
                    names['texture'].update(atlas(os.path.join(directory, file)))
    print({k: len(v) for k, v in names.items()})
    with open(os.path.join(HERE, 'data', 'contexts.json'), encoding='utf-8') as f:
        contexts = Contexts(json.load(f)['contexts'])
    values, spelling = defaultdict(Counter), {}
    for folder in folders:
        for path in xml_files(os.path.join(folder, 'XML')):
            with open(path, 'rb') as f:
                text = f.read().decode('latin-1')
            for ancestors, name, value, children in parse(text):
                context = contexts.of(ancestors)
                if context and value and not children:
                    values[(name.lower(), context)][value] += 1
                    spelling[(name.lower(), context)] = name
    result, weak = {}, []
    for key, counted in sorted(values.items()):
        found = decide(names, key[0], counted, 'all')
        pairs = [decide(names, key[0], counted, p) for p in ('even', 'odd')]
        paired = sum(len([i for i in re.split(r'[\s,|]+', v) if i]) % 2 == 0 for v in counted)
        if paired >= 0.9 * len(counted) \
                and min(p[2] if p else 0 for p in pairs) < 0.5 and max(p[2] if p else 0 for p in pairs) >= SHARE:
            found = None  # one half of the pairs is something else that only has few different values
        if key[1] == 'StoryEvent' and '_param' in key[0]:
            continue  # what they name depends on the type of the event
        if found and found[2] >= SHARE:
            parts = [found[0]]
        else:
            parts = [p[0] + ':' + p[1] for p in pairs if p and p[2] >= SHARE]
        if parts:
            result.setdefault(spelling[key], {})[key[1]] = ' '.join(parts)
        elif found and found[2] >= 0.6:
            weak.append((spelling[key], key[1]) + found)
    with open(os.path.join(HERE, 'data', 'references.json'), 'w', encoding='utf-8') as f:
        f.write('{\n' + ',\n'.join(json.dumps(k) + ':' + json.dumps(v) for k, v in sorted(result.items())) + '\n}\n')
    print(len(result), 'tags', Counter(k for v in result.values() for k in v.values()))
    for entry in weak:
        print('unsure:', *entry)


def decide(names, tag, counted, position):
    """The kind, position, share and number of names of a tag, or None."""
    items = Counter()
    for value, count in counted.items():
        parts = [i for i in re.split(r'[\s,|]+', value) if i]
        if position != 'all' and len(parts) < 2:
            continue
        for item in POSITIONS[position](parts):
            items[item.lower()] += count
    for word in ('none', 'null', 'yes', 'no', 'true', 'false'):
        items.pop(word, None)
    if not items or sum(1 for i in items if NUMBER.match(i)) > len(items) * 0.1:
        return None
    best = None
    for kind, known in names.items():
        if kind in NAMED and not re.search(NAMED[kind], tag):
            continue
        hits = [i for i in items if i in known or SHAPES.get(kind, NEVER).match(i)]
        # A single value is only convincing when it cannot be an ordinary word
        if not hits or len(items) < MINIMUM and not (len(hits) == len(items) and min(map(len, hits)) > 9):
            continue
        entry = (kind, position, round(len(hits) / len(items), 3), len(items))
        if not best or entry[2] > best[2]:
            best = entry
    return best


if __name__ == '__main__':
    main()
