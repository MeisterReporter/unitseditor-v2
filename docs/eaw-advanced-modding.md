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

| File | Content |
| --- | --- |
| `XML/EawAdvancedGuiComponents.xml` | Components of the EAW Advanced interface, root &lt;EawAdvancedGuiComponents>, entries as in CommandBarComponents.xml. A mod's file replaces the built-in one as a whole, so it must list every component. |
| `XML/EawAdvancedGamba.xml` | Rules of the slot machine, root &lt;EawAdvancedGamba>. Replaces the built-in file as a whole. |
| `Resources/GuiDialog/EawAdvancedDialogs.rc` | Dialog script with the window IDD_EAWA_GAMBA. Its controls are IDC_EAWA_GAMBA_TITLE, _CLOSE, _MACHINE, _RESERVE_TEXT, _RESERVE, _STAKE_TEXT, _STAKE, _CLEAR, _CREDITS_LESS, _CREDITS, _CREDITS_MORE, _OWNED and _RESULT. |
| `Resources/GuiDialog/EawAdvancedResource.h` | Numbers of the dialog's control names. |
| `Art/Models/i_eaw_advanced_gift.alo` | Window model of the gift dialog. Bones named like the components place them. |
| `Art/Models/i_eawa_slot_machine.alo` | Model of the slot machine. |
| `Art/Textures/i_eawa_slot_machine.tga` | Texture of the slot machine. |
| `Art/Textures/i_button_eawa_gamba.tga` | Button of the slot machine, 36 x 25 pixels. |
| `Art/Textures/i_button_eawa_gamba_over.tga` | The same button under the mouse. |
| `Art/Textures/i_button_eawa_gamba_press.tga` | The same button while pressed. |
| `Art/Textures/i_button_eawa_gamba_disabled.tga` | The same button when disabled. |
| `Art/Textures/i_eawa_gamba_icons.tga` | Icons of the slot machine, 8 x 2 cells. |
| `Art/Shaders/EawAdvancedWreckGlow.fx` | Effect that makes the inside of a broken wreck glow. Parameters: BaseTexture, NormalTexture, Color, CoolColor, Cooling, Relief, Flicker, DriftScale, DriftSpeed. |

`XML/GUIDialogs.xml` may contain entries named `IDD_EAWA_GAMBA` and `IDC_EAWA_GAMBA_*` for the look of the slot machine's
window. A bone `b_eawa_gamba` in the model of the command bar places the button of the slot machine.

### Texts

The texts with keys `EAWA_...` are built in and cannot be replaced. Where a file names a text, a mod can use a key of its
own master text file. In the dialog script the key must start with `TEXT_`.

## Tags in GameConstants.xml

`Emissive_Light_*` belongs to the option "Emissive lights", `Direct_Control_*` to "Direct control of ships and fighters".
A mod with its own match list needs both `Lobby_Server_*` tags.

| Tag | Type | Default | Range | Unit | Meaning |
| --- | --- | --- | --- | --- | --- |
| `Emissive_Light_Scale` | float | 1 |  | factor | Factor on the power of all emissive lights: what glows lights the hulls around it. Belongs to the option "Emissive lights". |
| `Emissive_Light_Glow_Scale` | float | 2 | 0 to 100 | factor | Brightness of the light from a model's glowing meshes and Emissive colours. |
| `Emissive_Light_Particle_Scale` | float | 1 | 0 to 100 | factor | Brightness of the light from additive particles. |
| `Emissive_Light_Bolt_Scale` | float | 12 | 0 to 200 | factor | Brightness of the light from weapon bolts. |
| `Emissive_Light_Explosion_Scale` | float | 4 | 0 to 100 | factor | Brightness of the light from the particles of explosions and impacts. |
| `Emissive_Light_Max_Lights` | integer | 768 | 0 to 1024 | lights | Most emissive lights per frame; those that light the most are kept. |
| `Emissive_Light_Max_Per_Tile` | integer | 128 | 1 to 256 | lights | Most lights per 32-pixel tile of the screen. |
| `Emissive_Light_Max_Radius` | float | 2500 | 1 to 1000000 | world units | Largest radius of an emissive light. |
| `Emissive_Light_Threshold` | float | 0.01 | 0.00001 to 1 | brightness | The brightness at which a light ends; smaller values make lights reach further. |
| `Emissive_Light_Cell_Size` | float | 60 | 1 to 10000 | world units | Smallest cell in which particles and far glows are gathered into one light. |
| `Emissive_Light_Cell_Share` | float | 0.04 | 0 to 1 | fraction | Growth of the cells with the distance to the camera. |
| `Emissive_Light_Glow_Cluster` | float | 50 | 1 to 10000 | model units | Size of the cubes in which the glowing triangles of a model are gathered when it loads. |
| `Emissive_Light_Glow_Split_Angle` | float | 20 | 1 to 180 | degrees | Triangles of a cluster share a light shape only within this angle. |
| `Emissive_Light_Area_Distance` | float | 4000 | 0 to 1000000 | world units | Within this distance glows and bolts are lights with a shape, beyond it points. |
| `Emissive_Light_Shadowed_Lights` | integer | 2 | 0 to 2 | lights | How many of the strongest lights of a pixel cast shadows. |
| `Emissive_Light_Shadow_Rays` | integer | 1 | 1 to 4 | rays | Shadow rays per light and pixel. |
| `Emissive_Light_Shadow_Softness` | float | 1 | 0 to 1 | fraction | 0 gives hard shadows, 1 soft ones over the whole shape of the light. |
| `Emissive_Light_Shadow_History` | float | 0.9 | 0 to 0.99 | fraction | Weight of the previous frames in the averaged shadows. |
| `Emissive_Light_Contact_Length` | float | 30 | 0 to 1000 | world units | Length of the contact shadows without ray tracing. |
| `Emissive_Light_Occupancy_Cells` | integer | 48 | 8 to 128 | cells | Cells along the longest side of a model for shadows without ray tracing. Read when a model loads. |
| `Emissive_Light_Trace_Scale` | float | 0.5 | 0.25 to 1 | factor | Resolution of the shadow rays relative to the picture. |
| `Emissive_Light_Albedo_Min` | float | 0.1 | 0 to 1 | fraction | Lowest surface brightness used for emissive light. |
| `Emissive_Light_Albedo_Max` | float | 1 | 0 to 4 | fraction | Highest surface brightness used for emissive light. |
| `Emissive_Light_Soft_Limit` | float | 1 | 0.01 to 100 | brightness | From this brightness on, more light adds less and less, up to twice the value. |
| `Emissive_Light_Bounce_Scale` | float | 0.5 | 0 to 1.5 | factor | Strength of the light bounced in cavities; 0 switches it off. |
| `Emissive_Light_Bounce_Range` | float | 120 | 0 to 10000 | world units | How far cavities are looked for. |
| `Emissive_Light_Bounce_Max` | float | 1.5 | 1 to 10 | factor | Most by which bounced light raises a pixel. |
| `Direct_Control_Reverse_Speed_Fraction` | float | 0.3 |  | fraction | A directly controlled ship reverses at most at this fraction of its top speed. |
| `Direct_Control_Coast_Deceleration_Fraction` | float | 0.25 |  | fraction | Fraction of its deceleration with which a directly controlled unit slows down when neither forward nor back is pressed. |
| `Direct_Control_Dive_Angle` | float | 12 |  | degrees | How far a directly controlled ship pitches when it climbs or dives. |
| `Direct_Control_Height_Range` | float | 1500 |  | world units | How far a directly controlled ship may climb and dive from the height it was taken at. |
| `Direct_Control_Fine_Aim_Factor` | float | 0.25 |  | factor | Speed of the crosshair while a directly controlled ship aims finely (right mouse button). |
| `Direct_Control_Fighter_Aim_Degrees_Per_Pixel` | float | 0.06 |  | degrees per pixel | How far the aim of a directly controlled fighter turns per pixel of the mouse. |
| `Direct_Control_Fighter_Dead_Zone_Max_Angle` | float | 30 |  | degrees | Largest dead zone around the nose of a directly controlled fighter; a narrower fire cone of its weapons makes it smaller. |
| `Direct_Control_Fighter_Dead_Zone_Turn_Share` | float | 0.1 |  | fraction | Share of its turn rate a fighter uses inside its dead zone. |
| `Direct_Control_Fighter_Turn_Response_Angle` | float | 20 |  | degrees | Beyond the dead zone the turn grows to the full rate over this angle. |
| `Direct_Control_Automatic_Weapon_Restrictions` | list of categories | Corvette, Frigate, Capital |  |  | A weapon whose Fire_Category_Restrictions name all of these categories keeps firing on its own while its unit is under direct control. |
| `Lobby_Server_Url` | text | (the server of the build) |  | host[:port] | Server of the internet match list, for a mod with its own list. The port is 7779 when missing, an IPv6 address stands in brackets, the prefix eaw-lobby:// is optional. Needs Lobby_Server_Public_Key. |
| `Lobby_Server_Public_Key` | text | (none) |  | 64 hex digits | Public key the server of Lobby_Server_Url must prove. Without it that server is refused. |

`Direct_Control_Climb_Speed_Fraction` and `Direct_Control_Throttle_Seconds` of earlier versions are not read any more.

## Tags of game objects

| Tag | Type | Default | Range | Unit | Meaning |
| --- | --- | --- | --- | --- | --- |
| `Has_Own_Build_Queue` | bool | No |  |  | A structure of this type builds its unit orders in a queue of its own, alongside the queue the player's other structures share. |
| `Has_Own_Upgrade_Queue` | bool | No |  |  | A structure of this type builds its upgrades in a queue of its own, alongside the shared queue. |
| `Light_Source_Name` | name of a light source | (none) |  |  | The &lt;LightSource> of LightSources.xml the object carries while it lives. The object also needs the behaviour LIGHT_SOURCE. Drawn with the option "Dynamic lights". |
| `Light_Source_Bone` | name of a bone | (the origin) |  |  | Bone of the model on which the light of Light_Source_Name stands. |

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

| Tag | Type | Default | Range | Unit | Meaning |
| --- | --- | --- | --- | --- | --- |
| `Fragment_Count` | integer | 16 | from 1 | pieces | Number of pieces the wreck breaks into. |
| `Fragment_Min_Size` | float | 60 | from 0 | world units | Smallest distance between the centres of two pieces. |
| `Fragment_Max_Size` | float | 400 | from 0 | world units | Largest piece. |
| `Breakup_Initial_Delay_Min` | float | 0.2 | from 0 | seconds | Shortest time from the death to the first breakup. |
| `Breakup_Initial_Delay_Max` | float | 0.6 | from 0 | seconds | Longest time from the death to the first breakup. |
| `Breakup_Interval_Min` | float | 0.4 | from 0 | seconds | Shortest time between two breakups. |
| `Breakup_Interval_Max` | float | 1.5 | from 0 | seconds | Longest time between two breakups. |
| `Breakup_Time_Scale_At_Rest` | float | 1.5 | from 0 | factor | Time scale of the breakup for a unit that died standing still. |
| `Breakup_Time_Scale_At_Max_Speed` | float | 0.5 | from 0 | factor | Time scale of the breakup for a unit that died at its top speed. |
| `Fragments_Per_Breakup_Min` | integer | 1 | from 1 | pieces | Fewest pieces that come off per breakup. |
| `Fragments_Per_Breakup_Max` | integer | 3 | from 1 | pieces | Most pieces that come off per breakup. |
| `Breakup_Force_Points_Min` | integer | 1 | from 0 |  | Fewest places per breakup from which pieces are pushed away. |
| `Breakup_Force_Points_Max` | integer | 3 | from 0 |  | Most places per breakup from which pieces are pushed away. |
| `Breakup_Radius_Min` | float | 1 | from 0 | mean piece sizes | Smallest radius of such a push. |
| `Breakup_Radius_Max` | float | 2 | from 0 | mean piece sizes | Largest radius of such a push. |
| `Breakup_Force_Min` | float | 20 | from 0 | world units per second | Weakest push for a piece of average mass. |
| `Breakup_Force_Max` | float | 60 | from 0 | world units per second | Strongest push for a piece of average mass. |
| `Fragment_Spin_Max` | float | 30 | from 0 | degrees per second | Fastest spin of a piece. |
| `Core_Spin_Max` | float | 3 | from 0 | degrees per second | Fastest spin of what is left of the hull. |
| `Velocity_Dampening` | float | 0.25 | from 0 | per second | How fast pieces slow down. |
| `Angular_Dampening` | float | 0.1 | from 0 | per second | How fast the spin slows down. |
| `Planet_Attraction` | float | 4 | from 0 | world units per second squared | Pull towards the planet in the background; 0 for none. |
| `Fragment_Lifetime_Min` | float | 8 | from 0 | seconds | Shortest life of a piece. |
| `Fragment_Lifetime_Max` | float | 20 | from 0 | seconds | Longest life of a piece. |
| `Fragment_Fade_Time` | float | 2 | from 0 | seconds | Time in which a piece fades out. |
| `Fragment_Collision` | bool | Yes |  |  | Whether the pieces of a wreck collide with each other. |
| `Fragment_Restitution` | float | 0.35 | 0 to 1 | fraction | How much pieces bounce off each other. |
| `Fragment_Friction` | float | 0.25 | from 0 |  | Friction between pieces. |
| `Breakup_Particles` | list of names | Medium_Explosion_Space, Small_Explosion_Space |  |  | Particle objects or .alo files shown when pieces come off. |
| `Loop_Particles` | list of names | Space_Debris_Fire_Large, Smoke_Medium_Space |  |  | Particle objects or .alo files that burn on pieces. |
| `Loop_Particle_Max_Fragments` | integer | 6 | from 0 | pieces | Most pieces with a burning particle. |
| `Breakup_SFXEvent` | SFX event name | Unit_Hardpoint_Turbo_Laser_Death |  |  | Sound of a breakup. |
| `Loop_SFXEvent` | SFX event name | (none) |  |  | Looping sound of pieces. |
| `Loop_SFX_Max_Fragments` | integer | 2 | from 0 | pieces | Most pieces with a looping sound. |
| `Ambient_SFXEvent` | SFX event name | (none) |  |  | Sound of the whole wreck. |
| `Interior_Material` | shader element | (built in) |  |  | Material of the cut surfaces: the first child element is the shader, its children are the parameters. |
| `Interior_Glow_Material` | shader element | (EawAdvancedWreckGlow) |  |  | Additive glow over the cut surfaces, written like Interior_Material. |
| `Interior_UV_Scale` | float | 0.01 | above 0 | UV per world unit | Texture scale of the cut surfaces. |
| `Interior_Glow_Duration` | float | 6 | from 0 | seconds | How long the cut surfaces glow. |

`Interior_Material` and `Interior_Glow_Material` hold one element with the name of a shader, which holds its parameters.
The built-in shader `EawAdvancedWreckGlow` has the textures `BaseTexture` and `NormalTexture` and these parameters:
`Color` (2, 2, 2), `CoolColor` (1, 0.3, 0.1), `Cooling` (1.5), `Relief` (0.35), `Flicker` (0.3), `DriftScale` (0.17) and
`DriftSpeed` (0.015).

## Slot machine: EawAdvancedGamba.xml

The rules of the option "Gamba Gamba". The root element is `<EawAdvancedGamba>`.

| Tag | Type | Default | Range | Unit | Meaning |
| --- | --- | --- | --- | --- | --- |
| `Reels` | integer | 3 | 1 to 5 |  | Number of reels. |
| `Rows` | integer | 3 | 1 to 5 |  | Visible rows per reel. |
| `Paylines` | list of integers | the centre row |  |  | Rows that pay; 0 is the top row. |
| `Credits_Step` | integer | 100 |  | credits | Step of the buttons Less and More. |
| `Credits_Step_Large` | integer | 1000 |  | credits | Step with the Shift key, at least Credits_Step. |
| `Credits_Minimum` | integer | 0 |  | credits | Smallest stake. The built-in file sets 100. 0 credits are always allowed when units are staked. |
| `Credits_Maximum` | integer | 50000 |  | credits | Largest stake. |
| `Maximum_Units` | integer | 20 |  | units | Most units one spin stakes. |
| `Big_Win_Multiplier` | float | 25 |  | factor | From this multiplier on a win counts as a big win. |
| `Spin_Seconds` | float | 1.2 |  | seconds | Time until the first reel stops. |
| `Reel_Stop_Seconds` | float | 0.35 |  | seconds | Time between two reels stopping. |
| `Reel_Symbols_Per_Second` | float | 14 |  | symbols per second | Top speed of the reels. |
| `Spin_SFX` | SFX event name | GUI_Dial_Switch_SFX |  |  | Sound of the start. |
| `Reel_Stop_SFX` | SFX event name | GUI_Unit_Scroll_SFX |  |  | Sound of a reel stopping. |
| `Stake_SFX` | SFX event name | GUI_Drop_Fleet |  |  | Sound of staking a unit. |
| `Win_SFX` | SFX event name | GUI_Credits |  |  | Sound of a win. |
| `Big_Win_SFX` | SFX event name | GUI_Death_Star_Activate |  |  | Sound of a big win. |
| `Loss_SFX` | SFX event name | GUI_Bad_Sound |  |  | Sound of a loss. |
| `Machine_Model` | name of a model | i_eawa_slot_machine.alo |  |  | Model of the machine. |
| `Dialog` | name of a dialog | IDD_EAWA_GAMBA |  |  | Dialog of EawAdvancedDialogs.rc used as the window. |
| `Symbol` | element |  | up to 32 |  | A symbol of the reels: &lt;Symbol Name="…"> with Texture, Text, Weights and Wild. |
| `Texture` | list of names |  |  |  | Child of Symbol: textures to try, the first that exists is drawn. |
| `Text` | text | the name |  |  | Child of Symbol: display name, a text ID. |
| `Weights` | list of integers | 1 | from 0 |  | Child of Symbol: weight per reel. One value counts for every reel; 0 never shows the symbol. |
| `Wild` | bool | No |  |  | Child of Symbol: stands in for every symbol a payout names. |
| `Payout` | element |  |  |  | A line of the pay table with Symbols and Multiplier. |
| `Symbols` | list of names |  |  |  | Child of Payout: one symbol name per reel, or Any. |
| `Multiplier` | float | 0 | from 0 | factor | Child of Payout: what the line pays, as a multiple of the stake. |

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

| Component | Meaning |
| --- | --- |
| `i_eaw_advanced_gift` | Window of the gift dialog: a Shell with the model i_eaw_advanced_gift.alo. |
| `gift_title` | Title of the gift dialog. |
| `gift_unit_00` … `gift_unit_17` | Slots of the offered units; more bones in the model give more rows. |
| `gift_more` | Line "N more offers waiting". |
| `gift_accept` | Button that accepts the gift. |
| `gift_decline` | Button that declines the gift. |
| `eawa_direct_reticle_aligned` | Direct control: reticle of a weapon that is aligned. Color tints it. |
| `eawa_direct_reticle_reloading` | Direct control: reticle of a weapon that reloads. |
| `eawa_direct_reticle_turning` | Direct control: reticle of a weapon that still turns. |
| `eawa_direct_target_frame` | Direct control: frame around the target. Size is corner length and line thickness. |
| `eawa_direct_hardpoint` | Direct control: marker of the aimed hard point. |
| `eawa_direct_crosshair` | Direct control: crosshair. An Icon_Texture_Name replaces the attack pointer. |
| `eawa_direct_reload_bars` | Direct control: reload bars. Size is width and height, Offset the gap and the distance from the bottom. |
| `eawa_direct_abilities` | Direct control: ability buttons. |
| `eawa_direct_status` | Direct control: silhouette and name of the unit. |
| `eawa_direct_status_intact` | Direct control: dot of an intact hard point. |
| `eawa_direct_status_destroyed` | Direct control: dot of a destroyed hard point. |
| `eawa_direct_shield` | Direct control: shield ring. |
| `eawa_direct_telegraph` | Direct control: speed telegraph of a ship. |
| `eawa_direct_fighter_bars` | Direct control: arcs of a fighter's health and shield. Size is radius and thickness, Offset the gap and the span in degrees. |
| `eawa_direct_fighter_speed` | Direct control: speed cells of a fighter. |
| `eawa_direct_lead` | Direct control: lead indicator. |
| `eawa_direct_hit_shield` | Direct control: flash of a hit on shields. |
| `eawa_direct_hit_hull` | Direct control: flash of a hit on the hull. |
| `eawa_direct_auto_target` | Direct control: frame of the target the automatic weapons fire at. |
| `eawa_direct_help` | Direct control: help button. |
| `b_eawa_gamba` | Button of the slot machine in the command bar, placed by the bone of the same name in the shell. |
| `eawa_gamba_tile` | Look of the unit tiles in the slot machine's window. |
| `eawa_menu_gift` | Button "gift" of a unit's context menu. |
| `eawa_menu_gift_selection` | Button "gift the selection" of the context menu. |
| `eawa_menu_destroy` | Button "destroy" of the context menu. |
| `eawa_menu_take_control` | Button "take control" of the context menu. |
| `eawa_menu_teammate` | Button of a teammate in the context menu. |

## Tags the original game ignores

The original game's files contain these tags, but the original does not use them. EAW Advanced does:

| Tag | Meaning |
| --- | --- |
| `Bottom_Color` | In a GUIDialogs.xml &lt;Fonts> entry it gives the R,G,B,A (0-255) colour at the bottom of the text; with Top_Color it forms a vertical gradient, which EAW Advanced draws as vertex colours. |
| `Character_Padding` | In a GUIDialogs.xml font entry it is extra spacing added per character (0 in all stock entries); EAW Advanced applies it in its font layout. |
| `Countdowns_Font_Name` | The data intend it as the font face of on-screen countdowns (stock `EmpireAtWar-Medium`); EAW Advanced uses it with `Countdowns_Font_Size`. |
| `Countdowns_Font_Size` | The data intend it as the point size of on-screen countdowns (stock 12); EAW Advanced uses it. |
| `Disabled_Darken` | It occurs only on FoC's pause and fast-forward buttons and appears to be a misspelling of `Disable_Darken`; EAW Advanced accepts it as the same flag. |
| `Emboss` | In a GUIDialogs.xml font entry Yes asks for embossed text; EAW Advanced draws the text once more offset one pixel down and right (an approximation). |
| `Fire_Bone_C` | It only knows Fire_Bone_A and Fire_Bone_B, which a comment in its data confirms. EAW Advanced uses it as a third muzzle bone. |
| `Fire_Bone_D` | , see Fire_Bone_C. EAW Advanced uses it as a fourth muzzle bone. |
| `GUI_Offset` | EAW Advanced uses it as the offset (x y z, world units) from the object's origin of the anchor of its overhead health and shield bars (client Overlays); this is its own interpretation. |
| `Is_Bomber` | EAW Advanced uses it as a targeting preference: a squadron of bombers prefers non-fighter targets (Is_Escort the opposite). This is its own behaviour. |
| `Outline` | In a GUIDialogs.xml font entry Yes asks for outlined text; EAW Advanced draws the text four times one pixel around in a dark colour. |
| `Override_Acceleration` | There only the spelling without an underscore, `OverrideAcceleration`, sets the acceleration of a ship, and a ship with this tag alone gets the default 1.0. EAW Advanced reads both, as its own behaviour: a value above 0 here wins over `OverrideAcceleration`, same unit (world units per simulation step²) and, for ships, the same scaling. `Max_Thrust` ÷ `Mass` only counts for fighters without either tag. For a mod that runs in both, write `OverrideAcceleration`. |
| `Override_Deceleration` | There only the spelling without an underscore, `OverrideDeceleration`, sets the braking of a ship, and a ship with this tag alone gets the default 1.0. EAW Advanced reads both, as its own behaviour: a value above 0 here wins over `OverrideDeceleration`, same unit (world units per simulation step²) and, for ships, the same scaling. For a mod that runs in both, write `OverrideDeceleration`. |
| `SFXEvent_Enemy_Health_Critical_Warning` | It knows `SFXEvent_Enemy_Damaged_Health_Critical_Warning`. EAW Advanced plays it when an enemy unit (another team's) falls to a quarter of its health and that other tag is missing; this is its own behaviour. |
| `SFXEvent_Enemy_Health_Low_Warning` | It knows `SFXEvent_Enemy_Damaged_Health_Low_Warning`. EAW Advanced plays it when an enemy unit (another team's) falls to half of its health and that other tag is missing; this is its own behaviour. |
| `Stretch_Factor` | In a GUIDialogs.xml font entry it is a horizontal stretch of the glyphs (0.2..1.5, mostly 1); EAW Advanced multiplies the text's horizontal scale by it. |
| `Tactical_Sell_Credits` | It knows `Tactical_Sell_Percentage`. EAW Advanced uses it as the credits returned when a structure is sold; only without it does `Tactical_Sell_Percentage` of the paid price count, and without both the whole price is returned. This is its own behaviour. |
| `TextID` | In the &lt;Tooltips> section of GUIDialogs.xml it gives a control (e.g. IDC_COMBAT_EFF_TIP) its tooltip text key; EAW Advanced reads it as the control's tooltip. |
| `Top_Color` | In a GUIDialogs.xml font entry it gives the R,G,B,A (0-255) colour at the top of the text, forming a vertical gradient with Bottom_Color; EaW's file closes it with &lt;/Bottom_Color> 35 times. |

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
