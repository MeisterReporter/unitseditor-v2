# Units Editor 2

![Release](https://img.shields.io/badge/release-2026.3-goldenrod?style=flat-square)
![Version](https://img.shields.io/badge/version-2.0-blue?style=flat-square)
![Status](https://img.shields.io/badge/status-Alpha-orange?style=flat-square)
![Java](https://img.shields.io/badge/Java-21+-red?style=flat-square)
![License](https://img.shields.io/badge/license-GPL_v3-green?style=flat-square)
![Platform](https://img.shields.io/badge/platform-Windows%20%7C%20Linux-lightgrey?style=flat-square)

**Units Editor 2** is an open-source modding tool for *Star Wars: Empire at War*, designed to make editing and managing mod files faster, easier, and more accessible. Whether you're tweaking unit stats, managing localization strings, or working with texture atlases, Units Editor 2 provides a modern interface built specifically for EaW modders.

---

## Features

### Editors
- **Unit Editor** – Edit Units by GUI with support for Analytic Tools and automation of common tasks. Includes Unit validation (Warnings, Problems, Errors).
- **XML Editor** – Browse, edit, and manage GameObject definitions with full attribute support
- **DAT Editor** – Edit localization files (`MasterTextFile_*.dat`) with search, filter, and per-entry editing
- **MTD Editor** – Visual editor for MegaTexture Directory files with a live texture atlas preview, region highlighting, and texture import/export
- **LUA Editor** – Syntax-highlighted script editor with autocompletion backed by a built-in EaW LUA API reference
- **Alamo Particle Editor** – Renders Particles and allows editing of their properties with live preview. (Editing coming soon)
- **Alamo Object Viewer** – Renders 3D models and allows to inspect their Meshes and Bones.
- **Meg Editor (Coming Soon)** – Browse and edit .meg files. Import and Export files into them.
- **Map Editor (Coming Later)** – Edit Maps of the Game, instantly with Mod assets.

### AI Copilot (Experimental)
- Integrated AI assistant powered by a local LLM (via Ollama) – no data leaves your machine or public API Provider (Gemini, more coming later)
- Answers questions about EaW XML and LUA attributes using a built-in documentation knowledge base
- Can search and read files directly from your mod project to give context-aware answers

### Mod Management
- Project-based workspace – open your mod folder and all editors work from the same root
- Automatic backups before saving DAT and MTD files

---

## Requirements

- **Release Builds** comes bundled with a JRE, so no additional installation is needed
- **Manual Build:** Java 21 (JDK required)
- **[Ollama](https://ollama.com)** – required for a local AI Copilot feature (optional for everything else)
    - Recommended model: `qwen3:7b` or larger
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

Open your mod's root directory via **File → Open Project**.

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