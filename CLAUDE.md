# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Units Editor 2 is a JavaFX desktop IDE for modding *Star Wars: Empire at War* (EaW) and its expansion Forces of Corruption (FoC). Java 21, Gradle (Kotlin DSL), GPL v3, runs on Windows and Linux.

## Commands

`gradlew` is committed without the executable bit, so call it through `sh` on Linux (`gradlew.bat` on Windows).

```bash
sh gradlew compileJava                                      # fast compile check
sh gradlew run                                              # start the app
sh gradlew run --args="--open /path/to/mod --debug"         # open a mod root directly
sh gradlew runtimeZip                                       # app + bundled JRE as zip
sh gradlew jpackage                                         # native installer (current OS only, no cross-building)
```

App arguments (parsed in `SplashWindow`): `--open <mod root>`, `--debug` (print DEBUG logs to stdout), `--demo` (open `DemoWindow`). `--mcp` (in `Launcher`) runs only the bridge between stdin/stdout and the agent interface of a running editor.

jlink and jpackage are taken from the JDK of the toolchain, because the Java that runs Gradle may be a JRE. The version is only set in `build.gradle.kts`; `Globals` reads it from `version.properties`.

### Tests

```bash
sh gradlew test --tests "org.rawedit.SomeTest.someMethod"    # a single test
```

Tests that need game data skip themselves unless these are set: `EAW_GAME_DATA` (folder with `Base/Data` and `FoC/Data`), `UE_TEST_DATA` and `EAW_TEST_DATA` (`:`-separated `Data` folders), `EAW_INSTALLATION` (installed game with `GameData` and `EAWX`). The complete run with all of them takes about three minutes. Never write into those folders.

- `tools/ui-probe.sh --open <mod>` starts the app on an invisible display (gamescope) with its own user folder in `build/uitest/home`; `UiProbe` then takes clicks, keys and screenshots over HTTP. Use it to look at every change of the interface.
- `tools/assistant-eval.sh <mod> <ollama model> [task]` measures the Copilot. Run it before and after changing prompt or tools.
- `org.rawedit.Test` in the main source set is a manual debugging helper and uses `ai/rag`, which nothing else needs.

## Architecture

### Startup and global state

`Launcher` → `UnitsEditorApplication` → `SplashWindow`, which reads the settings, extracts the docs to `~/.ue/copilot/knowledge/builtin`, and opens `WelcomeWindow` (first run), `RecentProjectsWindow`, or `MainWindow` with a `Project`.

`Instance` is the static hub for the open project. `loadResources()` first builds the `ResourceIndex` and then loads the parsed game data (hardpoints, projectiles, constants, DAT, MTD) in parallel on daemon threads; `whenLoaded()` completes in any case, also if a step fails. Getters return `null` until their loader has finished. The `IdentifierIndex` (`file → name → IdentifierEntry`) is behind go-to-definition and validation. Open files with `Instance.openEditor(…)`.

`FileWatcher` reports changed files to `Instance.updateIndexingData`, which updates the indexes, the documentation and, through `addFilesChangedListener`, the project tree and open tabs (`EditorArea.filesChanged` reloads clean tabs and asks for changed ones).

### Files of the game (`vfs`)

`ResourceIndex` knows every file the game would load, in its order: Empire at War, Forces of Corruption, base mods, the project; loose files beat archives (`MegArchive`). Always look game files up there, e.g. `Instance.getResources().find("Data/Art/Textures/x.dds")`, and read archive entries through `ResourceCache`. Only the last tier is editable. An editor's `save()` starts with `if (GameFiles.save(this)) return;` or the like, which puts a copy of a foreign file into the mod.

### Editors

`EditorFactory` picks an `Editor` by content (text or binary) and extension. Two cases need more than the extension: XML files containing a known `UnitType` tag open in `UnitEditor`, others in `ObjectEditor`; `.alo` files open in `AlamoObjectViewer` or `AlamoParticleEditor` depending on the chunk header.

Editors for binary files extend `components/editors/common/AssetEditor` (toolbar, side panel, background loading, undo stack, unsaved state) or `components/editors/alamo/AlamoEditor` for everything with a 3D view. Text files keep their encoding, BOM and line ends through `TextFile`/`TextContent`; many original files are Windows-1252 without saying so, so never read them as UTF-8 by hand.

`EditorArea` owns the tabs. An `Editor` contributes its own sidebar panels and status bar nodes through `sidebarItems()` and `bottomBarItems()`, and `MainWindow` swaps them on tab change. `gotoDestination(EditorDestination<?>)` receives a type that depends on the editor: an `Integer[]{line, column}` (0–2 entries, line is 1-based despite the Javadoc) for text editors, an entry key `String` for DAT and MTD.

### UI framework (`org.rawedit.javafx`)

Windows extend `BaseWindow` and are created with `WindowBuilder`; reusable parts use `BaseFragment`/`FragmentBuilder`. Arguments arrive through `putArguments(Queue<Object>)`: call `super.putArguments(args)` first, then poll your own. `windowOpened()` is the post-show hook. Window classes expose `LAYOUT`, `TITLE` and `BUNDLE` constants. Most editors and larger components load their FXML themselves with `FXMLLoader`.

FXML, CSS, shaders, bundles and docs live under `src/main/resources/org/rawedit/unitseditor/`. Styling is a single dark theme, `assets/css/islands-dark.css`, built on JavaFX looked-up colors such as `-color-panel-gray`; use those instead of hard-coded colors (list in `docs/Theme.md`).

UI strings go into resource bundles; always add keys to both the `_en_US` and `_de_DE` file. `LangClass` and `OldSettings` are leftovers from version 1 (`LangClass` reads `/lang/*.xml`, which no longer exists); do not use them in new code.

### Units, hardpoints and EaW XML

XML files have two views, "Form" and "XML", of one text: the `CodeArea` of `XMLEditor`. `components/editors/form/ObjectEditor` adds the form to it, `UnitEditor` extends that with hardpoints, a summary and problems (`components/editors/unit`).

- `FormModel` builds the fields from the text and the documentation (`DocsService`), so a new tag appears in the form as soon as it is documented. There is one `FieldControl` per kind of value.
- Every change is a small text edit from `unit/XmlEdits`, written with `ObjectForm.write`. Undo, unsaved state, agents and the XML view work with it for free. Never write an object back as a whole.
- Hardpoints are in other files. `HardpointStore` holds copies of those of the shown unit in a text of its own and writes the changed ones back on saving, through the open tab if there is one.
- `UnitSummary` computes the damage for the form and for the tool `unit_stats`. A unit can also fire by itself (`Projectile_Types` plus the behaviour `WEAPON`, "In Unit" in the list of hardpoints), as fighters and infantry do.
- `XmlOutline` is the parser for all of this. It keeps offsets and accepts broken XML.
- `IdentifierIndex` must know an object before its name can be suggested or followed.

### Petroglyph binary formats (`petroglyph/files`)

`dat` (localization), `mtd` (texture atlas) and `alamo` (`.alo` models and particles, chunk-based, parsed by `AlamoParser`; particle format in `docs/ParticleFile.md`). DAT and MTD create backups before saving, limited by `ProjectSettings`.

`fx` reads compiled (`.fxo`) and source (`.fx`) effects of the game and translates them to GLSL; `alamo/renderer` draws with them and falls back to the shaders in `assets/shader`. `.fx` needs `libvkd3d-shader` (Linux) or `d3dcompiler_47.dll` (Windows, untested).

3D rendering uses LWJGL offscreen: `GLContext` owns one hidden GLFW window shared by all viewers, and each viewer copies its framebuffer into a `WritableImage` from an `AnimationTimer`. All GL calls therefore run on the JavaFX thread and must be preceded by `GLContext.getInstance().makeCurrent()`; only file parsing happens in background threads.

### Documentation (`docs`)

`DocsService` answers everything about XML tags and Lua functions from `resources/…/docs/*.json`, which `tools/docs` generates; do not edit them by hand. Tags are looked up by context (`contextOf(path)`), because the same name means different things in different objects. `TagValidator` and `ProjectValidator` produce the findings shown in the editors. `concepts.md` and `examples.md` are guides for the assistants. Publicly visible texts say "observed in the original game" and never how a fact was found.

`Handbook` arranges all entries and guides as pages for browsing; `HandbookView` shows it in the sidebar and in `HandbookWindow`, and `Instance.openHandbook(id)` opens a page. Links in texts use the `ue:` addresses of `DocLinks`.

### References and problems (`references`, `problems`)

- `DocEntry.references` says which kind of name (`RefKind`: text, object, model, sound…) a tag holds, per context. The data come from `tools/docs/mine_references.py`. `References.current()` resolves names in the open project; tooltips, underlining, completion, the form and `ReferenceChecker` all go through it. A name counts as missing only if its kind is known for certain: the original data must give no findings (`ReferenceGameDataTest`).
- `ProblemService` checks the whole mod with `ModChecker` in the background, `ProblemsPanel` shows the result. `UnusedFiles` decides what nothing uses; it never reports files that replace one of the game or that `docs/files.json` or `docs/loaded-by-game.txt` lists, because the game loads those by itself. `UsedNames` collects the names from all texts and binary files, including parts of names put together in Lua. When in doubt a file counts as used, and without all data of the game nothing is reported. What is checked is set per mod in `ProjectSettings` (`KEY_CHECK_*`).

### Assistants (`agent`, `org.rawedit.ai`)

The Copilot and external agents share the tools in `agent/ProjectTools`. A tool is an `AgentTool` with an `Effect`: `READ`, `EDIT` (unsaved change in an editor, undoable) or `COMMIT` (writes or starts something, needs the user's consent in the Copilot). All changes go through `Workspace`, whose real implementation `EditorWorkspace` edits the `CodeArea` of the open tab. Results and errors are short English sentences that say what to do next, because small models depend on it.

- `ai/agent/Assistant` is the loop, tuned for local models up to 12B: a constant system prompt, corrections when a model claims or announces something without calling a tool, repeated calls answered from memory. `ai/llm` has the backends; `TextCalls` recovers tool calls written as text.
- External agents get more than the Copilot: `EditorTools` (tabs, handbook) and `UiTools` (`screenshot`, `list_ui`, `click`, `set_value`…), which reach everything the user can. Mark controls that hold secrets, start programs or answer a permission question with `AgentLock.lock(node)`; they are then neither shown nor usable. Give icon buttons a tooltip, it is their name for agents.
- `agent/mcp/McpServer` offers the tools over MCP (Streamable HTTP, only on 127.0.0.1, with a token from `~/.ue/mcp.json`), `McpBridge` over stdin/stdout.

### Starting the game (`launcher`)

`RunConfigurations` are stored per mod, `GameRunner` starts them: the original game through Steam or directly, or EAW Advanced (`EawAdvanced` builds its command line). What EAW Advanced adds for mods is described in `docs/eaw-advanced-modding.md`.

### Settings

`SettingsManager` provides `ProgramSettings` (`~/.ue/global.json`) and, per mod, `ProjectSettings` and `UnitEditorSettings` (`<mod>/.ue/*.json`). `<mod>/.ue/.eaw` or `.foc` marks the game type. Add a setting as a `KEY_*` constant plus a default in `toDefaults()`.

Values are stored with their Java class name by `PolymorphicTypeAdapter`, so renaming or moving a stored class breaks existing settings files. For custom classes it skips `private`, `final` and `static` fields.

## Pitfalls

- **Paths inside a mod:** resolve them with `FileUtil.findSubFile(parent, "Art", "Models", …)`, not `new File(…)`. EaW assumes a case-insensitive file system, and mods must also work on Linux. Pass one path segment per argument.
- **Classpath resources:** read them as streams. `new File(resource.toURI())` works with `gradlew run` but throws once the resources are inside a JAR, as in packaged builds. The same goes for listing packages.
- **Numbers:** the format locale is always US (`Language.apply()`), because the game needs decimal points.
- **Background work:** use daemon threads, return to the UI with `Platform.runLater`, and report progress through `ProgressNotificationManager`.
- **Logging:** use `Logger.getClientInstance()`. It writes to `logs/` in the working directory.
- **Third-party and generated code:** `net.npe`, `net.platinumdigitalgroup.jvdf` and `org.antlr.lua` are vendored. The Lua parser is generated ANTLR output, but its grammar is not in the repository.
