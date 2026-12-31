#!/usr/bin/env python3
"""Builds the documentation resources of Units Editor 2.

Usage: generate_docs.py <documentation folder of Empire at War Advanced> [output folder]

Reads the tag reference and the Lua pages of that folder plus the hand-kept files in data/ and writes
contexts.json, enums.json, xml-tags.json, lua-api.json, files.json and lua-type-mapping.xml. See README.md.
"""
import json
import os
import re
import sys
from collections import Counter, OrderedDict, defaultdict
from xml.sax.saxutils import quoteattr

import lua_api
from doctext import FORBIDDEN, clean, sentences
from mine_usage import Contexts

HERE = os.path.dirname(os.path.abspath(__file__))
DATA = os.path.join(HERE, 'data')
RESOURCES = os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'org', 'rawedit', 'unitseditor')
MARKS = {'✔': 'observed', '●': 'implemented', '◐': 'inferred', '○': 'inferred', '?': 'unknown'}
DROPPED_CONTEXTS = {'EnumFile', 'AIEquation', 'Hint'}

# group of the reference -> context of a tag that the published XML does not use
GROUP_CONTEXT = {
    'Game objects': 'GameObject', 'GameConstants': 'GameConstants', 'Speech events': 'SpeechEvent',
    'Command bar': 'CommandBarComponent', 'Campaigns': 'Campaign', 'GUI dialogs': 'GuiDialog',
    'Hard points': 'HardPoint', 'Cameras': 'Camera', 'Sound events': 'SFXEvent', 'Weather': 'Weather',
    'AI templates': 'AITemplate', 'Radar': 'Radar', 'Movies': 'Movie', 'AI goals': 'AIGoal',
    'Difficulty': 'Difficulty', 'Surface effects': 'SurfaceFX', 'AI': 'AIPlayer', 'Dynamic music': 'Audio',
    'Trade routes': 'TradeRoute', 'Shadow blobs': 'ShadowBlob', 'Planets': 'Planet', 'Lens flares': 'LensFlare',
    'Mouse pointers': 'MousePointer', 'Story scripts': 'StoryEvent', 'Factions': 'Faction',
    'Projectiles': 'GameObject', 'Music events': 'MusicEvent'}
# how a description starts -> context it talks about
PREFIX_CONTEXT = [
    (r'GameConstants', 'GameConstants'), (r'Unit_Ability|<Unit_Ability>', 'UnitAbility'),
    (r'<LightningEffect>', 'LightningEffect'), (r'Hero[ _][Cc]lash', 'HeroClash'),
    (r'<?\w+_Ability>?:|Bomb abilities', 'Ability'), (r'Faction\b', 'Faction'),
    (r'GraphicDetailLevel|HardwareConfiguration', 'GraphicDetails'), (r'Audio\.xml', 'Audio'),
    (r'SurfaceFX\.xml', 'SurfaceFX'), (r'TerrainDecalFX\.xml', 'Decal'), (r'LensFlares\.xml', 'LensFlare'),
    (r'Priority_Set', 'TargetingPriority'), (r'Goal definition', 'AIGoal'), (r'AI player', 'AIPlayer'),
    (r'Random story generation|GameConstants', 'GameConstants'), (r'Difficulty_Adjustment', 'Difficulty')]

# type text of the reference -> value kind the validator and the completion use
KINDS = {
    'float': 'float', 'float (factor)': 'float', 'bool (Yes/No)': 'bool', 'integer': 'int', 'small integer': 'int',
    'unsigned integer': 'int', 'small integer (0–100)': 'int', 'hexadecimal integer': 'text',
    'RGBA colour (0–255)': 'color', '4 floats (RGBA 0–1)': 'floats', '3 floats (vector)': 'vector3',
    '2 floats': 'vector2', 'list of floats': 'floats', 'list of integers': 'ints', 'curve (x, y pairs)': 'floats',
    'object type name': 'object', 'list of object type names': 'objects', 'SFX event name': 'sfx',
    'speech event name': 'speech', 'music event name': 'music', 'list of names': 'names',
    'list of behaviour names': 'names', 'category mask (A | B)': 'mask', 'keyword': 'keyword',
    'list of keywords': 'names', 'string (name or file)': 'text', 'faction name': 'faction',
    'text ID': 'textid', 'texture name': 'texture', 'element': 'block', 'shader element': 'block',
    'block': 'block', 'block of unit abilities': 'block', 'name of a set or function': 'text'}
UNITS = re.compile(
    r'\b(world units per (?:simulation )?step|world units per second squared|world units per frame squared|world units per second|world units per frame|'
    r'degrees per second|degrees per frame|world units|metres|milliseconds|seconds|minutes|frames|degrees|pixels|'
    r'credits|percent)\b', re.I)


# What is left of references to chapters of the notes: " (observations of the original, C.2)"
# How sure a fact is stays, where it is from goes
LIKELY = re.compile(r'(\((?:[^()]*— )?)likely; observations of the original[^()]*\)')
SOURCE_HINT = re.compile(r' \((?:(?:observed|[A-Z0-9.]+)[,;] )?observations of the original[^()]*\)|(?<= )()\(5\.0; observations[^()]*\)')


def read(name):
    with open(os.path.join(DATA, name), encoding='utf-8') as f:
        return f.read()


def rows(name):
    for line in read(name).split('\n'):
        if line.strip() and not line.startswith('#'):
            yield line


def columns(line, count):
    """Splits at ' | '; the last column may contain the separator."""
    parts = [p.strip() for p in re.split(r'\s\|(?:\s|$)', line, maxsplit=count - 1)]
    return parts + [''] * (count - len(parts))


def number(value):
    return ('%f' % value).rstrip('0').rstrip('.') if isinstance(value, float) else str(value)


# --- XML tags ---------------------------------------------------------------------------------------------------

def reference(folder):
    group = ''
    with open(os.path.join(folder, 'xml', 'OriginalTagReference.md'), encoding='utf-8') as f:
        for line in f:
            if line.startswith('## '):
                group = line[3:].strip()
            elif line.startswith('| `'):
                c = lua_api.cells(line)
                c = c[:4] + ['|'.join(c[4:])]
                yield group, c[0].strip('`'), c[1], c[2], c[4]


def context_of_text(text):
    text = re.sub(r'^(?:[✔●◐○?]\s*)', '', text)
    for pattern, context in PREFIX_CONTEXT:
        if re.match(pattern, text):
            return context
    return None


def unit_of(name, kind, text):
    if kind not in ('float', 'int', 'floats'):
        return None
    if re.search(r'_(?:Seconds|Secs)$', name, re.I) or re.search(r'_In_Secs(?:_|$)', name, re.I):
        return 'seconds'
    if re.search(r'_Frames$', name) and not re.search('number of|Num', name):
        return 'frames (1/30 s)'
    if re.search(r'_Percent(?:age)?$', name):
        return None
    if re.match(r'(?:\W*\w+){0,6}\W*(?:[Ff]actor|[Mm]ultiplier|[Cc]hance|[Nn]umber of|[Pp]riority)', text):
        return None
    m = UNITS.search(re.split(r'(?<=[a-z)])\. ', text)[0])
    if not m:
        return None
    unit = m.group(1).lower()
    if unit == 'credits' and (not re.search('Cost|Credit|Price|Income|Money|Value|Payment|Bonus', name)
                              or re.search('Scroll|Offset|Rate', name)):
        return None
    if unit.endswith('step') or unit == 'world units per frame':
        return 'world units per frame (1/30 s)'
    return 'frames (1/30 s)' if unit == 'frames' else unit


def default_of(text):
    m = re.search(r'\b(?:[Dd]efaults? (?:is |of |to |= ?)?|missing means )\**(-?−?\d+(?:\.\d+)?|Yes|No|True|False)\b(?!\s*[×x%/])', text) \
        or re.search(r'(?:^|[;(,] ?)(-?\d+(?:\.\d+)?|Yes|No) when missing', text)
    return m.group(1).replace('−', '-') if m else None


def sample(name, usage):
    value = usage.get('common') or next(iter(usage.get('examples', [])), None)
    if usage.get('container') or not value or value.endswith('...'):
        return None
    return value


class Tags:
    def __init__(self, folder):
        self.contexts = [c for c in json.loads(read('contexts.json'))['contexts'] if c['id'] not in DROPPED_CONTEXTS]
        self.context_ids = {c['id'] for c in self.contexts}
        self.open = {c['id'] for c in self.contexts if c.get('open') == 'all'}
        usage = json.loads(read('usage.json'))
        self.usage = usage['tags']
        self.objects = usage['objects']
        self.entries = []
        self.warnings = []
        self.enums = OrderedDict()
        self.load_reference(folder)
        self.load_containers()
        self.load_notes()
        self.load_eaw_advanced()
        self.split_contexts()

    def load_reference(self, folder):
        ability_defaults = self.unit_ability_defaults(folder)
        by_name = OrderedDict()
        for group, name, original, kind, text in reference(folder):
            by_name.setdefault(name.lower(), []).append((group, name, original, kind, text))
        for key, found in by_name.items():
            use = {c: u for c, u in self.usage.get(key, {}).items() if c in self.context_ids}
            spelling = Counter()
            for u in use.values():
                spelling[u['name']] += u['eaw'] + u['foc']
            group, name, original, kind, _ = max(found, key=lambda f: spelling.get(f[1], 0))
            chosen = max(found, key=lambda f: spelling.get(f[1], 0))[4]
            text, mark = clean(chosen), MARKS.get(chosen[:1], 'unknown')
            if any('This project\'s own' in f[4] for f in found):
                continue  # described by data/eaw-advanced.txt, load_eaw_advanced() checks that
            original = next((f[2] for f in found if f[2] != 'no'), original)
            kind = kind or next((f[3] for f in found if f[3]), '')
            entry = OrderedDict(name=name, group=group)
            hint = context_of_text(max((f[4] for f in found), key=len))
            if use:
                entry['contexts'] = self.sorted_use(use)
            else:
                context = hint or GROUP_CONTEXT.get(group)
                entry['contexts'] = OrderedDict([(context, {})]) if context else OrderedDict()
            main = hint if hint in entry['contexts'] else GROUP_CONTEXT.get(group)
            if main in entry['contexts'] and len(entry['contexts']) > 1:
                entry['main'] = main
            self.type(entry, kind, use)
            entry['original'] = original
            entry['certainty'] = mark
            entry['text'] = text or 'Meaning unknown.'
            if len(sentences(text)) == 0:
                self.warnings.append(f'no text left: {name}')
            unit = unit_of(name, entry.get('kind'), text)
            if unit:
                entry['unit'] = unit
            default = default_of(text)
            if default is None and 'UnitAbility' in entry['contexts']:
                default = ability_defaults.get(key)
            if default is not None:
                entry['default'] = default
            ignored = re.search(r'original (?:game )?(?:does not|very likely does not) read (?:it|this tag)', text)
            if original == 'no' and ignored:
                entry['ignored'] = True
                if mark == 'implemented':
                    entry['effectInEawAdvanced'] = True
            elif re.search(r'\bnever (?:used|evaluated)\b.*original|has no effect in the original', text):
                entry['noEffect'] = True
            self.entries.append(entry)

    @staticmethod
    def unit_ability_defaults(folder):
        with open(os.path.join(folder, 'original-game-findings.md'), encoding='utf-8') as f:
            text = f.read()
        start = text.index('##### 3.1 `<Unit_Ability>`')
        result = {}
        for line in text[start:start + 6000].split('\n'):
            c = lua_api.cells(line) if line.startswith('| ') else []
            if len(c) == 3 and re.match(r'^[A-Z]\w+$', c[0]):
                value = re.sub(r'\*\*|\s*\([^)]*\)|\[.\]', '', c[2]).strip().replace('−', '-').strip('"')
                if value in ('true', 'false'):
                    value = 'Yes' if value == 'true' else 'No'
                if value and value not in ('none', 'empty', 'Default', '---') and not value.startswith('all '):
                    result[c[0].lower()] = value
        return result

    @staticmethod
    def sorted_use(use):
        result = OrderedDict()
        for context, u in sorted(use.items(), key=lambda x: -(x[1]['eaw'] + x[1]['foc'])):
            c = OrderedDict()
            if u['eaw']:
                c['eaw'] = u['eaw']
            if u['foc']:
                c['foc'] = u['foc']
            c['files'] = u['files']
            if u.get('container'):
                c['container'] = True
            if 'min' in u and u['min'] != u['max']:
                c['min'], c['max'] = number(u['min']), number(u['max'])
            value = sample('', u)
            if value:
                c['example'] = value
            result[context] = c
        return result

    def type(self, entry, kind, use):
        if kind == 'list of behaviour names' and 'Behavior' not in entry['name']:
            kind = 'list of names'
        if kind:
            first = kind.split(', ')[0] if kind.startswith(('string (name or file),', 'curve (x, y pairs),')) else kind
            entry['type'] = kind
            value = KINDS.get(kind) or KINDS.get(first)
            if not value:
                value = 'names' if 'name' in kind else 'text'
            entry['kind'] = value
            return
        # the game reads it by name or not at all: judge by the values in the data
        values = [u for u in use.values() if not u.get('container')]
        if use and not values:
            entry['type'], entry['kind'] = 'element with child elements', 'block'
        elif values and all('min' in u for u in values):
            entry['type'], entry['kind'] = 'number (judged by the data)', 'float'
        elif values and all(u.get('words') and {w.lower() for w in u['words']} <= {'yes', 'no', 'true', 'false'}
                            for u in values):
            entry['type'], entry['kind'] = 'bool (Yes/No, judged by the data)', 'bool'
        else:
            entry['kind'] = 'text'

    def find(self, name, context=None):
        found = [e for e in self.entries if e['name'].lower() == name.lower()]
        if context:
            return next((e for e in found if context in e['contexts']), None)
        return found[0] if found else None

    def load_notes(self):
        for line in rows('elements.txt'):
            name, context, kind, certainty, text = columns(line, 5)
            entry = self.find(name, context)
            if not entry:
                self.warnings.append(f'elements.txt: {name} is not used in {context}')
                continue
            if kind != '-':
                entry['type'], entry['kind'] = kind, KINDS[kind]
            if text != '-':
                entry['certainty'], entry['text'] = certainty, text
        for line in rows('notes.txt'):
            name, text = columns(line, 2)
            entry = self.find(name)
            if entry:
                entry['note'] = text
            else:
                self.warnings.append(f'notes.txt: {name} is not in the reference')

    def load_eaw_advanced(self):
        section = None
        self.values, self.files, self.components = [], [], []
        for line in rows('eaw-advanced.txt'):
            if line.startswith('@'):
                kind, _, rest = line[1:].partition(' ')
                section = (kind, [p.strip() for p in rest.split('|')])
                continue
            kind, head = section
            if kind == 'values':
                self.values.append(columns(line, 2))
            elif kind == 'files':
                self.files.append(columns(line, 2))
            elif kind == 'components':
                self.components.append(columns(line, 2) + [head[0]])
            else:
                name, value_type, default, limits, unit, text = columns(line, 6)
                context, file, parent = head
                if self.find(name, context):
                    self.warnings.append(f'eaw-advanced.txt: {name} exists already in {context}')
                e = OrderedDict(name=name, group='EAW Advanced', contexts=OrderedDict([(context, {'files': [file]})]))
                e['type'] = value_type
                e['kind'] = {'float': 'float', 'integer': 'int', 'bool': 'bool', 'SFX event name': 'sfx',
                             'list of integers': 'ints', 'list of names': 'names', 'list of categories': 'names',
                             'element': 'block', 'shader element': 'block'}.get(value_type, 'text')
                e['engine'] = 'EAWA'
                e['original'] = 'no'
                e['certainty'] = 'implemented'
                e['text'] = text
                if unit != '-':
                    e['unit'] = unit
                if default != '-':
                    e['default'] = default
                m = re.match(r'^(\S+?)\.\.(\S*)$', limits)
                if m:
                    e['min'] = m.group(1)
                    if m.group(2):
                        e['max'] = m.group(2)
                self.entries.append(e)

    def check_own_tags(self, folder):
        for _, name, _, _, text in reference(folder):
            if "This project's own" in text and not any(e.get('engine') == 'EAWA' for e in self.entries
                                                        if e['name'].lower() == name.lower()):
                self.warnings.append(f'{name} is new in Empire at War Advanced but missing in eaw-advanced.txt')

    def load_containers(self):
        """Elements of the published XML the reference does not list: they only hold other elements."""
        known = {(e['name'].lower(), c) for e in self.entries for c in e['contexts']}
        definitions = {n.lower(): c for c in self.contexts for n in c.get('elements', [])}
        for key, use in self.usage.items():
            for context, u in use.items():
                if context in self.open or context not in self.context_ids or u.get('chosen') or (key, context) in known:
                    continue
                e = OrderedDict(name=u['name'], group='Elements')
                e['contexts'] = self.sorted_use({context: u})
                e['type'], e['kind'] = ('element with child elements', 'block') if u.get('container') \
                    else ('text', 'text')
                e['original'] = 'name'
                e['certainty'] = 'unknown'
                e['text'] = 'Element of the published XML. No description known.'
                if u['name'].endswith('_Ability') and context == 'Ability' or \
                        context in ('GameObject', 'Planet') and u['name'].endswith('_Ability'):
                    e['certainty'] = 'inferred'
                    e['text'] = f"Ability object inside <Abilities>, named by its attribute Name. Its element name is the class of the ability."
                definition = definitions.get(key)
                if definition:
                    e['certainty'] = 'observed'
                    e['text'] = f"Definition element ({definition['title']}). {definition['description']}"
                elif e['certainty'] == 'unknown' and u.get('container'):
                    e['text'] = 'Element that only holds other elements.'
                self.entries.append(e)

    def split_contexts(self):
        for line in rows('context-notes.txt'):
            name, context, kind, certainty, text = columns(line, 5)
            entry = self.find(name, context)
            if not entry or entry.get('engine') == 'EAWA':
                self.warnings.append(f'context-notes.txt: {name} is not used in {context}')
                continue
            if len(entry['contexts']) == 1:
                own = entry
                own.pop('default', None)
                own.pop('unit', None)
            else:
                own = OrderedDict(entry)
                own['contexts'] = OrderedDict([(context, entry['contexts'].pop(context))])
                own.pop('main', None)
                own.pop('unit', None)
                own.pop('default', None)
                own.pop('note', None)
                if entry.get('main') == context:
                    entry.pop('main')
                self.entries.insert(self.entries.index(entry), own)
            own['certainty'], own['text'], own['type'] = certainty, text, kind
            own['kind'] = KINDS.get(kind, own.get('kind', 'text'))
            own['group'] = next(c['group'] for c in self.contexts if c['id'] == context)
            unit, default = unit_of(name, own['kind'], text), default_of(text)
            if unit:
                own['unit'] = unit
            if default is not None:
                own['default'] = default

    # allowed values

    def load_enums(self):
        current = None
        for line in rows('enums.txt'):
            if line.startswith('@enum'):
                ident, mode, separator, certainty, title = columns(line[5:].strip(), 5)
                current = OrderedDict(id=ident, title=title, closed=mode == 'closed', separator=separator,
                                      certainty=certainty, uses=[], values=[])
                self.enums[ident] = current
            elif line.startswith('@use'):
                current['uses'] += line[4:].split()
            else:
                name, _, text = line.partition(' = ')
                current['values'].append(self.value(name.strip(), clean(text.strip())))
        self.behaviours()
        self.abilities()
        self.constants_lists()
        for enum in self.enums.values():
            for use in enum['uses']:
                context, name = use.split('/')
                entry = self.find(name, context)
                if not entry:
                    self.warnings.append(f"enum {enum['id']}: {use} is not documented")
                    continue
                entry.setdefault('enums', OrderedDict())[context] = enum['id']

    @staticmethod
    def value(name, text='', certainty=None, engine=None):
        v = OrderedDict(name=name)
        if text:
            v['text'] = text
        if certainty:
            v['certainty'] = certainty
        if engine:
            v['engine'] = engine
        return v

    def behaviours(self):
        enum = OrderedDict(id='BehaviorType', title='Behaviours', closed=True, separator='list', certainty='observed',
                           uses=['GameObject/Behavior', 'GameObject/SpaceBehavior', 'GameObject/LandBehavior',
                                 'GameObject/GalacticBehavior', 'GameObject/DeployedBehavior'], values=[])
        for line in rows('behaviours.txt'):
            name, mode, certainty, text = columns(line, 4)
            v = self.value(name, text, certainty)
            if mode == 'ignored':
                v['ignored'] = True
            else:
                v['modes'] = mode
            enum['values'].append(v)
        for name, text in self.values:
            enum['values'].append(self.value(name, text, 'implemented', 'EAWA'))
        self.enums[enum['id']] = enum

    def abilities(self):
        enum = OrderedDict(id='AbilityType', title='Types of unit abilities', closed=True, separator='none',
                           certainty='observed', uses=['UnitAbility/Type'], values=[])
        labels = {'bool': 'true or false', 'position': 'a position', 'target': 'a target object'}
        for line in rows('abilities.txt'):
            name, parameter, certainty, text = columns(line, 4)
            v = self.value(name, clean(text), certainty)
            if parameter in labels:
                v['parameter'] = labels[parameter]
            enum['values'].append(v)
        self.enums[enum['id']] = enum

    def constants_lists(self):
        for ident, title, uses in (
                ('DamageType', 'Damage types (Damage_Types in GameConstants.xml)',
                 ['GameObject/Damage_Type', 'HardPoint/Damage_Type']),
                ('ArmorType', 'Armour types (Armor_Types in GameConstants.xml)',
                 ['GameObject/Armor_Type', 'GameObject/Shield_Armor_Type', 'UnitAbility/Armor_Type'])):
            enum = OrderedDict(id=ident, title=title, closed=False, separator='none', certainty='observed',
                               uses=[u for u in uses if self.find(u.split('/')[1], u.split('/')[0])], values=[])
            for line in rows('damage-armor.txt'):
                kind, edition, name = line.split()
                if kind == ident:
                    enum['values'].append(self.value(name, 'Forces of Corruption only.' if edition == 'FoC' else ''))
            self.enums[ident] = enum

    def load_references(self):
        """What the values of a tag name, see mine_references.py."""
        for name, uses in json.loads(read('references.json')).items():
            for context, names in uses.items():
                entry = self.find(name, context)
                if entry:
                    entry.setdefault('refs', OrderedDict())[context] = names

    def load_corrections(self):
        """Texts that replace those of the reference where entries contradicted each other."""
        for line in rows('corrections.txt'):
            name, context, text = columns(line, 3)
            entry = self.find(name, None if context == '*' else context)
            if not entry:
                self.warnings.append(f'corrections.txt: {name} is not used in {context}')
            elif text.startswith('note:'):
                entry['note'] = text[5:].strip()
                if not entry['note']:
                    del entry['note']
            elif text.startswith('flag:'):
                key, _, value = text[5:].strip().partition('=')
                if value in ('', 'false', '-'):
                    entry.pop(key, None)
                else:
                    entry[key] = True if value == 'true' else value
            else:
                entry['text'] = text
        for entry in self.entries:
            for key in ('text', 'note'):
                if key in entry:
                    entry[key] = SOURCE_HINT.sub(lambda m: m.group(1) or '', LIKELY.sub(r'\1likely)', entry[key]))

    def relate(self):
        names = {e['name'].lower(): e['name'] for e in self.entries}
        for e in self.entries:
            related = []
            for m in re.findall(r'`<?([A-Z]\w+)>?`|<([A-Z]\w+)>|\b([A-Z][a-z]+(?:_[A-Za-z0-9]+)+)\b',
                                e['text'] + ' ' + e.get('note', '')):
                found = next(p for p in m if p)
                name = names.get(found.lower())
                # A single word such as `Mass` only counts in the spelling of the tag
                if name and name != e['name'] and name not in related and ('_' in found or found == name):
                    related.append(name)
            if related:
                e['related'] = related[:8]
        # Who follows a link finds the way back, except from tags that half the reference mentions
        mentions = defaultdict(list)
        for e in self.entries:
            for name in e.get('related', ()):
                mentions[name].append(e['name'])
        for e in self.entries:
            back = [n for n in mentions[e['name']] if n not in e.get('related', ()) and n != e['name']]
            if back and len(mentions[e['name']]) <= 8:
                e['related'] = (e.get('related', []) + back)[:8]


# --- Lua --------------------------------------------------------------------------------------------------------

def signature_parts(text):
    """`Name(a:type, b:type?) -> result` -> (name, parameters or None, result or None)"""
    m = re.match(r'^([\w.]+)\s*(?:\((.*?)\))?\s*(?:->\s*(\S.*))?$', text.strip())
    name, args, result = m.groups()
    if args is None:
        return name, None, result
    params = []
    for part in filter(None, (p.strip() for p in args.split(','))):
        n, _, kind = part.partition(':')
        optional = kind.endswith('?') or n.endswith('?')
        kind = lua_api.type_name(kind.rstrip('?'))[0]
        params.append({'name': n.rstrip('?'), 'type': kind or 'any', 'optional': optional, 'text': ''})
    return name, params, result


def parameter_entries(params):
    result = []
    for p in params or []:
        e = OrderedDict(name=p['name'], type=p['type'] or 'any')
        if p.get('optional'):
            e['optional'] = True
        if p.get('text'):
            e['text'] = p['text']
        result.append(e)
    return result


def lua_entries(folder, warnings):
    texts = {}
    for line in rows('lua-natives.txt'):
        head, certainty, text = columns(re.sub(r'\|(?=\w)', '\x01', line), 3)
        head, text = head.replace('\x01', '|'), text.replace('\x01', '|')
        name, params, _ = signature_parts(head)
        texts[name] = (params, certainty, text)
    notes = lua_api.notes(os.path.join(DATA, 'lua-notes.xml'))
    modes = lua_api.modes(folder)
    result = OrderedDict()
    used = set()
    for section, name, args, returns, implemented in lua_api.host_functions(folder):
        owner = lua_api.OWNERS[section]
        note = notes.get((owner, name))
        if owner == 'GameObject' and not note and ('PlanetObject', name) in notes:
            owner, note = 'PlanetObject', notes[('PlanetObject', name)]
        key = f'{owner}.{name}' if owner else name
        mode = modes.get(name, {}).get(section if section != 'Globals' else 'global') or lua_api.SECTION_MODE.get(section)
        if key in result:
            old = result[key]
            if mode and old.get('modes'):
                old['modes'] = ' or '.join(dict.fromkeys(old['modes'].split(' or ') + [mode]))
            continue
        e = OrderedDict(name=name)
        if owner:
            e['owner'] = owner
        own = texts.get(key)
        if own:
            used.add(key)
        params = own[0] if own else None
        if params is None:
            # unit_list belongs to a library function of the same name
            params = [p for p in (note or {}).get('params') or [] if p['name'] != 'unit_list']
            wanted = [int(n) for n in re.findall(r'\d+', args.split('(')[0])]
            if not params or (wanted and len(params) > max(wanted) and 'more' not in args) or \
                    any('fun(' in p['type'] or ')' in p['name'] + p['type'] for p in params):
                params = lua_api.parameters(args)
        returned = lua_api.result_type(returns)
        if returned in ('GameObject', 'any', '') and note and note.get('returns'):
            better, _ = lua_api.type_name(re.split(r'\s', note['returns'].replace(' | ', '|'))[0])
            if re.match(r'^[\w\[\]|]+$', better or ''):
                returned = better
        if name in ('FogOfWar', 'SFXManager', 'WeightedTypeList', 'DiscreteDistribution') and not owner:
            e['kind'] = 'object'
        else:
            e['kind'] = 'method' if owner else 'function'
        e['params'] = parameter_entries(params)
        e['returns'] = returned or 'any'
        if key in ('FindPlanet', 'TaskForce.Get_Type_Of_Unit'):
            e['returns'] = 'PlanetObject' if key == 'FindPlanet' else 'GameObjectType'
        if re.search(r'numbers x, y, z', returns):
            e['returns'] = 'number, number, number'
        if returns.startswith('position, number'):
            e['returns'] = 'Position, number'
        if returned == 'CommandBlock':
            e['block'] = True
        if mode:
            e['modes'] = mode
        if own:
            e['certainty'], e['text'] = own[1], own[2]
        elif note and note['text']:
            e['certainty'], e['text'] = 'inferred', clean(note['text'])
        else:
            e['certainty'], e['text'] = 'unknown', 'No description known.'
            warnings.append(f'Lua: no text for {key}')
        if note and note.get('example') and name in note['example']:
            e['example'] = note['example']
        e['eawAdvanced'] = 'works' if implemented else 'defined, does nothing yet'
        result[key] = e
    for key in texts:
        if key not in used:
            warnings.append(f'lua-natives.txt: {key} is not a host function')

    file = ''
    for line in rows('lua-library.txt'):
        if line.startswith('@file'):
            file = line[5:].strip()
            continue
        head, flags, text = columns(line, 3)
        name, params, returned = signature_parts(head)
        e = OrderedDict(name=name, kind='library', file='Scripts/Library/' + file, params=parameter_entries(params))
        e['returns'] = lua_api.type_name(returned)[0] if returned else 'nil'
        e['certainty'] = 'observed'
        e['text'] = clean(text)
        if 'b' in flags:
            e['blocking'] = True
        if 'd' in flags:
            e['debug'] = True
        if 'h' in flags:
            e['handler'] = True
        note = notes.get(('', name))
        if note and note.get('example') and name in note['example']:
            e['example'] = note['example']
        result[name] = e
    for line in rows('lua-events.txt'):
        head, certainty, text = columns(line, 3)
        name, params, _ = signature_parts(head)
        e = OrderedDict(name=name, kind='event', params=parameter_entries(params), returns='nil', certainty=certainty)
        e['modes'] = 'AI plans'
        e['text'] = clean(text)
        result['event ' + name] = e
    for line in rows('lua-variables.txt'):
        name, kind, where, text = columns(line, 4)
        result['variable ' + name] = OrderedDict(name=name, kind='variable', returns=kind, certainty='observed',
                                                 modes=where, text=text)
    return list(result.values())


def write_mapping(path, entries):
    functions = [e for e in entries if e['kind'] in ('function', 'library', 'object')]
    methods = [e for e in entries if e['kind'] == 'method' and e['owner'] != 'any']
    shared = [e for e in entries if e['kind'] == 'method' and e['owner'] == 'any']
    classes = sorted({e['owner'] for e in methods})
    with open(path, 'w', encoding='utf-8') as f:
        f.write('<?xml version="1.0" encoding="UTF-8"?>\n<!-- Written by tools/docs/generate_docs.py, do not edit. '
                'Return types of the Lua functions; an entry without "returns" returns nothing. -->\n<type-mappings>\n')
        def attributes(e):
            r = e['returns']
            return '' if r == 'nil' else f' returns={quoteattr(r)}'
        f.write('    <classes>\n')
        for c in classes:
            f.write(f'        <class name="{c}" methodCount="{sum(m["owner"] == c for m in methods)}"/>\n')
        f.write('    </classes>\n    <functions>\n')
        for e in sorted(functions, key=lambda x: x['name']):
            f.write(f'        <function name="{e["name"]}"{attributes(e)}/>\n')
        f.write('    </functions>\n    <methods>\n')
        for c in classes:
            for e in sorted([m for m in methods if m['owner'] == c] + shared, key=lambda x: x['name']):
                if e['owner'] == 'any' and any(m['owner'] == c and m['name'] == e['name'] for m in methods):
                    continue
                f.write(f'        <method class="{c}" name="{e["name"]}"{attributes(e)}/>\n')
        f.write('    </methods>\n</type-mappings>\n')


# --- output -----------------------------------------------------------------------------------------------------

def write(path, entries):
    with open(path, 'w', encoding='utf-8') as f:
        f.write('[\n')
        f.write(',\n'.join(json.dumps(e, ensure_ascii=False, separators=(',', ':')) for e in entries))
        f.write('\n]\n')


def write_modding_page(path, tags):
    """Fills the tables of data/eaw-advanced-modding.md."""
    def table(head, lines):
        cells = [[c.replace('|', '\\|').replace('<', '&lt;') for c in line] for line in [head] + lines]
        return '\n'.join('| ' + ' | '.join(c) + ' |' for c in [cells[0], ['---'] * len(head)] + cells[1:])

    sections, name = defaultdict(list), None
    for line in rows('eaw-advanced.txt'):
        if line.startswith('@'):
            name = line[1:].split('|')[0].replace('section', '').strip().split(' ')[0]
        elif name in ('GameConstants', 'GameObject', 'DynamicDeathClone', 'Gamba'):
            tag, kind, default, span, unit, text = columns(line, 6)
            span = span.replace('..', ' to ').strip()
            span = 'from ' + span[:-3] if span.endswith(' to') else span
            sections[name].append([f'`{tag}`', kind, '' if default == '-' else default,
                                   '' if span == '-' else span, '' if unit == '-' else unit, text])
        elif name in ('components', 'files'):
            key, text = columns(line, 2)
            sections[name].append([f'`{key}`' if ' … ' not in key else ' … '.join(f'`{k}`' for k in key.split(' … ')),
                                   text])
    for e in tags.entries:
        if e.get('effectInEawAdvanced'):
            text = re.sub(r'^The original does not read this tag( \(.*?\))?[.:;]?\s*', '', e['text'])
            sections['revived'].append([f"`{e['name']}`", text[:1].upper() + text[1:]])
    heads = {'components': ('Component', 'Meaning'), 'files': ('File', 'Content'), 'revived': ('Tag', 'Meaning')}

    def fill(m):
        key = m.group(1)
        return table(list(heads.get(key, ('Tag', 'Type', 'Default', 'Range', 'Unit', 'Meaning'))), sections[key])
    text = re.sub(r'^@(?:table )?(\w+)$', fill, read('eaw-advanced-modding.md'), flags=re.M)
    if FORBIDDEN.search(text):
        sys.exit(f'eaw-advanced-modding.md: {FORBIDDEN.search(text).group()}')
    with open(path, 'w', encoding='utf-8') as f:
        f.write(text)


def main():
    if len(sys.argv) not in (2, 3) or not os.path.isfile(os.path.join(sys.argv[1], 'xml', 'OriginalTagReference.md')):
        sys.exit(__doc__)
    folder = sys.argv[1]
    root = sys.argv[2] if len(sys.argv) == 3 else RESOURCES
    docs, mappings = os.path.join(root, 'docs'), os.path.join(root, 'mappings')
    os.makedirs(docs, exist_ok=True)
    os.makedirs(mappings, exist_ok=True)

    tags = Tags(folder)
    tags.check_own_tags(folder)
    tags.load_enums()
    tags.load_references()
    tags.load_corrections()
    tags.relate()
    for e in tags.entries:
        if e.get('engine'):
            continue
        use = e['contexts'].values()
        if any(u.get('eaw') for u in use):
            e['engine'] = 'EaW, FoC'
        elif any(u.get('foc') for u in use):
            e['engine'] = 'FoC'
        else:
            e['engine'] = 'unused'
    tags.entries.sort(key=lambda e: (e['name'].lower(), e['name']))
    lua = lua_entries(folder, tags.warnings)
    lua.sort(key=lambda e: (e.get('owner', ''), e['name'].lower()))
    files = [OrderedDict(zip(('name', 'engine', 'text'), columns(l, 3))) for l in rows('files.txt')]
    files += [OrderedDict(name=n, engine='EAWA', text=t) for n, t in tags.files]
    components = [OrderedDict(name=n, engine='EAWA', file=f, text=t) for n, t, f in tags.components]

    contexts = [OrderedDict((k, v) for k, v in c.items()) for c in tags.contexts]
    write(os.path.join(docs, 'contexts.json'), contexts)
    write(os.path.join(docs, 'enums.json'), list(tags.enums.values()))
    write(os.path.join(docs, 'xml-tags.json'), tags.entries)
    write(os.path.join(docs, 'lua-api.json'), lua)
    write(os.path.join(docs, 'files.json'), files + [OrderedDict(c, kind='component') for c in components])
    write_mapping(os.path.join(mappings, 'lua-type-mapping.xml'), lua)

    if len(sys.argv) == 2:
        write_modding_page(os.path.join(HERE, '..', '..', 'docs', 'eaw-advanced-modding.md'), tags)

    bad = 0
    for name in ('contexts', 'enums', 'xml-tags', 'lua-api', 'files'):
        path = os.path.join(docs, name + '.json')
        with open(path, encoding='utf-8') as f:
            for line in f:
                m = FORBIDDEN.search(line)
                if m:
                    bad += 1
                    print(f'{name}: "{m.group()}" in {line[:80]}... {line[max(0, m.start() - 60):m.end() + 40]}')
        print(f'{name}.json: {os.path.getsize(path) // 1024} KB')
    for w in tags.warnings:
        print('warning:', w)
    print('tags:', len(tags.entries), dict(Counter(e['certainty'] for e in tags.entries)),
          dict(Counter(e['engine'] for e in tags.entries)))
    print('lua:', len(lua), dict(Counter(e['certainty'] for e in lua)), dict(Counter(e['kind'] for e in lua)))
    print('enums:', len(tags.enums), 'with', sum(len(e['values']) for e in tags.enums.values()), 'values')
    if bad:
        sys.exit(f'{bad} lines contain words that must not be published')


if __name__ == '__main__':
    main()
