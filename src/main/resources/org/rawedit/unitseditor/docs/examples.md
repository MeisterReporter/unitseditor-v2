# Examples: Space Unit

A space unit is one element in a file that `XML/GameObjectFiles.xml` lists. The name of the element is free, the game's
own files use `<SpaceUnit>`, `<Squadron>`, `<GroundVehicle>` and so on. The attribute `Name` is the name other files use.

* `HardPoints` is a **comma-separated list** of names from the hard point files. The hard points are not child elements.
* `Behavior` and `SpaceBehavior` are comma-separated lists. A unit has shields only with the behavior `SHIELDED`, and
  energy only with `POWERED`.
* `CategoryMask` is a list separated by `|`.
* `Max_Speed` is in world units per frame. A frame is 1/30 second.
* `Death_Clone` is a pair: the damage type that killed the unit, and the object that replaces it. The entry for
  `Damage_Normal` is used for every other damage type.

```xml
<SpaceUnit Name="My_Frigate">
    <Text_ID>TEXT_UNIT_MY_FRIGATE</Text_ID>
    <Space_Model_Name>MY_FRIGATE.ALO</Space_Model_Name>
    <Icon_Name>i_button_my_frigate.tga</Icon_Name>
    <Scale_Factor>0.7</Scale_Factor>
    <Affiliation>Rebel</Affiliation>
    <CategoryMask>Frigate | AntiCorvette</CategoryMask>
    <Ship_Class>frigate</Ship_Class>

    <Tactical_Health>3600</Tactical_Health>
    <Armor_Type>Armor_Nebulon_B</Armor_Type>
    <Shield_Points>700</Shield_Points>
    <Shield_Refresh_Rate>50</Shield_Refresh_Rate>
    <Shield_Armor_Type>Shield_Frigate</Shield_Armor_Type>
    <Energy_Capacity>3000</Energy_Capacity>
    <Energy_Refresh_Rate>500</Energy_Refresh_Rate>

    <Max_Speed>2.2</Max_Speed>
    <Max_Rate_Of_Turn>0.7</Max_Rate_Of_Turn>
    <Max_Rate_Of_Roll>0.2</Max_Rate_Of_Roll>
    <Bank_Turn_Angle>5</Bank_Turn_Angle>
    <OverrideAcceleration>0.04</OverrideAcceleration>
    <OverrideDeceleration>0.04</OverrideDeceleration>
    <MovementClass>Space</MovementClass>
    <Space_Layer>Frigate</Space_Layer>
    <Hyperspace>Yes</Hyperspace>
    <Hyperspace_Speed>1.5</Hyperspace_Speed>

    <Behavior>DUMMY_STARSHIP, SELECTABLE, POWERED, SHIELDED</Behavior>
    <SpaceBehavior>ABILITY_COUNTDOWN, SIMPLE_SPACE_LOCOMOTOR, TARGETING, REVEAL, HIDE_WHEN_FOGGED, UNIT_AI, ASTEROID_FIELD_DAMAGE, DAMAGE_TRACKING, ION_STUN_EFFECT, NEBULA</SpaceBehavior>
    <HardPoints>HP_My_Frigate_Weapon_FL, HP_My_Frigate_Torpedo, HP_My_Frigate_Shields, HP_My_Frigate_Engines</HardPoints>
    <Space_FOW_Reveal_Range>1200.0</Space_FOW_Reveal_Range>
    <Targeting_Max_Attack_Distance>1000.0</Targeting_Max_Attack_Distance>

    <Build_Cost_Credits>2200</Build_Cost_Credits>
    <Build_Time_Seconds>30</Build_Time_Seconds>
    <Build_Tab_Space_Units>Yes</Build_Tab_Space_Units>
    <Tech_Level>0</Tech_Level>
    <Required_Star_Base_Level>2</Required_Star_Base_Level>
    <AI_Combat_Power>2200</AI_Combat_Power>

    <Death_Explosions>Large_Explosion_Space</Death_Explosions>
    <Death_Clone>Damage_Normal, My_Frigate_Death_Clone</Death_Clone>
    <Victory_Relevant>Yes</Victory_Relevant>
</SpaceUnit>
```

## Variant of an existing unit

A variant takes everything from another type and only lists what is different.

```xml
<SpaceUnit Name="My_Fast_Frigate">
    <Variant_Of_Existing_Type>My_Frigate</Variant_Of_Existing_Type>
    <Max_Speed>3.0</Max_Speed>
    <Shield_Points>400</Shield_Points>
</SpaceUnit>
```

---

# Examples: Hard Points

Hard points are `<HardPoint>` elements in a file that `XML/HardPointDataFiles.xml` lists. The bones and the collision
mesh belong to the model of the unit, or to `Model_To_Attach`. The health of the hard points makes up the hull of the
ship in a space battle.

## 1. Shield generator

```xml
<HardPoint Name="HP_My_Frigate_Shields">
    <Type>HARD_POINT_SHIELD_GENERATOR</Type>
    <Is_Targetable>Yes</Is_Targetable>
    <Is_Destroyable>Yes</Is_Destroyable>
    <Tooltip_Text>TEXT_SHIELD_GENERATOR_HARDPOINT</Tooltip_Text>
    <Health>375.0</Health>
    <Model_To_Attach>MY_FRIGATE_HP_SHIELD.ALO</Model_To_Attach>
    <Attachment_Bone>HP_M-C_BONE</Attachment_Bone>
    <Collision_Mesh>HP_M-C_COLL</Collision_Mesh>
    <Damage_Decal>HP_M-C_BLAST</Damage_Decal>
    <Damage_Particles>HP_M-C_EMITDAMAGE</Damage_Particles>
    <Death_Explosion_Particles>Large_Explosion_Space</Death_Explosion_Particles>
    <Death_Explosion_SFXEvent>Unit_Hardpoint_Shields_Death</Death_Explosion_SFXEvent>
</HardPoint>
```

## 2. Engine

The ship becomes slower when an engine is destroyed.

```xml
<HardPoint Name="HP_My_Frigate_Engines">
    <Type>HARD_POINT_ENGINE</Type>
    <Is_Targetable>Yes</Is_Targetable>
    <Is_Destroyable>Yes</Is_Destroyable>
    <Tooltip_Text>TEXT_ENGINE_HARDPOINT</Tooltip_Text>
    <Health>260.0</Health>
    <Attachment_Bone>HP_E_BONE</Attachment_Bone>
    <Collision_Mesh>HP_E_COLL</Collision_Mesh>
    <Damage_Particles>HP_E_EMITDAMAGE</Damage_Particles>
    <Engine_Particles>HP_E_MAINENGINES</Engine_Particles>
    <Death_Explosion_Particles>Large_Explosion_Space</Death_Explosion_Particles>
    <Death_Explosion_SFXEvent>Unit_Hardpoint_Engines_Death</Death_Explosion_SFXEvent>
</HardPoint>
```

## 3. Turbolaser

* A volley has `Fire_Pulse_Count` shots, `Fire_Pulse_Delay_Seconds` apart. The next one follows after a random time
  between `Fire_Min_Recharge_Seconds` and `Fire_Max_Recharge_Seconds`.
* `Fire_Inaccuracy_Distance` is a pair of a category and a distance, one element for each category.
* `Damage_Type` of the hard point decides together with the `Armor_Type` of the target how much of the damage counts.
  The factors are the `Damage_To_Armor_Mod` entries in `GameConstants.xml`.

```xml
<HardPoint Name="HP_My_Frigate_Weapon_FL">
    <Type>HARD_POINT_WEAPON_LASER</Type>
    <Is_Targetable>Yes</Is_Targetable>
    <Is_Destroyable>Yes</Is_Destroyable>
    <Tooltip_Text>TEXT_WEAPON_TURBOLASER</Tooltip_Text>
    <Health>260.0</Health>
    <Damage_Type>Damage_Nebulon_B</Damage_Type>
    <Attachment_Bone>HP_F-L_BONE</Attachment_Bone>
    <Collision_Mesh>HP_F-L_COLL</Collision_Mesh>
    <Fire_Bone_A>FP_F-L_00</Fire_Bone_A>
    <Fire_Bone_B>FP_F-L_01</Fire_Bone_B>
    <Fire_Cone_Width>175.0</Fire_Cone_Width>
    <Fire_Cone_Height>160.0</Fire_Cone_Height>
    <Fire_Projectile_Type>Proj_Ship_Turbolaser_Red</Fire_Projectile_Type>
    <Fire_Min_Recharge_Seconds>3.0</Fire_Min_Recharge_Seconds>
    <Fire_Max_Recharge_Seconds>4.0</Fire_Max_Recharge_Seconds>
    <Fire_Pulse_Count>5</Fire_Pulse_Count>
    <Fire_Pulse_Delay_Seconds>0.2</Fire_Pulse_Delay_Seconds>
    <Fire_Range_Distance>1100.0</Fire_Range_Distance>
    <Fire_SFXEvent>Unit_Turbo_Fire</Fire_SFXEvent>
    <Fire_Inaccuracy_Distance>Fighter, 70.0</Fire_Inaccuracy_Distance>
    <Fire_Inaccuracy_Distance>Corvette, 1.0</Fire_Inaccuracy_Distance>
    <Fire_Inaccuracy_Distance>Capital, 70.0</Fire_Inaccuracy_Distance>
</HardPoint>
```

## 4. Turret

With `Is_Turret` the weapon turns towards its target. The bones belong to the model in `Model_To_Attach`.

```xml
<HardPoint Name="HP_My_Station_Turret">
    <Type>HARD_POINT_WEAPON_LASER</Type>
    <Is_Targetable>Yes</Is_Targetable>
    <Is_Destroyable>Yes</Is_Destroyable>
    <Health>900.0</Health>
    <Model_To_Attach>MY_STATION_TURRET.ALO</Model_To_Attach>
    <Attachment_Bone>HP03_GUN_BONE</Attachment_Bone>
    <Collision_Mesh>HP03_GUN_COL</Collision_Mesh>
    <Is_Turret>Yes</Is_Turret>
    <Turret_Bone_Name>B_Turret</Turret_Bone_Name>
    <Barrel_Bone_Name>B_Barrel</Barrel_Bone_Name>
    <Turret_Rotate_Speed>0.5</Turret_Rotate_Speed>
    <Turret_Rotate_Extent_Degrees>360.0</Turret_Rotate_Extent_Degrees>
    <Turret_Elevate_Extent_Degrees>30.0</Turret_Elevate_Extent_Degrees>
    <Fire_Bone_A>MUZZLEA_00</Fire_Bone_A>
    <Fire_Cone_Width>40.0</Fire_Cone_Width>
    <Fire_Cone_Height>3.0</Fire_Cone_Height>
    <Fire_Projectile_Type>Proj_Ship_Turbolaser_Green</Fire_Projectile_Type>
    <Fire_Min_Recharge_Seconds>3.0</Fire_Min_Recharge_Seconds>
    <Fire_Max_Recharge_Seconds>4.0</Fire_Max_Recharge_Seconds>
    <Fire_Pulse_Count>2</Fire_Pulse_Count>
    <Fire_Pulse_Delay_Seconds>0.3</Fire_Pulse_Delay_Seconds>
    <Fire_Range_Distance>2000.0</Fire_Range_Distance>
</HardPoint>
```

## 5. Torpedo launcher

`Fire_Category_Restrictions` is a comma-separated list of the categories the weapon may **not** fire at.

```xml
<HardPoint Name="HP_My_Frigate_Torpedo">
    <Type>HARD_POINT_WEAPON_TORPEDO</Type>
    <Is_Targetable>Yes</Is_Targetable>
    <Is_Destroyable>Yes</Is_Destroyable>
    <Tooltip_Text>TEXT_WEAPON_TORPEDOES</Tooltip_Text>
    <Health>160.0</Health>
    <Attachment_Bone>HP_B-C_BONE</Attachment_Bone>
    <Collision_Mesh>HP_B-C_COLL</Collision_Mesh>
    <Fire_Bone_A>FP_B-C_00</Fire_Bone_A>
    <Fire_Bone_B>FP_B-C_01</Fire_Bone_B>
    <Fire_Cone_Width>130.0</Fire_Cone_Width>
    <Fire_Cone_Height>130.0</Fire_Cone_Height>
    <Fire_Projectile_Type>Proj_Ship_Proton_Torpedo_Light</Fire_Projectile_Type>
    <Fire_Min_Recharge_Seconds>18.0</Fire_Min_Recharge_Seconds>
    <Fire_Max_Recharge_Seconds>18.0</Fire_Max_Recharge_Seconds>
    <Fire_Pulse_Count>2</Fire_Pulse_Count>
    <Fire_Pulse_Delay_Seconds>0.4</Fire_Pulse_Delay_Seconds>
    <Fire_Range_Distance>1400.0</Fire_Range_Distance>
    <Fire_SFXEvent>Unit_Torpedo_Fire</Fire_SFXEvent>
    <Fire_Category_Restrictions>Fighter, Bomber, Transport</Fire_Category_Restrictions>
</HardPoint>
```

## 6. Fighter bay

Squadrons start from here. Which ones is set at the unit, with `Starting_Spawned_Units_Tech_0` and
`Reserve_Spawned_Units_Tech_0` and so on, and the behavior `SPAWN_SQUADRON` in `SpaceBehavior`.

```xml
<HardPoint Name="HP_My_Carrier_Fighter_Bay">
    <Type>HARD_POINT_FIGHTER_BAY</Type>
    <Is_Targetable>Yes</Is_Targetable>
    <Is_Destroyable>Yes</Is_Destroyable>
    <Tooltip_Text>TEXT_FIGHTER_BAY_HARDPOINT</Tooltip_Text>
    <Health>250.0</Health>
    <Attachment_Bone>SPAWN_00</Attachment_Bone>
    <Collision_Mesh>SPAWN_00</Collision_Mesh>
    <Death_Explosion_Particles>Large_Explosion_Space</Death_Explosion_Particles>
    <Death_Explosion_SFXEvent>Unit_Hardpoint_Bay_Death</Death_Explosion_SFXEvent>
</HardPoint>
```

---

# Examples: Projectiles

A projectile is a game object with the behavior `PROJECTILE`. Its file must be in `XML/GameObjectFiles.xml`.

## 1. Turbolaser bolt

The bolt needs no model: `Projectile_Custom_Render` 2 draws a streak in the color of `Projectile_Laser_Color`.

```xml
<Projectile Name="Proj_My_Turbolaser_Green">
    <Text_ID>TEXT_NONE</Text_ID>
    <Projectile_Custom_Render>2</Projectile_Custom_Render>
    <Projectile_Width>5</Projectile_Width>
    <Projectile_Length>10</Projectile_Length>
    <Projectile_Texture_Slot>2,0</Projectile_Texture_Slot>
    <Projectile_Laser_Color>139,230,104,255</Projectile_Laser_Color>
    <Behavior>PROJECTILE, HIDE_WHEN_FOGGED</Behavior>
    <Projectile_Category>Laser</Projectile_Category>
    <Damage_Type>Damage_Turbolaser</Damage_Type>
    <Projectile_Damage>15.0</Projectile_Damage>
    <Max_Speed>25.0</Max_Speed>
    <Max_Rate_Of_Turn>0.0</Max_Rate_Of_Turn>
    <Projectile_Max_Flight_Distance>2200.0</Projectile_Max_Flight_Distance>
    <Projectile_Does_Shield_Damage>Yes</Projectile_Does_Shield_Damage>
    <Projectile_Does_Energy_Damage>No</Projectile_Does_Energy_Damage>
    <Projectile_Does_Hitpoint_Damage>Yes</Projectile_Does_Hitpoint_Damage>
    <Projectile_Energy_Per_Shot>20</Projectile_Energy_Per_Shot>
    <Projectile_Object_Detonation_Particle>Large_Damage_Space</Projectile_Object_Detonation_Particle>
    <Projectile_Absorbed_By_Shields_Particle>Projectile_Shield_Absorb_Large</Projectile_Absorbed_By_Shields_Particle>
    <Projectile_SFXEvent_Detonate>SFX_Small_Damage_Detonation</Projectile_SFXEvent_Detonate>
</Projectile>
```

## 2. Guided missile with area damage

* A `Max_Rate_Of_Turn` above 0 lets the missile follow its target.
* With `Projectile_Does_Shield_Damage` No it flies through shields and hits the hull.
* `Projectile_Blast_Area_Damage` works together with `Projectile_Blast_Area_Range`, the radius in world units.

```xml
<Projectile Name="Proj_My_Missile">
    <Text_ID>TEXT_NONE</Text_ID>
    <Space_Model_Name>W_concussion_missile.alo</Space_Model_Name>
    <Behavior>PROJECTILE, HIDE_WHEN_FOGGED</Behavior>
    <Projectile_Category>MISSILE</Projectile_Category>
    <Damage_Type>Damage_Con_Missile</Damage_Type>
    <Projectile_Damage>18.0</Projectile_Damage>
    <Projectile_Blast_Area_Damage>10.0</Projectile_Blast_Area_Damage>
    <Projectile_Blast_Area_Range>40.0</Projectile_Blast_Area_Range>
    <Max_Speed>7.0</Max_Speed>
    <Max_Rate_Of_Turn>3.0</Max_Rate_Of_Turn>
    <Projectile_Max_Flight_Distance>2200.0</Projectile_Max_Flight_Distance>
    <Projectile_Does_Shield_Damage>No</Projectile_Does_Shield_Damage>
    <Projectile_Does_Energy_Damage>No</Projectile_Does_Energy_Damage>
    <Projectile_Does_Hitpoint_Damage>Yes</Projectile_Does_Hitpoint_Damage>
    <Projectile_Object_Detonation_Particle>Conc_Missile_Detonation_Particle</Projectile_Object_Detonation_Particle>
    <Projectile_SFXEvent_Detonate>SFX_Concussion_Missile_Detonation</Projectile_SFXEvent_Detonate>
</Projectile>
```

---

# Examples: Lua

Methods are called with a dot. A wrong argument gives no Lua error, the call just returns nothing.

## Script of a unit

The unit names the script with `<Lua_Script>`. The file is in `Scripts/GameObject`.

```lua
require("PGStateMachine")

function Definitions()
    Define_State("State_Init", State_Init)
    ServiceRate = 1
end

function State_Init(message)
    if message == OnEnter then
        -- The script is not needed on the galactic map or for a human player
        if Get_Game_Mode() ~= "Space" or Object.Get_Owner().Is_Human() then
            ScriptExit()
        end
    elseif message == OnUpdate then
        if Object.Get_Hull() < 0.5 and Object.Is_Ability_Ready("TURBO") then
            Object.Activate_Ability("TURBO", true)
        end
    end
end
```

## Create a unit and wait until it arrives

`Spawn_Unit` returns a list. `Find_Hint` finds an object of the map by its type and its hint. Orders return a command, and only `BlockOnCommand` waits for it.

```lua
local player = Find_Player("Empire")
local type = Find_Object_Type("Star_Destroyer")
local start = Find_Hint("STORY_TRIGGER_ZONE_00", "start")
local goal = Find_Hint("STORY_TRIGGER_ZONE_00", "goal")
local units = Spawn_Unit(type, start, player)

for _, unit in pairs(units) do
    BlockOnCommand(unit.Move_To(goal))
end
```
