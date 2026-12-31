# Documentation generator

Writes the documentation resources of the editor:

| File in `src/main/resources/org/rawedit/unitseditor` | Content |
|---|---|
| `docs/xml-tags.json` | XML tags with context, type, unit, default, engine and certainty |
| `docs/enums.json` | allowed values |
| `docs/contexts.json` | rules that tell which context an element belongs to |
| `docs/lua-api.json` | Lua functions, methods, library functions, events and variables |
| `docs/files.json` | data files, and the interface components of Empire at War Advanced |
| `mappings/lua-type-mapping.xml` | return types for the Lua parser |

Without an output folder it also writes `docs/eaw-advanced-modding.md`, the page about everything that only Empire at War
Advanced knows.

The results are committed. The editor needs neither this folder nor the project Empire at War Advanced.

## Usage

Python 3.10 or newer, no packages.

```sh
python3 tools/docs/generate_docs.py <empire-at-war-advanced>/documentation
```

It prints the numbers of entries, warnings about data that do not fit together, and stops with an error when a text
contains words that must not be published (`forbidden` in the rules below).

`private/source-rules.json` holds the rules that clean the texts of the reference. It quotes the unpublished reference, so
it is ignored by git and must be kept together with that reference. The generator does not run without it.

After a change of `data/contexts.json` or of the game data, count the use of the tags again first. The folder must hold
`Base/Data/XML` and `FoC/Data/XML`:

```sh
python3 tools/docs/mine_usage.py "<Empire at War>"
```

The kinds of names that tags hold (`refs`) are found by comparing the values in the original data with everything that
has a name there. Run it before the generator when the game data or contexts change:

```sh
python3 tools/docs/mine_references.py "<Empire at War>"
```

## Sources

`xml/OriginalTagReference.md`, `original-game-findings.md` and `scripting/HostApiCoverage.md` of the documentation
folder, and the files in `data/`, which are edited by hand unless noted:

| File | Content |
|---|---|
| `contexts.json` | contexts of tags |
| `usage.json` | written by `mine_usage.py` |
| `references.json` | written by `mine_references.py` |
| `corrections.txt` | texts that replace those of the reference, where entries contradicted each other |
| `enums.txt`, `behaviours.txt`, `abilities.txt`, `damage-armor.txt` | allowed values |
| `context-notes.txt` | tags that mean different things in different contexts |
| `notes.txt` | additions to single tags |
| `eaw-advanced.txt` | everything only Empire at War Advanced knows |
| `eaw-advanced-modding.md` | text around the tables of `docs/eaw-advanced-modding.md` |
| `elements.txt` | texts and types of single elements the reference does not describe |
| `files.txt` | data files |
| `lua-natives.txt`, `lua-library.txt`, `lua-events.txt`, `lua-variables.txt` | Lua texts |
| `lua-notes.xml` | older Lua documentation: parameter names, examples and texts not replaced by `lua-natives.txt` |

## Format

Every JSON file is an array with one entry per line. Fields without a value are left out.

**Tags:** `name`, `group`, `contexts` (context → `eaw` and `foc` number of uses, `files`, `min`, `max`, `example`,
`container`), `main` (context the text describes when there are several), `type` (readable), `kind` (for checks: `bool`,
`int`, `float`, `floats`, `ints`, `vector2`, `vector3`, `color`, `text`, `keyword`, `names`, `mask`, `object`,
`objects`, `sfx`, `speech`, `music`, `faction`, `textid`, `texture`, `block`), `unit`, `default`, `min`, `max`, `enums`
(context → enum id), `refs` (context → kind of name), `related`, `text`, `note`, and

- `engine`: `EaW, FoC`, `FoC`, `unused` (known to the game but not used by its data) or `EAWA`, which does nothing in
  the original game;
- `original`: `table` (read), `name` (read by its name) or `no` (not found);
- `ignored`: the original ignores the tag, `effectInEawAdvanced`: Empire at War Advanced uses it;
- `certainty`: `observed` in the original game, `implemented` and checked in Empire at War Advanced, `inferred` from
  data and names, `unknown`.

A name has several entries when it means different things in different contexts.

**Lua:** `name`, `owner` (class of a method), `kind` (`function`, `method`, `library`, `event`, `object`, `variable`),
`params` (`name`, `type`, `optional`, `text`), `returns`, `block` (returns a command to wait for), `blocking` (waits
itself), `debug`, `handler`, `modes`, `file`, `eawAdvanced`, `certainty`, `text`, `example`.
