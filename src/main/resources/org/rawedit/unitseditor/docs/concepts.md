# How it works: Hardpoints

A hardpoint is one part of a ship, station or building that can be aimed at and destroyed: a weapon, a shield generator,
an engine or a hangar.

* The unit lists the names of its hardpoints, separated by commas, in its tag `HardPoints`. Every hardpoint is an object
  `<HardPoint Name="...">` of its own, in a file that `HardPointDataFiles.xml` lists.
* `Type` decides what it does, and what the unit loses with it.
* `Health` is its health. In space the health of the unit is made of its hardpoints that are both `Is_Targetable` and
  `Is_Destroyable`.
* It sits at `Attachment_Bone` of the unit's model. `Model_To_Attach` puts a model of its own there. `Collision_Mesh` is
  the part of the model that is hit.
* A weapon fires the projectile named in `Fire_Projectile_Type` from `Fire_Bone_A` (and `Fire_Bone_B`). If the model has
  no bone of that name, the weapon never fires.
* A volley has `Fire_Pulse_Count` shots, `Fire_Pulse_Delay_Seconds` apart. Then the weapon recharges between
  `Fire_Min_Recharge_Seconds` and `Fire_Max_Recharge_Seconds`.
* `Fire_Range_Distance` is the range, `Fire_Cone_Width` and `Fire_Cone_Height` are the angles in which it can fire.

# How it works: Weapons and damage

* The damage of a shot is `Projectile_Damage` of the projectile. A hardpoint can set its own `Projectile_Damage`, which
  then counts instead.
* It is multiplied by the factor in `Damage_To_Armor_Mod` (GameConstants.xml) for the pair of the `Damage_Type` and the
  target's `Armor_Type`. A pair that is not listed has the factor 1.
* While shields are up they take the damage, with `Shield_Armor_Type` in place of `Armor_Type`. A projectile with
  `Projectile_Does_Shield_Damage` No passes through them, one with `Projectile_Does_Hitpoint_Damage` No (ion weapons)
  does not hurt the hull.
* Damage per second of a hardpoint: `Fire_Pulse_Count` × damage ÷ (time of the volley + average recharge).
* Fighters, infantry and most vehicles have no weapon hardpoints. They fire by themselves: `Projectile_Types` names the
  projectile, `Projectile_Fire_Pulse_Count`, `Projectile_Fire_Pulse_Delay_Seconds` and `Projectile_Fire_Recharge_Seconds`
  set the volley, and the behaviour `WEAPON` must be in `SpaceBehavior` or `LandBehavior`. A `Projectile_Damage` above 0
  in the unit replaces the one of the projectile. With several projectiles each shot is one of them.
* A `Damage_Type` in a hardpoint or unit replaces the one of the projectile.
* To make a unit stronger, change the hardpoint (`Projectile_Damage`, recharge) or the projectile. A projectile and a
  hardpoint can be used by several units, which then all change.

# How it works: Shields and health

* Shields need the behaviour `SHIELDED` in `Behavior` or `SpaceBehavior`. `Shield_Points` is their strength,
  `Shield_Refresh_Rate` what they regain.
* `Tactical_Health` is the health of a unit in battle. For a ship with hardpoints that count, the health of the
  hardpoints matters.

# How it works: Variants and inheritance

* An object with `Variant_Of_Existing_Type` takes every tag it does not have itself from the named object.
* Only write the tags that differ. To change something for all variants, change the original.

# How it works: Squadrons and companies

* Fighters are built as a squadron: an object with `Squadron_Units`, the list of ships, and `Squadron_Offsets`, their
  places in the formation. Infantry and vehicles are built as a company with `Company_Units`.
* Costs, build time and texts are those of the squadron or company, health and weapons those of the single units.
* A carrier launches squadrons with the behaviour `SPAWN_SQUADRON`: `Starting_Spawned_Units_Tech_0` at the start,
  `Reserve_Spawned_Units_Tech_0` as reserve, `Spawned_Squadron_Delay_Seconds` between two launches.

# How it works: Buildable units

* In galactic conquest `Build_Cost_Credits`, `Build_Time_Seconds`, `Tech_Level`, `Affiliation`, `Required_Planets` and
  `Required_Special_Structures` decide who can build a unit, where, and for how much.
* The button shows `Icon_Name`, a picture in the atlas MT_CommandBar, and the texts `Text_ID` and `Encyclopedia_Text`.

# How it works: Texts and translations

* Tags such as `Text_ID` hold a key, for example TEXT_UNIT_ISD. The words are in MasterTextFile_ENGLISH.DAT and the files
  of the other languages.
* Add a new key to every language the mod supports.

# How it works: Files, load order and the index files

* A file of the mod replaces the file of the game with the same path completely. A loose file wins over an archive (.meg).
* The game only reads XML files that an index file lists: `GameObjectFiles.xml`, `HardPointDataFiles.xml`,
  `SFXEventFiles.xml` and others. A new file must be added there.
* `megafiles.xml` lists the archives.

# How it works: Abilities

* The buttons a player can press are `Unit_Ability` entries in `Unit_Abilities_Data`. The kind is their `Type`.
* `Abilities` holds the effects, each an element of its own kind with a Name. A button uses the effect named in its
  `GUI_Activated_Ability_Name`.
