# Units Editor 2

![Release](https://img.shields.io/badge/release-2026.4-goldenrod?style=flat-square)
![Version](https://img.shields.io/badge/version-2.1-blue?style=flat-square)
![Status](https://img.shields.io/badge/status-Alpha-orange?style=flat-square)
![Java](https://img.shields.io/badge/Java-21+-red?style=flat-square)
![License](https://img.shields.io/badge/license-GPL_v3-green?style=flat-square)
![Platform](https://img.shields.io/badge/platform-Windows%20%7C%20Linux-lightgrey?style=flat-square)

**Units Editor 2** is an open-source modding tool for *Star Wars: Empire at War*, designed to make editing and managing mod files faster, easier, and more accessible. Whether you're tweaking unit stats, managing localization strings, or working with texture atlases, Units Editor 2 provides a modern interface built specifically for EaW modders.

---

## Features

### Editors
- **Unit Editor** – Edit units in a form or as XML, with documentation, damage analysis and validation
- **XML Editor** – Completion, documentation and checks for more than 3,000 tags, and go to definition
- **LUA Editor** – Syntax highlighting, completion and a reference of the game's API
- **DAT Editor** – Localization files (`MasterTextFile_*.dat`) of all languages side by side
- **MTD Editor** – Texture atlases of the interface with live preview, import and export
- **MEG Editor** – Browse, extract, replace, rename and add files in archives
- **Alamo Object Viewer** – Models with their original shaders, meshes, bones, materials and animations
- **Alamo Particle Editor** – Particle systems with live preview and undo
- **Textures, sounds, movies, camera paths, shaders** – DDS and TGA, WAV and MP3, BIK, TEC, FX and FXO
- Everything else opens in a text or hex editor. **Maps (`.ted`) are not supported yet.**

### The way the game sees it
- Files are found in the order the game loads them: your mod, the mods below it, Forces of Corruption, Empire at War, loose files before archives
- **Originals and game files** browses and searches everything that is loaded, including the content of archives. Files of the game are never changed: saving puts a copy into your mod
- Names that lead to nothing are underlined, and resting the mouse on one shows what it stands for
- **Problems of the mod** lists mistakes, missing names and files nothing uses, checked in the background
- **Handbook** to browse or search: guides, tags by topic, allowed values, Lua and the files of the game
- Shaders of the mod and the game are translated for the 3D view

### AI Copilot
- Works with local models through [Ollama](https://ollama.com), made for models of up to 12B. No data leaves your computer
- Alternatively any server with an OpenAI compatible interface, Gemini or Claude
- Finds and changes units, texts and scripts through the editors: you see every change, can undo it, and nothing is saved without your consent

### External agents
- Claude Code and other agents that speak MCP get the same tools as the Copilot, working in the open editor
- They can also take screenshots, list the problems of the mod, compare units and operate the interface like you do
- Turn it on in **File → Settings → External agents**, which also shows the command to connect

### Mod Management
- Run configurations start your mod in the original game or in **EAW Advanced**, including its sandbox and data check
- Tags and files that only EAW Advanced knows are documented and checked, see [Modding for EAW Advanced](docs/eaw-advanced-modding.md)
- Automatic backups before saving DAT and MTD files

---

## Requirements

- **Release Builds** comes bundled with a JRE, so no additional installation is needed
- **Manual Build:** Java 21 (JDK required)
- **[Ollama](https://ollama.com)** – required for a local AI Copilot feature (optional for everything else)
    - Recommended model: `gemma4:e4b`, or `qwen3:8b`
- A copy of *Star Wars: Empire at War* with an existing mod project

---

## Installation

Download the installer for your OS from the [Releases](../../releases) page, then follow the steps below.

<details>
<summary><strong>Windows</strong></summary>

1. Download the `.exe` installer.
2. Double-click the downloaded file and follow the setup wizard.
3. Launch **Units Editor 2** from the Start Menu.

</details>

<details>
<summary><strong>Linux (Debian/Ubuntu) — .deb</strong></summary>

**Via terminal:**
```bash
sudo apt install ./<filename>.deb
```
> **Note:** Replace `<filename>` in the command with the actual name of the file you downloaded.

**Via GUI (GNOME Software, Discover, etc.):**
1. Download the `.deb` file. 
2. Double-click it to open it in your software manager.
3. Click **Install**.

</details>

<details>
<summary><strong>Linux (Fedora/RHEL) — .rpm</strong></summary>

**Via terminal:**
```bash
sudo dnf install ./<filename>.rpm
```
> **Note:** Replace `<filename>` in the command with the actual name of the file you downloaded.

**Via GUI (GNOME Software, Discover, etc.):**
1. Download the `.rpm` file.
2. Double-click it to open it in your software manager.
3. Click **Install**.

</details>

### First Launch

Open your mod's root directory via **File → Open mod…**.

---

## Supported Operating Systems

| OS                                  | Status      |
|-------------------------------------|-------------|
| Windows 10 / 11                     | ✅ Supported |
| Linux (tested on Fedora with GNOME) | ✅ Supported |
| macOS                               | ❓ Untested  |

---

## Contributing

Contributions are always welcome! If you have ideas for new features, find a bug, please **look at existing requests** before opening a pull request. This helps avoid duplicate work and ensures contributions fit the direction of the project.

If you want to contribute code as developer, please contact **me**.

You can get in touch by opening an [Issue](../../issues) on GitHub.

---

## License

This project is licensed under the **GNU General Public License v3.0**.
See [LICENSE](LICENSE) for the full license text.

---

*Star Wars: Empire at War is a trademark of LucasArts / Disney. This project is not affiliated with or endorsed by LucasArts, Disney, or Petroglyph Games.*