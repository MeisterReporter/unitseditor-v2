"""Reads the Lua host functions: names, arguments and results from HostApiCoverage.md, modes from
original-game-findings.md, behaviour from the *Api.md pages and texts from data/lua-notes.xml."""
import os
import re
import xml.etree.ElementTree as ET

from doctext import FORBIDDEN, clean

# Section of HostApiCoverage.md -> class name the editor uses for the receiver
OWNERS = {
    'Globals': '', 'GameObject': 'GameObject', 'Player': 'PlayerObject', 'GameObjectType': 'GameObjectType',
    'Position': 'Position', 'AITarget': 'AITarget', 'TaskForce': 'TaskForce', 'TaskForce (space)': 'TaskForce',
    'TaskForce (land)': 'TaskForce', 'TaskForce (galactic)': 'TaskForce', 'BlockStatus': 'CommandBlock',
    'Budget': 'Budget', 'FreeStore': 'FreeStore', 'FreeStore (galactic)': 'FreeStore',
    'StoryPlot': 'StoryPlotWrapper', 'StoryEvent': 'StoryEventWrapper', 'Script': 'Script',
    'Thread / Create_Thread': 'Thread', 'GlobalValue': 'GlobalValue', 'ThreadValue': 'ThreadValue',
    'GetCurrentTime': 'GetCurrentTime', 'GameRandom': 'GameRandom',
    'FindPlanet / Find_First_Object': 'FindPlanet', 'FindTarget': 'FindTarget',
    'WeightedTypeList': 'WeightedTypeList', 'DiscreteDistribution': 'DiscreteDistribution', 'FogOfWar': 'FogOfWar',
    'FogOfWar reveal handle': 'FowRevealClass', 'SFXManager': 'SFXManager', 'GetEvent': 'GetEvent',
    '(every script)': '', '(every host object)': 'any',
}
SECTION_MODE = {'TaskForce (space)': 'space', 'TaskForce (land)': 'land', 'TaskForce (galactic)': 'galactic',
                'FreeStore (galactic)': 'galactic'}
# Class names of the older documentation that are not classes of their own
OLD_OWNER = {'GameScoringType': 'GameObjectType', 'GameObjectWrapper': 'any'}
RESULTS = [
    ('table of objects (planets)', 'PlanetObject[]'), ('table of objects', 'GameObject[]'),
    ('table of types', 'GameObjectType[]'), ('object (planet)', 'PlanetObject'), ('object (fleet)', 'GameObject'),
    ('object', 'GameObject'), ('AI target or object', 'AITarget'), ('AI target', 'AITarget'),
    ('block', 'CommandBlock'), ('player', 'PlayerObject'), ('type', 'GameObjectType'), ('bool', 'boolean'),
    ('number', 'number'), ('string', 'string'), ('position', 'Position'), ('story plot', 'StoryPlotWrapper'),
    ('story event', 'StoryEventWrapper'), ('reveal handle', 'FowRevealClass'),
    ('weighted type list', 'WeightedTypeList'), ('WeightedTypeList', 'WeightedTypeList'),
    ('DiscreteDistribution', 'DiscreteDistribution'), ('FogOfWar', 'FogOfWar'), ('SFXManager', 'SFXManager'),
    ('GetEvent', 'GetEvent'), ('nil', 'nil'), ('value', 'any'), ('results', 'any'), ('[U]', ''),
]
TYPE_NAMES = {'void': 'nil', 'integer': 'number', 'float': 'number', 'bool': 'boolean', 'Player': 'PlayerObject',
              'BlockStatus': 'CommandBlock', 'Object': 'GameObject', 'Planet': 'PlanetObject', 'variadic': 'any',
              'GameScoringType': 'GameObjectType', 'GameObjectWrapper': 'any', 'StoryPlot': 'StoryPlotWrapper',
              'StoryEvent': 'StoryEventWrapper', 'MarkupBlockStatus': 'CommandBlock', 'str': 'string'}


def type_name(text):
    text = (text or '').strip().strip('`')
    optional = bool(re.search(r'optional|\?|\|\s*nil', text, re.I))
    text = re.sub(r'\(?optional\)?|\?|\|\s*nil', '', text, flags=re.I).strip(' ,')
    m = re.match(r'table<\s*number\s*,\s*(\w+)', text)
    if m:
        text = m.group(1) + '[]'
    parts = [p.strip() for p in re.split(r'\||\bor\b', text) if p.strip()]
    parts = [TYPE_NAMES.get(p, TYPE_NAMES.get(p.rstrip('[]'), p.rstrip('[]')) + ('[]' if p.endswith('[]') else ''))
             for p in parts]
    return '|'.join(dict.fromkeys(parts)), optional


def cells(line):
    return [c.strip().replace('\\|', '|') for c in re.split(r'(?<!\\)\|', line.strip())[1:-1]]


def host_functions(folder):
    with open(os.path.join(folder, 'scripting', 'HostApiCoverage.md'), encoding='utf-8') as f:
        section = None
        for line in f:
            if line.startswith('## '):
                section = line[3:].strip()
            elif line.startswith('| `') and section in OWNERS:
                c = cells(line)
                yield section, c[0].strip('`'), c[1], c[2], c[3].startswith('implemented')


def modes(folder):
    """(type, name) -> modes, from the list of the observed functions."""
    result = {}
    with open(os.path.join(folder, 'original-game-findings.md'), encoding='utf-8') as f:
        text = f.read()
    start = text.index('##### A.6')
    for line in text[start:text.index('\n#### ', start)].split('\n'):
        c = cells(line) if line.startswith('| ') else []
        if len(c) == 5 and c[1].startswith('`') and c[4]:
            result.setdefault(c[1].strip('`'), {})[c[0]] = re.sub(r'\s*\[[VLU]\]', '', c[4])
    return result


def api_texts(folder):
    """name -> behaviour described on the pages of the implemented functions."""
    result = {}
    for page in ('MatchApi', 'OrderApi', 'AiApi', 'FogApi', 'PresentationApi', 'GameObjectScripts', 'ScriptHost'):
        path = os.path.join(folder, 'scripting', page + '.md')
        if not os.path.isfile(path):
            continue
        with open(path, encoding='utf-8') as f:
            heading = ''
            for line in f:
                if line.startswith('#'):
                    heading = line.strip('# \n')
                if not line.startswith('| `') or re.search('Measured|Stub', heading):
                    continue
                c = cells(line)
                if len(c) < 2:
                    continue
                names = re.findall(r'`(?:\w+[.:])?([A-Za-z_]\w*)(?:\([^`]*\))?`', c[0])
                text = clean(c[2] if len(c) > 2 and len(c[2]) > len(c[1]) else c[1])
                text = re.sub(r'`(?:[a-z]+::)?[A-Z]\w*::\w+`\s*(?:\([^)]*\))?', '', text)
                if len(names) <= 3 and len(text) > 20 and '::' not in text and not FORBIDDEN.search(text):
                    for name in names:
                        result.setdefault(name, text)
    return result


def tidy(text):
    text = re.sub(r'[^\x00-\u2fff]|\ufe0f|[\u2600-\u27bf]', '', text)
    text = re.sub(r'(\b[a-z_]\w*):([A-Z]\w*\()', r'\1.\2', text)
    return re.sub(r'\s+', ' ', text).strip()


def reindent(rows):
    """Indents Lua code by its blocks; the notes lost their indentation."""
    result, depth = [], 0
    for row in rows:
        code = re.sub(r'--.*|"[^"]*"', '', row)
        opened = len(re.findall(r'\b(?:function|then|do|repeat)\b|\{', code)) - len(re.findall(r'\belseif\b', code))
        closed = len(re.findall(r'\b(?:end|until)\b|\}', code))
        first = re.match(r'(?:end|until|else|elseif)\b|\}', code)
        result.append('    ' * max(0, depth - (1 if first else 0)) + tidy(row) if row else '')
        depth = max(0, depth + opened - closed)
    return '\n'.join(result)


def notes(path):
    """(owner, name) -> {text, params, returns, example} from the older hand-written documentation."""
    result = {}
    for entry in ET.parse(path).getroot().iter('entry'):
        name = entry.get('for')
        owner, _, method = name.rpartition('.')
        owner = OLD_OWNER.get(owner, owner)
        body = entry.text or ''
        lines = [l.strip() for l in body.strip().split('\n')]
        head = []
        for l in lines:
            if l.startswith('**') and l.split('**')[1].endswith(':'):
                break
            head.append(l)
        note = {'text': tidy(re.sub(r'\*\*', '', ' '.join(head)))}
        def block(title):
            m = re.search(r'\*\*' + title + r':\*\*(.*?)(?=\n\s*\*\*[A-Z][\w /]*:\*\*|\Z)', body, re.S)
            return m.group(1).strip('\n') if m else ''
        params = []
        listed = re.sub(r'\n[ \t]+(?=[^-*\s])', ' ', block('Parameters'))
        for m in re.finditer(r'^[ \t]*[-*][ \t]*`([^`]+)`[ \t]*(?:\(([^)]*)\))?[ \t]*[-:–]?[ \t]*(.*)$', listed, re.M):
            kind, optional = type_name(m.group(2))
            params.append({'name': m.group(1).strip(), 'type': kind,
                           'optional': optional or 'optional' in m.group(3).lower()[:12], 'text': tidy(m.group(3))})
        note['params'] = params
        returns = tidy(block('Returns'))
        note['returns'] = returns
        code = re.search(r'```lua\n(.*?)```', block('Example'), re.S)
        if code:
            rows = code.group(1).rstrip().split('\n')
            note['example'] = reindent(re.sub(r'(\b[A-Za-z_]\w*):([A-Z]\w*\()', r'\1.\2', r).strip() for r in rows)
        overloads = re.findall(r'`([^`]+\([^`]*\)[^`]*)`', block('Overloads'))
        note['overloads'] = [tidy(o) for o in overloads]
        if (owner, method) not in result:
            result[(owner, method)] = note
    return result


def parameters(args):
    """Parameters from an argument text such as `2 or 3 (perception name, player, optional AI target or object)`."""
    m = re.match(r'^(any|\d+)(?:\s*(or|to)\s*(\d+|more))?\s*(?:\((.*)\))?', args)
    if not m or not m.group(4):
        return []
    result, optional = [], False
    for part in re.split(r'[,;]\s*(?![^()]*\))', re.sub(r'\s*\[[VLU]\]', '', m.group(4))):
        part = part.strip()
        if part == '...' or not part:
            result.append({'name': '...', 'type': 'any', 'optional': True, 'text': ''})
            continue
        optional = optional or part.startswith('optional')
        text = re.sub(r'^optional\s+', '', part)
        kinds = []
        for word, kind in (('bool', 'boolean'), ('string', 'string'), ('name', 'string'), ('number', 'number'),
                           ('player', 'PlayerObject'), ('planet', 'PlanetObject'), ('AI target', 'AITarget'),
                           ('taskforce', 'TaskForce'), ('table', 'table'), ('function', 'function'),
                           ('position', 'Position'), ('type', 'GameObjectType'), ('object', 'GameObject'),
                           ('value', 'any')):
            if re.search(r'\b' + word + r's?\b', text, re.I) and not (kinds and word in ('name', 'type')) \
                    and not (word == 'player' and 'string' in kinds) and not (word == 'position' and 'table' in kinds):
                kinds.append(kind)
        result.append({'name': re.sub(r'\W+', '_', re.sub(r'\([^)]*\)', '', text)).strip('_').lower() or 'value',
                       'type': '|'.join(kinds) or 'any', 'optional': optional, 'text': ''})
    minimum = 0 if m.group(1) == 'any' else int(m.group(1))
    for i, p in enumerate(result):
        if i >= minimum and m.group(2):
            p['optional'] = True
    return result


def result_type(text):
    text = re.sub(r'\s*\[[VL]\]', '', text)
    for start, kind in RESULTS:
        if text.startswith(start):
            return kind
    return ''
