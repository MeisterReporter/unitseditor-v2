#!/usr/bin/env python3
"""Counts how the published XML files use each tag and writes data/usage.json.

Only statistics leave this script: how often a tag is used in which context, in which files, the numeric range and
a few short example values. The result is committed, so generate_docs.py does not need the game.

Usage: mine_usage.py <Empire at War folder with Base/Data and FoC/Data>
"""
import json
import os
import re
import sys
from collections import Counter, defaultdict

HERE = os.path.dirname(os.path.abspath(__file__))
TOKEN = re.compile(r'<!--.*?-->|<\?.*?\?>|<!\[CDATA\[(.*?)\]\]>|<(/?)([A-Za-z_][\w.\-:]*)((?:\s+[^<>]*?)?)(/?)>|([^<]+)|<', re.S)
NUMBER = re.compile(r'^[+-]?(\d+\.?\d*|\.\d+)f?$')


class Contexts:
    """The same rules as org.rawedit.unitseditor.docs.TagContext."""

    def __init__(self, definitions):
        self.elements, self.roots, self.suffixes = {}, {}, []
        self.first_open = {c['id'] for c in definitions if c.get('open') == 'first'}
        for c in definitions:
            for e in c.get('elements', []):
                self.elements[e.lower()] = c['id']
            for r in c.get('roots', []):
                self.roots[r.lower()] = c['id']
            for s in c.get('suffixes', []):
                self.suffixes.append((s.lower(), c['id']))

    def of(self, path):
        """The context of a child of the innermost element in path (outermost first)."""
        for depth in range(len(path) - 1, 0, -1):
            name = path[depth].lower()
            if name in self.elements:
                return self.elements[name]
            for suffix, context in self.suffixes:
                if name.endswith(suffix) and depth > 1:
                    return context
        if not path:
            return None
        root = self.roots.get(path[0].lower())
        if root:
            return root
        return 'GameObject' if len(path) > 1 else None


def parse(text):
    """Yields (path of ancestors, element name, text, has children) for every element; tolerant like the game."""
    stack = []
    for m in TOKEN.finditer(text):
        name = m.group(3)
        if name:
            if m.group(2):
                if stack:
                    top = stack.pop()
                    yield [e[0] for e in stack], top[0], ''.join(top[1]).strip(), top[2]
            else:
                if stack:
                    stack[-1][2] = True
                if m.group(5):
                    yield [e[0] for e in stack], name, '', False
                else:
                    stack.append([name, [], False])
        elif stack:
            value = m.group(1) or m.group(6)
            if value:
                stack[-1][1].append(value)


def xml_files(folder):
    for directory, _, names in os.walk(folder):
        for name in sorted(names):
            if name.lower().endswith('.xml'):
                yield os.path.join(directory, name)


def mine(root):
    with open(os.path.join(HERE, 'data', 'contexts.json'), encoding='utf-8') as f:
        definitions = json.load(f)['contexts']
    contexts = Contexts(definitions)
    use = defaultdict(lambda: {'eaw': 0, 'foc': 0, 'files': Counter(), 'values': Counter(), 'children': 0,
                               'names': Counter(), 'parents': Counter(), 'nums': []})
    objects = defaultdict(Counter)
    for edition, sub in (('eaw', 'Base/Data/XML'), ('foc', 'FoC/Data/XML')):
        for path in xml_files(os.path.join(root, sub)):
            with open(path, 'rb') as f:
                text = f.read().decode('latin-1')
            file = os.path.basename(path)
            for ancestors, name, value, has_children in parse(text):
                context = contexts.of(ancestors)
                if context is None:
                    if ancestors and ancestors[0].lower() not in contexts.roots:
                        objects[name][file] += 1
                    continue
                u = use[(name.lower(), context)]
                if context in contexts.first_open and len(ancestors) == 1:
                    u['chosen'] = True  # a name chosen by the file, not a tag
                u[edition] += 1
                u['files'][file] += 1
                u['names'][name] += 1
                u['parents'][ancestors[-1]] += 1
                if has_children:
                    u['children'] += 1
                elif value:
                    u['values'][re.sub(r'\s+', ' ', value)] += 1
    return use, objects


def short(value):
    return value if len(value) <= 60 else value[:57].rstrip() + '...'


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    use, objects = mine(sys.argv[1])
    tags = defaultdict(dict)
    for (name, context), u in sorted(use.items()):
        values = u['values']
        numbers = [float(v.rstrip('f')) for v in values if NUMBER.match(v)]
        total = sum(values.values())
        numeric = sum(c for v, c in values.items() if NUMBER.match(v))
        entry = {'name': u['names'].most_common(1)[0][0], 'eaw': u['eaw'], 'foc': u['foc'],
                 'files': [f for f, _ in sorted(u['files'].items(), key=lambda x: (-x[1], x[0]))[:3]]}
        if u.get('chosen'):
            entry['chosen'] = True
        if u['children']:
            entry['container'] = True
        if numbers and numeric >= total * 0.95:
            entry['min'], entry['max'] = min(numbers), max(numbers)
            entry['common'] = max(values.items(), key=lambda x: (x[1], x[0]))[0]
        else:
            entry['examples'] = [short(v) for v, _ in sorted(values.items(), key=lambda x: (-x[1], x[0]))[:3]]
        words = {v for v in values}
        if values and total >= 4 and len(words) <= 24 and all(re.match(r'^[A-Za-z_]\w*$', v) for v in words):
            entry['words'] = [v for v, _ in sorted(values.items(), key=lambda x: (-x[1], x[0]))]
        tags[name][context] = entry
    result = {'tags': tags, 'objects': {k: [f for f, _ in v.most_common(3)] for k, v in sorted(objects.items())}}
    with open(os.path.join(HERE, 'data', 'usage.json'), 'w', encoding='utf-8') as f:
        f.write('{"tags":{\n')
        f.write(',\n'.join(json.dumps(k) + ':' + json.dumps(v, separators=(',', ':'), sort_keys=True)
                           for k, v in sorted(tags.items())))
        f.write('\n},"objects":' + json.dumps(result['objects'], separators=(',', ':')) + '}\n')
    print(f'{len(tags)} tags, {len(use)} (tag, context) pairs, {len(objects)} object elements')


if __name__ == '__main__':
    main()
