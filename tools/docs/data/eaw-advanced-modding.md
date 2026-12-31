<!-- Written by tools/docs/generate_docs.py from data/eaw-advanced-modding.md and data/eaw-advanced.txt. Do not edit. -->

# Modding for EAW Advanced

*Empire at War Advanced* (EAW Advanced) runs mods for Empire at War and Forces of Corruption. It also reads tags and
files that the original game does not know. This page lists all of them. **In the original game they do nothing**: the
tags are ignored and the files are never opened. A mod can contain them and still work in both.

Many of the features are options of the player, or of the host of a match, in the menu "EaW: Advanced". They are all off
by default. A mod cannot switch them on.

## Files

### Which file wins

A file is looked for in this order: the last mod of the command line, earlier mods, Forces of Corruption, Empire at War,
and last the files built into EAW Advanced.

* A file with the same path replaces the other one **as a whole**. What it leaves out is gone. So start from the complete
  default file and change what you need.
* `eaw --export-builtin=<folder>` writes all built-in files into a folder.
* Copy only the files you change. A copied file also hides later corrections of the built-in one.

### Built-in files a mod can replace

All paths are below `Data/`.

@files

`XML/GUIDialogs.xml` may contain entries named `IDD_EAWA_GAMBA` and `IDC_EAWA_GAMBA_*` for the look of the slot machine's
window. A bone `b_eawa_gamba` in the model of the command bar places the button of the slot machine.

### Texts

The texts with keys `EAWA_...` are built in and cannot be replaced. Where a file names a text, a mod can use a key of its
own master text file. In the dialog script the key must start with `TEXT_`.

## Tags in GameConstants.xml

`Emissive_Light_*` belongs to the option "Emissive lights", `Direct_Control_*` to "Direct control of ships and fighters".
A mod with its own match list needs both `Lobby_Server_*` tags.

@table GameConstants

`Direct_Control_Climb_Speed_Fraction` and `Direct_Control_Throttle_Seconds` of earlier versions are not read any more.

## Tags of game objects

@table GameObject

The value `LIGHT_SOURCE` in `Behavior`, `SpaceBehavior` or `LandBehavior` is new as well:

```xml
<SpaceUnit Name="My_Beacon">
    <Variant_Of_Existing_Type>My_Station</Variant_Of_Existing_Type>
    <SpaceBehavior>LIGHT_SOURCE, SELECTABLE</SpaceBehavior>
    <Light_Source_Name>My_Red_Light</Light_Source_Name>
    <Light_Source_Bone>B_LIGHT</Light_Source_Bone>
</SpaceUnit>
```

The lights themselves are defined in `XML/LightSources.xml` with tags of the original game (`Diffuse`, `Intensity`,
`Radius`, `Falloff_Start`, `Auto_Destruct_Time`, `Auto_Destruct_Fade_Time`, `Blob_Radius`, `Blob_Color`,
`Blob_Intensity`). They are drawn with the option "Dynamic lights".

## Wrecks that break apart: DynamicDeathClone

`<DynamicDeathClone Name="...">` is a new kind of object for any file that `XML/GameObjectFiles.xml` lists. A unit uses it
like every other death clone:

```xml
<DynamicDeathClone Name="My_Wreck">
    <Fragment_Count>24</Fragment_Count>
    <Breakup_Interval_Min>0.3</Breakup_Interval_Min>
    <Breakup_Interval_Max>1.0</Breakup_Interval_Max>
</DynamicDeathClone>

<SpaceUnit Name="My_Cruiser">
    <Death_Clone>Damage_Normal, My_Wreck</Death_Clone>
</SpaceUnit>
```

`Variant_Of_Existing_Type` works here too. With the option "Dynamic wrecks", space units of the categories Corvette,
Frigate, Capital, Super and Structure break apart with the default values even without such an object. The original game
finds no object of that name, so a mod for both games should keep an ordinary death clone.

@table DynamicDeathClone

`Interior_Material` and `Interior_Glow_Material` hold one element with the name of a shader, which holds its parameters.
The built-in shader `EawAdvancedWreckGlow` has the textures `BaseTexture` and `NormalTexture` and these parameters:
`Color` (2, 2, 2), `CoolColor` (1, 0.3, 0.1), `Cooling` (1.5), `Relief` (0.35), `Flicker` (0.3), `DriftScale` (0.17) and
`DriftSpeed` (0.015).

## Slot machine: EawAdvancedGamba.xml

The rules of the option "Gamba Gamba". The root element is `<EawAdvancedGamba>`.

@table Gamba

```xml
<EawAdvancedGamba>
    <Reels>3</Reels>
    <Rows>3</Rows>
    <Paylines>1</Paylines>
    <Symbol Name="Fighter">
        <Texture>i_button_x-wing.tga</Texture>
        <Weights>6, 6, 6</Weights>
    </Symbol>
    <Symbol Name="Joker">
        <Texture>i_button_star_destroyer.tga</Texture>
        <Weights>1</Weights>
        <Wild>Yes</Wild>
    </Symbol>
    <Payout>
        <Symbols>Fighter, Fighter, Fighter</Symbols>
        <Multiplier>5</Multiplier>
    </Payout>
</EawAdvancedGamba>
```

## Interface: EawAdvancedGuiComponents.xml

The root element is `<EawAdvancedGuiComponents>`. The entries have the format and the tags of `CommandBarComponents.xml`.
A part that a mod's file leaves out is drawn in plain colors or not at all.

@components

## Tags the original game ignores

The original game's files contain these tags, but the original does not use them. EAW Advanced does:

@revived

## Starting a mod

```
eaw --game=foc --eaw-data=<EaW>/Data --foc-data=<FoC>/Data --mod=<folder of the mod>
```

| Argument | Meaning |
|---|---|
| `--game=eaw`, `--game=foc` | game the mod is made for, default `eaw` |
| `--eaw-data=<path>`, `--foc-data=<path>` | the `Data` folders of the original games; both are needed for `foc` |
| `--mod=<path>` or `MODPATH=<path>` | folder of the mod, the one that contains `Data`. May be repeated: later mods win, so a submod comes last |
| `--steammod=<id>` or `STEAMMOD=<id>` | a mod of the Steam Workshop |
| `--patches` | also load archives that `megafiles.xml` does not list |
| `--language=<name>` | uses `MasterTextFile_<name>.dat`, default English |
| `--no-intro` | start without the intro movies |
| `--map=<name>` | start directly in a battle on this map |
| `--player=Faction:Team[:bot[:Difficulty]]` | a player of that battle, may be repeated |
| `--spawn=Type:Count` | own units at the start, may be repeated |
| `--sandbox[=<type>]` | a battle without fog against a passive player, with a unit of the type |
| `--debug-death[=<type>]` | shows the death of a unit |
| `--debug-particles[=<filter>]` | shows particle systems whose name contains the filter |
| `--launcher` | opens the launcher, also without any argument |

To check a mod:

| Argument | Meaning |
|---|---|
| `--diag-xml` | reports unknown tags, files that cannot be read and duplicate names |
| `--resolve=<path>` | tells which file wins, for example `--resolve=Data/XML/GameConstants.xml` |
| `--show-object=<name>` | shows an object with its inherited values |
| `--diag-hardpoints=<type>` | checks bones and fire angles of a unit's weapons |
| `--diag-maps` | checks the maps |
| `--export-builtin=<folder>` | writes the built-in files |
