# Examples: Space Unit

* **Description**: A primary capital ship with multiple hardpoints, high health, and carrier capabilities.
* **Key Features**:
* **Armor & Shields**: Defines `Armor_Type` and `Shield_Points`.
* **HardPoints**: Note that `<HardPoints>` is a **space-separated string** of hardpoint names, not individual child
  elements.
* **Movement**: Controls behavior via `Max_Speed`, `Min_Speed`, and `Max_Rate_Of_Turn`.


* **XML Template**:

```xml

<SpaceUnit Name="Venator_Empire">
    <Text_ID>TEXT_UNIT_VENATOR</Text_ID>
    <Space_Model_Name>rev_venator.ALO</Space_Model_Name>
    <Scale_Factor>0.18</Scale_Factor>

    <Tactical_Health>6500</Tactical_Health>
    <Shield_Points>4000</Shield_Points>
    <Shield_Refresh_Rate>75</Shield_Refresh_Rate>
    <Armor_Type>Armor_Capital</Armor_Type>

    <Max_Speed>1.8</Max_Speed>
    <Min_Speed>1.0</Min_Speed>
    <Max_Rate_Of_Turn>0.6</Max_Rate_Of_Turn>
    <Max_Rate_Of_Roll>0.5</Max_Rate_Of_Roll>
    <Bank_Turn_Angle>15</Bank_Turn_Angle>

    <HardPoints>
        Venator_Facing_I,
        HP_Republic_Venator_Shield_Gen_I,
        HP_Republic_Venator_Engines_I,
        HP_Republic_Venator_Turret00_I
    </HardPoints>

    <CategoryMask>Capital | AntiFrigate</CategoryMask>
    <Victory_Relevant>Yes</Victory_Relevant>
    <Space_Full_Stop_Command_Allowed>Yes</Space_Full_Stop_Command_Allowed>
</SpaceUnit>

```

---

# Examples: Hardpoints

This section contains validated examples of various Alamo Engine hardpoint types for *Empire at War*.

## 1. Shield Generator (Standard Component)

* **Description**: A targetable and destroyable hardpoint representing the ship's shield systems.
* **Key Features**: Uses the type `HARD_POINT_SHIELD_GENERATOR` and specific damage particles like `SHIELD_EMITDAMAGE`.
* **XML Template**:

```xml

<Hardpoint Name="HP_Republic_Venator_Shield_Gen_I">
    <Type>HARD_POINT_SHIELD_GENERATOR</Type>
    <Is_Targetable>Yes</Is_Targetable>
    <Is_Destroyable>Yes</Is_Destroyable>
    <Tooltip_Text>TEXT_SHIELD_GENERATOR_HARDPOINT</Tooltip_Text>
    <Health>1300.0</Health>
    <Death_Explosion_Particles>Large_Explosion_Space</Death_Explosion_Particles>
    <Death_Explosion_Sfxevent>Unit_Hardpoint_Venator_Death</Death_Explosion_Sfxevent>
    <Attachment_Bone>SHIELD</Attachment_Bone>
    <Collision_Mesh>SHIELD</Collision_Mesh>
    <Damage_Particles>SHIELD_EMITDAMAGE</Damage_Particles>
</Hardpoint>

```

## 2. Engine (Propulsion Component)

* **Description**: Defines the engines of a ship as a destroyable sub-unit.
* **Key Features**: Utilizes `HARD_POINT_ENGINE` and references the `ENGINES` bones of the model.
* **XML Template**:

```xml

<Hardpoint Name="HP_Republic_Venator_Engines_I">
    <Type>HARD_POINT_ENGINE</Type>
    <Is_Targetable>Yes</Is_Targetable>
    <Is_Destroyable>Yes</Is_Destroyable>
    <Tooltip_Text>TEXT_ENGINE_HARDPOINT</Tooltip_Text>
    <Health>1300.0</Health>
    <Death_Explosion_Particles>Large_Explosion_Space</Death_Explosion_Particles>
    <Attachment_Bone>ENGINES</Attachment_Bone>
    <Collision_Mesh>ENGINES</Collision_Mesh>
    <Damage_Particles>ENGINES_EMITDAMAGE</Damage_Particles>
</Hardpoint>

```

## 3. Heavy Light Medium Turbo Laser Battery (Rotating Turret)

* **Description**: An armed hardpoint featuring a rotating 3D model.
* **Key Features**: Uses `Model_To_Attach` for external `.ALO` files, `Is_Turret`, and detailed rotation limits like
  `Turret_Rotate_Extent_Degrees`.
* **XML Template**:

```xml

<Hardpoint Name="HP_Republic_Venator_Turret00_I">
    <Type>HARD_POINT_WEAPON_LASER</Type>
    <Is_Targetable>Yes</Is_Targetable>
    <Is_Destroyable>Yes</Is_Destroyable>
    <Model_To_Attach>rev_venatorT00.ALO</Model_To_Attach>
    <Attachment_Bone>TLTURRET00</Attachment_Bone>
    <Is_Turret>Yes</Is_Turret>
    <Turret_Rotate_Speed>5.0</Turret_Rotate_Speed>
    <Turret_Rotate_Extent_Degrees>190.0</Turret_Rotate_Extent_Degrees>
    <Turret_Elevate_Extent_Degrees>90.0</Turret_Elevate_Extent_Degrees>
    <Turret_Bone_Name>TURRET</Turret_Bone_Name>
    <Barrel_Bone_Name>BARREL</Barrel_Bone_Name>
    <Fire_Projectile_Type>Proj_Ship_Turbolaser_Green_Dual_Heavy</Fire_Projectile_Type>
    <Fire_Min_Recharge_Seconds>4.0</Fire_Min_Recharge_Seconds>
    <Fire_Max_Recharge_Seconds>4.0</Fire_Max_Recharge_Seconds>
    <Fire_Pulse_Count>2</Fire_Pulse_Count>
    <Fire_Range_Distance>1200.0</Fire_Range_Distance>
</Hardpoint>

```

## 4. Proton Torpedo Launcher (Projectile Weapon)

* **Description**: A fixed launcher for torpedo projectiles.
* **Key Features**: Defines firing delays using `Fire_Pulse_Delay_Seconds` and target limitations via
  `Fire_Category_Restrictions`.
* **XML Template**:

```xml

<Hardpoint Name="HP_Republic_Venator_Torpedo_00_I">
    <Type>HARD_POINT_WEAPON_TORPEDO</Type>
    <Is_Targetable>Yes</Is_Targetable>
    <Health>1300.0</Health>
    <Fire_Projectile_Type>Proj_Ship_Proton_Torpedo_Light</Fire_Projectile_Type>
    <Fire_Min_Recharge_Seconds>20.0</Fire_Min_Recharge_Seconds>
    <Fire_Pulse_Count>2</Fire_Pulse_Count>
    <Fire_Pulse_Delay_Seconds>5.0</Fire_Pulse_Delay_Seconds>
    <Fire_Range_Distance>1000.0</Fire_Range_Distance>
    <Allow_Opportunity_Fire_When_Idle>true</Allow_Opportunity_Fire_When_Idle>
    <Fire_Category_Restrictions>Fighter, Bomber, Transport</Fire_Category_Restrictions>
</Hardpoint>

```

## 5. Fighter Bay (Hangar)

* **Description**: A specialized hardpoint responsible for launching starfighters.
* **Key Features**: Uses the `HARD_POINT_FIGHTER_BAY` type.
* **XML Template**:

```xml

<Hardpoint Name="HP_Republic_Venator_Fighter_Bay_I">
    <Type>HARD_POINT_FIGHTER_BAY</Type>
    <Is_Targetable>Yes</Is_Targetable>
    <Is_Destroyable>Yes</Is_Destroyable>
    <Tooltip_Text>TEXT_FIGHTER_BAY_HARDPOINT</Tooltip_Text>
    <Health>1300.0</Health>
    <Attachment_Bone>HANGER</Attachment_Bone>
    <Collision_Mesh>HANGER</Collision_Mesh>
    <Damage_Particles>HANGER_EMITDAMAGE</Damage_Particles>
</Hardpoint>

```

---

# Examples: Projectiles

This section covers different types of space combat projectiles, including standard turbolasers and area-damage
torpedoes.

## 1. Heavy Turbolaser (Standard Beam/Bolt)

* **Description**: A standard heavy turbolaser bolt used by capital ships.
* **Key Features**: High speed, direct damage, and specific visual/SFX overrides.
* **XML Template**:

```xml

<Projectile Name="Proj_Ship_Turbolaser_Green_Heavy">
    <Text_ID>TEXT_NONE</Text_ID>
    <Max_Speed>65.0</Max_Speed>
    <Max_Rate_Of_Roll>0.0</Max_Rate_Of_Roll>
    <Damage_Type>Damage_Capital</Damage_Type>
    <Projectile_Damage>45.0</Projectile_Damage>

    <Projectile_Object_Model_Name>v_turbolaser_green_heavy.ALO</Projectile_Object_Model_Name>
    <Scale_Factor>0.8</Scale_Factor>

    <Projectile_SFXEvent_Detonation>Unit_Turbolaser_Hit</Projectile_SFXEvent_Detonation>
</Projectile>

```

## 2. Proton Torpedo (Area Damage & Guided)

* **Description**: A light proton torpedo that deals splash damage upon impact.
* **Key Features**:
* **Blast Radius**: Uses `Projectile_Blast_Area_Damage` and `Projectile_Blast_Radius` to simulate explosions.
* **Guidance**: Often has lower speeds but specialized damage against specific armor types.


* **XML Template**:

```xml

<Projectile Name="Proj_Ship_Proton_Torpedo_Light">
    <Max_Speed>35.0</Max_Speed>
    <Damage_Type>Damage_Torpedo</Damage_Type>
    <Projectile_Damage>60.0</Projectile_Damage>

    <Projectile_Blast_Area_Damage>30.0</Projectile_Blast_Area_Damage>
    <Projectile_Blast_Radius>40.0</Projectile_Blast_Radius>

    <Projectile_Object_Model_Name>v_projectile_torpedo_light.ALO</Projectile_Object_Model_Name>
    <Scale_Factor>1.2</Scale_Factor>
</Projectile>

```