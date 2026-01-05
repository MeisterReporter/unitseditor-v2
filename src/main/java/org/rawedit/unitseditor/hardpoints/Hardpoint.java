package org.rawedit.unitseditor.hardpoints;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.global.OldSettings;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.global.UnitCategory;
import org.rawedit.unitseditor.hardpoints.projectiles.Projectile;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.Damage;
import org.rawedit.unitseditor.util.EaWUtils;
import org.rawedit.unitseditor.util.StringUtil;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.util.ArrayList;

@SuppressWarnings("unused")
public class Hardpoint {

	private static final Logger log = Logger.getClientInstance();

	public static final int EMPTY = -2;

	private String name = "";
	private String type = "";
	private String tooltipText = "";
	private String deathExplosionParticle = "";
	private String deathExplosionSound = "";
	private String modelToAttach = "";
	private String attachmentBone = "";
	private String collisionBone = "";
	private String damageBone = "";
	private String particlesBone = "";
	private String engineParticlesBone = "";
	private String fireBoneA = "";
	private String fireBoneB = "";
	private String projectile = "";
	private String fireSound = "";
	private String turretBone = "";
	private String barrelBone = "";

	private ArrayList<UnitCategory> categoryRestrictions = new ArrayList<>();
	private ArrayList<Inaccuracy> fireInaccuracies = new ArrayList<>();

	private Rotator restAngle;
	private Rotator rotationOffset;

	private boolean isTargetable = false;
	private boolean isDestroyable = false;
	private boolean isTurret = false;
	private boolean randomizeFireBones = false;
	private boolean oppertunityTargeting = false;
	private boolean oppertunityIdle = false;

	private float health = EMPTY;
	private float coneWidth = EMPTY;
	private float coneHeight = EMPTY;
	private float minRechargeSeconds = EMPTY;
	private float maxRechargeSeconds = EMPTY;
	private float fireDelay = EMPTY;
	private float fireRange = EMPTY;
	private float rotateSpeed = EMPTY;
	private float rotateExtentDegrees = EMPTY;
	private float elevateExtentDegrees = EMPTY;
	private float overrideDamage = EMPTY;

	private int fireCount = EMPTY;

	private Projectile fireProjectile;

	public Hardpoint() {}

	public boolean loadHardpintData(Node hardpointNode) {
		// Check if Hardpoint has valid structure
		boolean hasStructure = hardpointNode.getNodeName().equalsIgnoreCase(Tags.HARDPOINT) && hardpointNode.getAttributes() != null;
		NodeList children = hardpointNode.getChildNodes();
		if(hasStructure && hardpointNode.getAttributes().getNamedItem("Name") != null) {
			name = hardpointNode.getAttributes().getNamedItem("Name").getTextContent();
			for(int i = 0; i < children.getLength(); i++) {
				Node tag = children.item(i);
				switch(tag.getNodeName().toUpperCase()){
					// Strings
					case Tags.TYPE:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						type = tag.getTextContent().trim();
						break;
					case Tags.TOOLTIP_TEXT:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						tooltipText = tag.getTextContent().trim();
						break;
					case Tags.DEATH_EXPLOSION_PARTICLES:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						deathExplosionParticle = tag.getTextContent().trim();
						break;
					case Tags.DEATH_EXPLOSION_SFXEVENT:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						deathExplosionSound = tag.getTextContent().trim();
						break;
					case Tags.MODEL_TO_ATTACH:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						modelToAttach = tag.getTextContent().trim();
						break;
					case Tags.ATTACHMENT_BONE:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						attachmentBone = tag.getTextContent().trim();
						break;
					case Tags.COLLISION_MESH:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						collisionBone = tag.getTextContent().trim();
						break;
					case Tags.DAMAGE_DECAL:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						damageBone = tag.getTextContent().trim();
						break;
					case Tags.DAMAGE_PARTICLES:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						particlesBone = tag.getTextContent().trim();
						break;
					case Tags.ENGINE_PARTICLES:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						if(type.equalsIgnoreCase("HARD_POINT_ENGINE")) {
							engineParticlesBone = tag.getTextContent().trim();
						}
						break;
					case Tags.FIRE_BONE_A:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						fireBoneA = tag.getTextContent().trim();
						break;
					case Tags.FIRE_BONE_B:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						fireBoneB = tag.getTextContent().trim();
						break;
					case Tags.TURRET_BONE_NAME:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						turretBone = tag.getTextContent().trim();
						break;
					case Tags.BARREL_BONE_NAME:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						barrelBone = tag.getTextContent().trim();
						break;
					case Tags.FIRE_PROJECTILE_TYPE:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						projectile = tag.getTextContent().trim();
						break;
					case Tags.FIRE_SFXEVENT:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						fireSound = tag.getTextContent().trim();
						break;
					// Other
					case Tags.FIRE_CATEGORY_RESTRICTIONS:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						String[] content = tag.getTextContent().trim().split(",");
						for(String category : content) {
							if(category != null && !category.isEmpty()) {
								categoryRestrictions.add(new UnitCategory(category));
							}
						}
						break;
					case Tags.FIRE_INACCURACY_DISTANCE:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						String[] inaccuracy = tag.getTextContent().trim().split(",");
						try {
							Inaccuracy inaccuracy2 = new Inaccuracy(inaccuracy[0].replace(" ", ""), Float.parseFloat(inaccuracy[1].replace(" ", "")));
							if(inaccuracy2.getCategory().getCategory() != -1) fireInaccuracies.add(inaccuracy2);
						}catch (Exception e) {
							log.error(e);
							return false;
						}
						break;
					case Tags.TURRET_REST_ANGLE:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						float restX = Float.parseFloat(tag.getTextContent().split(",")[0]);
						float restY = Float.parseFloat(tag.getTextContent().split(",")[1]);
						float restZ = Float.parseFloat(tag.getTextContent().split(",")[2]);
						restAngle = new Rotator(restX, restY, restZ);
						break;
					case Tags.TURRET_ROTATION_OFFSET:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						float offestX = Float.parseFloat(tag.getTextContent().split(",")[0]);
						float offestY = Float.parseFloat(tag.getTextContent().split(",")[1]);
						float offestZ = Float.parseFloat(tag.getTextContent().split(",")[2]);
						rotationOffset = new Rotator(offestX, offestY, offestZ);
						break;
					// Booleans
					case Tags.IS_TARGETABLE:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						isTargetable = EaWUtils.yesNoToBoolean(tag.getTextContent().trim());
						break;
					case Tags.IS_DESTROYABLE:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						isDestroyable = EaWUtils.yesNoToBoolean(tag.getTextContent().trim());
						break;
					case Tags.IS_TURRET:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						isTurret = EaWUtils.yesNoToBoolean(tag.getTextContent().trim());
						break;
					case Tags.RANDOMIZE_BETWEEN_FIRE_BONES:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						randomizeFireBones = EaWUtils.yesNoToBoolean(tag.getTextContent().trim());
						break;
					case Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_TARGETING:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						oppertunityTargeting = Boolean.parseBoolean(tag.getTextContent().trim());
						break;
					case Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_IDLE:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						oppertunityIdle = Boolean.parseBoolean(tag.getTextContent().trim());
						break;
					// Integer
					case Tags.FIRE_PULSE_COUNT:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						fireCount = (int) Float.parseFloat(tag.getTextContent().trim().replace(",", "."));
						break;
					// Floats
					case Tags.HEALTH:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						health = Float.parseFloat(tag.getTextContent().trim().replace(",", "."));
						break;
					case Tags.FIRE_CONE_WIDTH:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						coneWidth = Float.parseFloat(tag.getTextContent().trim().replace(",", "."));
						break;
					case Tags.FIRE_CONE_HEIGHT:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						coneHeight = Float.parseFloat(tag.getTextContent().trim().replace(",", "."));
						break;
					case Tags.TURRET_ROTATE_SPEED:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						rotateSpeed = Float.parseFloat(tag.getTextContent().trim().replace(",", "."));
						break;
					case Tags.TURRET_ROTATE_EXTENT_DEGREES:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						rotateExtentDegrees = Float.parseFloat(tag.getTextContent().trim().replace(",", "."));
						break;
					case Tags.TURRET_ELEVATE_EXTENT_DEGREES:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						elevateExtentDegrees = Float.parseFloat(tag.getTextContent().trim().replace(",", "."));
						break;
					case Tags.FIRE_MIN_RECHARGE_SECONDS:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						minRechargeSeconds = Float.parseFloat(tag.getTextContent().trim().replace(",", "."));
						break;
					case Tags.FIRE_MAX_RECHARGE_SECONDS:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						maxRechargeSeconds = Float.parseFloat(tag.getTextContent().trim().replace(",", "."));
						break;
					case Tags.FIRE_PULSE_DELAY_SECONDS:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						fireDelay = Float.parseFloat(tag.getTextContent().trim().replace(",", "."));
						break;
					case Tags.FIRE_RANGE_DISTANCE:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						fireRange = Float.parseFloat(tag.getTextContent().trim().replace(",", "."));
						break;
					case Tags.DAMAGE:
						if(tag.getTextContent() == null || tag.getTextContent().isEmpty()) break;
						overrideDamage = Float.parseFloat(tag.getTextContent().trim().replace(",", "."));
						break;
				}
			}
			// Damage calculation per second
			if(fireProjectile != null) {
				recalculateDamagePerSecond(Float.parseFloat(OldSettings.getProperty(OldSettings.STANDARD_SHOOT_TIME)));
			}
			return true;
		}else {
			return false;
		}
	}

	public void recalculateDamagePerSecond(float seconds) {
		if(seconds > 0) {
			log.message("Trying to set Damage per " + seconds + " sec with name " + name);
			Damage dmg =  fireProjectile.getDamage();
			if(dmg == null) {
				log.error("Damage is null");
				return;
			}
			if(overrideDamage >= 0) dmg.setNormalizedDamage(overrideDamage);
			fireProjectile.setDamage(Damage.calculateDamagePerSeconds(dmg, minRechargeSeconds, maxRechargeSeconds, fireCount, fireDelay, seconds));
		}else {
			log.info("With 0 seconds the damage will always be 0!");
		}
	}

	public Document toDocument() {
		Document document = null;
		try {
			DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
			document = builder.newDocument();

			// Root
			Element rootElement = document.createElement(StringUtil.toTitleCase(Tags.HARDPOINT, "_"));
			document.appendChild(rootElement);

			Attr attr = document.createAttribute("Name");
			attr.setValue(name);
			rootElement.setAttributeNode(attr);

			// Basics
			Element typeElement = document.createElement(StringUtil.toTitleCase(Tags.TYPE, "_"));
			typeElement.appendChild(document.createTextNode(type));
			rootElement.appendChild(typeElement);

			Element targetingElement = document.createElement(StringUtil.toTitleCase(Tags.IS_TARGETABLE, "_"));
			targetingElement.appendChild(document.createTextNode(EaWUtils.booleanToYesNo(isTargetable)));
			rootElement.appendChild(targetingElement);

			Element destroyableElement = document.createElement(StringUtil.toTitleCase(Tags.IS_DESTROYABLE, "_"));
			destroyableElement.appendChild(document.createTextNode(EaWUtils.booleanToYesNo(isDestroyable)));
			rootElement.appendChild(destroyableElement);

			Element tooltipElement = document.createElement(StringUtil.toTitleCase(Tags.TOOLTIP_TEXT, "_"));
			tooltipElement.appendChild(document.createTextNode(tooltipText));
			rootElement.appendChild(tooltipElement);

			Element healthElement = document.createElement(StringUtil.toTitleCase(Tags.HEALTH, "_"));
			if(health != EMPTY) healthElement.appendChild(document.createTextNode(String.valueOf(health)));
			rootElement.appendChild(healthElement);

			Element explosionParticlesElement = document.createElement(StringUtil.toTitleCase(Tags.DEATH_EXPLOSION_PARTICLES, "_"));
			explosionParticlesElement.appendChild(document.createTextNode(deathExplosionParticle));
			rootElement.appendChild(explosionParticlesElement);

			Element explosionSoundElement = document.createElement(StringUtil.toTitleCase(Tags.DEATH_EXPLOSION_SFXEVENT, "_"));
			explosionSoundElement.appendChild(document.createTextNode(deathExplosionSound));
			rootElement.appendChild(explosionSoundElement);

			Element modelElement = document.createElement(StringUtil.toTitleCase(Tags.MODEL_TO_ATTACH, "_"));
			modelElement.appendChild(document.createTextNode(modelToAttach));
			rootElement.appendChild(modelElement);

			Element attachmentElement = document.createElement(StringUtil.toTitleCase(Tags.ATTACHMENT_BONE, "_"));
			attachmentElement.appendChild(document.createTextNode(attachmentBone));
			rootElement.appendChild(attachmentElement);

			Element collisionElement = document.createElement(StringUtil.toTitleCase(Tags.COLLISION_MESH, "_"));
			collisionElement.appendChild(document.createTextNode(collisionBone));
			rootElement.appendChild(collisionElement);

			Element damageElement = document.createElement(StringUtil.toTitleCase(Tags.DAMAGE_DECAL, "_"));
			damageElement.appendChild(document.createTextNode(damageBone));
			rootElement.appendChild(damageElement);

			Element particleElement = document.createElement(StringUtil.toTitleCase(Tags.DAMAGE_PARTICLES, "_"));
			particleElement.appendChild(document.createTextNode(particlesBone));
			rootElement.appendChild(particleElement);

			if(!HardpointTypes.isNoWeapon(type)) {
				Element boneAElement = document.createElement(StringUtil.toTitleCase(Tags.FIRE_BONE_A, "_"));
				boneAElement.appendChild(document.createTextNode(fireBoneA));
				rootElement.appendChild(boneAElement);

				Element boneBElement = document.createElement(StringUtil.toTitleCase(Tags.FIRE_BONE_B, "_"));
				boneBElement.appendChild(document.createTextNode(fireBoneB));
				rootElement.appendChild(boneBElement);

				Element randomizeElement = document.createElement(StringUtil.toTitleCase(Tags.RANDOMIZE_BETWEEN_FIRE_BONES, "_"));
				randomizeElement.appendChild(document.createTextNode(EaWUtils.booleanToYesNo(randomizeFireBones)));
				rootElement.appendChild(randomizeElement);

				Element coneWidthElement = document.createElement(StringUtil.toTitleCase(Tags.FIRE_CONE_WIDTH, "_"));
				if(coneWidth != EMPTY) coneWidthElement.appendChild(document.createTextNode(String.valueOf(coneWidth)));
				rootElement.appendChild(coneWidthElement);

				Element coneHeightElement = document.createElement(StringUtil.toTitleCase(Tags.FIRE_CONE_HEIGHT, "_"));
				if(coneHeight != EMPTY) coneHeightElement.appendChild(document.createTextNode(String.valueOf(coneHeight)));
				rootElement.appendChild(coneHeightElement);
			}

			if(isTurret && !HardpointTypes.isNoWeapon(type)) {
				// Is Turret
				Element isTurretElement = document.createElement(StringUtil.toTitleCase(Tags.IS_TURRET, "_"));
				isTurretElement.appendChild(document.createTextNode(EaWUtils.booleanToYesNo(isTurret)));
				rootElement.appendChild(isTurretElement);

				Element restAngleElement = document.createElement(StringUtil.toTitleCase(Tags.TURRET_REST_ANGLE, "_"));
				if(restAngle == null) restAngle = new Rotator();
				restAngleElement.appendChild(document.createTextNode(restAngle.toString()));
				rootElement.appendChild(restAngleElement);

				Element offsetAngleElement = document.createElement(StringUtil.toTitleCase(Tags.TURRET_ROTATION_OFFSET, "_"));
				if(rotationOffset == null) rotationOffset = new Rotator();
				offsetAngleElement.appendChild(document.createTextNode(rotationOffset.toString()));
				rootElement.appendChild(offsetAngleElement);

				Element rotateSpeedElement = document.createElement(StringUtil.toTitleCase(Tags.TURRET_ROTATE_SPEED, "_"));
				rotateSpeedElement.appendChild(document.createTextNode(String.valueOf(rotateSpeed)));
				rootElement.appendChild(rotateSpeedElement);

				Element rotateExtendElement = document.createElement(StringUtil.toTitleCase(Tags.TURRET_ROTATE_EXTENT_DEGREES, "_"));
				rotateExtendElement.appendChild(document.createTextNode(String.valueOf(rotateExtentDegrees)));
				rootElement.appendChild(rotateExtendElement);

				Element rotateElevateElement = document.createElement(StringUtil.toTitleCase(Tags.TURRET_ELEVATE_EXTENT_DEGREES, "_"));
				rotateElevateElement.appendChild(document.createTextNode(String.valueOf(elevateExtentDegrees)));
				rootElement.appendChild(rotateElevateElement);

				Element turretBoneElement = document.createElement(StringUtil.toTitleCase(Tags.TURRET_BONE_NAME, "_"));
				turretBoneElement.appendChild(document.createTextNode(turretBone));
				rootElement.appendChild(turretBoneElement);

				Element barrelBoneElement = document.createElement(StringUtil.toTitleCase(Tags.BARREL_BONE_NAME, "_"));
				barrelBoneElement.appendChild(document.createTextNode(barrelBone));
				rootElement.appendChild(barrelBoneElement);
			}

			if(!HardpointTypes.isNoWeapon(type)) {
				// Other Basic Stuff
				Element projectileElement = document.createElement(StringUtil.toTitleCase(Tags.FIRE_PROJECTILE_TYPE, "_"));
				projectileElement.appendChild(document.createTextNode(projectile));
				rootElement.appendChild(projectileElement);

				Element minRechargeElement = document.createElement(StringUtil.toTitleCase(Tags.FIRE_MIN_RECHARGE_SECONDS, "_"));
				if(minRechargeSeconds != EMPTY) minRechargeElement.appendChild(document.createTextNode(String.valueOf(minRechargeSeconds)));
				rootElement.appendChild(minRechargeElement);

				Element maxRechargeElement = document.createElement(StringUtil.toTitleCase(Tags.FIRE_MAX_RECHARGE_SECONDS, "_"));
				if(maxRechargeSeconds != EMPTY) maxRechargeElement.appendChild(document.createTextNode(String.valueOf(maxRechargeSeconds)));
				rootElement.appendChild(maxRechargeElement);

				Element fireCountElement = document.createElement(StringUtil.toTitleCase(Tags.FIRE_PULSE_COUNT, "_"));
				if(fireCount != EMPTY) fireCountElement.appendChild(document.createTextNode(String.valueOf(fireCount)));
				rootElement.appendChild(fireCountElement);

				Element fireDelayElement = document.createElement(StringUtil.toTitleCase(Tags.FIRE_PULSE_DELAY_SECONDS, "_"));
				if(fireDelay != EMPTY) fireDelayElement.appendChild(document.createTextNode(String.valueOf(fireDelay)));
				rootElement.appendChild(fireDelayElement);

				Element rangeElement = document.createElement(StringUtil.toTitleCase(Tags.FIRE_RANGE_DISTANCE, "_"));
				if(fireRange != EMPTY) rangeElement.appendChild(document.createTextNode(String.valueOf(fireRange)));
				rootElement.appendChild(rangeElement);

				Element soundElement = document.createElement(StringUtil.toTitleCase(Tags.FIRE_SFXEVENT, "_"));
				soundElement.appendChild(document.createTextNode(fireSound));
				rootElement.appendChild(soundElement);

				Element allowOpportunityFireIdleElement = document.createElement(StringUtil.toTitleCase(Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_IDLE, "_"));
				allowOpportunityFireIdleElement.appendChild(document.createTextNode(String.valueOf(oppertunityIdle)));
				rootElement.appendChild(allowOpportunityFireIdleElement);

				Element allowOpportunityFireTargetingElement = document.createElement(StringUtil.toTitleCase(Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_TARGETING, "_"));
				allowOpportunityFireTargetingElement.appendChild(document.createTextNode(String.valueOf(oppertunityTargeting)));
				rootElement.appendChild(allowOpportunityFireTargetingElement);

				String restrictions = "";
				for(int i = 0; i < categoryRestrictions.size(); i++) {
					UnitCategory category = categoryRestrictions.get(i);
					if(category.getCategory() != -1) {
						if(i == (categoryRestrictions.size() - 1)) {
							restrictions = restrictions + category.getCategoryName(category.getCategory());
						}else {
							restrictions = restrictions + category.getCategoryName(category.getCategory()) + ", ";
						}
					}
				}
				Element restrictionElement = document.createElement(StringUtil.toTitleCase(Tags.FIRE_CATEGORY_RESTRICTIONS, "_"));
				restrictionElement.appendChild(document.createTextNode(restrictions));
				rootElement.appendChild(restrictionElement);

				for (Inaccuracy element : fireInaccuracies) {
					if(element.getCategory().getCategory() != -1) {
						Element inaccuracyElement = document.createElement(StringUtil.toTitleCase(Tags.FIRE_INACCURACY_DISTANCE, "_"));
						inaccuracyElement.appendChild(document.createTextNode(element.toString()));
						rootElement.appendChild(inaccuracyElement);
					}
				}
			}

		} catch (Exception e) {
			log.error(e);
		}
		return document;
	}

	public boolean isType(String type) {
		if(HardpointTypes.getTypes().contains(type)) {
            return HardpointTypes.getIndexOf(type) == HardpointTypes.getIndexOf(this.type);
		}else {
			return false;
		}
	}

	public boolean isType(int type) {
		if(type < HardpointTypes.getTypes().size()) {
            return type == HardpointTypes.getIndexOf(this.type);
		}else {
			return false;
		}
	}

	/**
	 * 
	 * @param tag The tag that should be returned
	 * @return FIRE_CATEGORY_RESTRICTIONS <UnitCategory> and FIRE_INACCURACY_DISTANCE <Inaccurancy> returns an array, TURRET_REST_ANGLE and TURRET_ROTATION_OFFSET returns a Rotator, the rest can be a String, bool, int, float.
	 */
	public Object getValueFromTag(String tag) {
		// Strings
		switch (tag.toUpperCase()) {
			case "NAME":
				return name;
			case Tags.TYPE:
				return type;
			case Tags.TOOLTIP_TEXT:
				return tooltipText;
			case Tags.MODEL_TO_ATTACH:
				return modelToAttach;
			case Tags.ATTACHMENT_BONE:
				return attachmentBone;
			case Tags.COLLISION_MESH:
				return collisionBone;
			case Tags.DAMAGE_DECAL:
				return damageBone;
			case Tags.DAMAGE_PARTICLES:
				return particlesBone;
			case Tags.ENGINE_PARTICLES:
				return engineParticlesBone;
			case Tags.FIRE_BONE_A:
				return fireBoneA;
			case Tags.FIRE_BONE_B:
				return fireBoneB;
			case Tags.TURRET_BONE_NAME:
				return turretBone;
			case Tags.BARREL_BONE_NAME:
				return barrelBone;
			case Tags.FIRE_PROJECTILE_TYPE:
				return projectile;
			case Tags.FIRE_SFXEVENT:
				return fireSound;
			// Other
			case Tags.FIRE_CATEGORY_RESTRICTIONS:
				return categoryRestrictions;
			case Tags.FIRE_INACCURACY_DISTANCE:
				return fireInaccuracies;
			case Tags.TURRET_REST_ANGLE:
				return restAngle;
			case Tags.TURRET_ROTATION_OFFSET:
				return rotationOffset;
			// Booleans
			case Tags.IS_TARGETABLE:
				return isTargetable;
			case Tags.IS_DESTROYABLE:
				return isDestroyable;
			case Tags.IS_TURRET:
				return isTurret;
			case Tags.RANDOMIZE_BETWEEN_FIRE_BONES:
				return randomizeFireBones;
			case Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_TARGETING:
				return oppertunityTargeting;
			case Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_IDLE:
				return oppertunityIdle;
			// Integer
			case Tags.FIRE_PULSE_COUNT:
				return fireCount;
			// Floats
			case Tags.HEALTH:
				return health;
			case Tags.FIRE_CONE_WIDTH:
				return coneWidth;
			case Tags.FIRE_CONE_HEIGHT:
				return coneHeight;
			case Tags.TURRET_ROTATE_SPEED:
				return rotateSpeed;
			case Tags.TURRET_ROTATE_EXTENT_DEGREES:
				return rotateExtentDegrees;
			case Tags.TURRET_ELEVATE_EXTENT_DEGREES:
				return elevateExtentDegrees;
			case Tags.FIRE_MIN_RECHARGE_SECONDS:
				return minRechargeSeconds;
			case Tags.FIRE_MAX_RECHARGE_SECONDS:
				return maxRechargeSeconds;
			case Tags.FIRE_PULSE_DELAY_SECONDS:
				return fireDelay;
			case Tags.FIRE_RANGE_DISTANCE:
				return fireRange;
			case Tags.DAMAGE:
				return overrideDamage;
		}
		return "";
	}
	
	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getType() {
		return type;
	}

	public void setType(String type) {
		this.type = type;
	}

	public String getTooltipText() {
		return tooltipText;
	}

	public void setTooltipText(String tooltipText) {
		this.tooltipText = tooltipText;
	}

	public String getModelToAttach() {
		return modelToAttach;
	}

	public void setModelToAttach(String modelToAttach) {
		this.modelToAttach = modelToAttach;
	}

	public String getAttachmentBone() {
		return attachmentBone;
	}

	public void setAttachmentBone(String attachmentBone) {
		this.attachmentBone = attachmentBone;
	}

	public String getCollisionBone() {
		return collisionBone;
	}

	public void setCollisionBone(String collisionBone) {
		this.collisionBone = collisionBone;
	}

	public String getDamageBone() {
		return damageBone;
	}

	public void setDamageBone(String damageBone) {
		this.damageBone = damageBone;
	}

	public String getParticlesBone() {
		return particlesBone;
	}

	public void setParticlesBone(String particlesBone) {
		this.particlesBone = particlesBone;
	}

	public String getFireBoneA() {
		return fireBoneA;
	}

	public void setFireBoneA(String fireBoneA) {
		this.fireBoneA = fireBoneA;
	}

	public String getFireBoneB() {
		return fireBoneB;
	}

	public void setFireBoneB(String fireBoneB) {
		this.fireBoneB = fireBoneB;
	}

	public String getProjectile() {
		return projectile;
	}

	public void setProjectile(String projectile) {
		this.projectile = projectile;
	}

	public String getFireSound() {
		return fireSound;
	}

	public void setFireSound(String fireSound) {
		this.fireSound = fireSound;
	}

	public String getTurretBone() {
		return turretBone;
	}

	public void setTurretBone(String turretBone) {
		this.turretBone = turretBone;
	}

	public String getBarrelBone() {
		return barrelBone;
	}

	public void setBarrelBone(String barrelBone) {
		this.barrelBone = barrelBone;
	}

	public ArrayList<UnitCategory> getCategoryRestrictions() {
		return categoryRestrictions;
	}

	public void setCategoryRestrictions(ArrayList<UnitCategory> categoryRestrictions) {
		this.categoryRestrictions = categoryRestrictions;
	}

	public ArrayList<Inaccuracy> getFireInaccuracies() {
		return fireInaccuracies;
	}

	public void setFireInaccuracies(ArrayList<Inaccuracy> fireInaccuracies) {
		this.fireInaccuracies = fireInaccuracies;
	}

	public Rotator getRestAngle() {
		return restAngle;
	}

	public void setRestAngle(Rotator restAngle) {
		this.restAngle = restAngle;
	}

	public Rotator getRotationOffset() {
		return rotationOffset;
	}

	public void setRotationOffset(Rotator rotationOffset) {
		this.rotationOffset = rotationOffset;
	}

	public boolean isTargetable() {
		return isTargetable;
	}

	public void setTargetable(boolean isTargetable) {
		this.isTargetable = isTargetable;
	}

	public boolean isDestroyable() {
		return isDestroyable;
	}

	public void setDestroyable(boolean isDestroyable) {
		this.isDestroyable = isDestroyable;
	}

	public boolean isTurret() {
		return isTurret;
	}

	public void setTurret(boolean isTurret) {
		this.isTurret = isTurret;
	}

	public boolean isRandomizeFireBones() {
		return randomizeFireBones;
	}

	public void setRandomizeFireBones(boolean randomizeFireBones) {
		this.randomizeFireBones = randomizeFireBones;
	}

	public boolean isOppertunityTargeting() {
		return oppertunityTargeting;
	}

	public void setOppertunityTargeting(boolean oppertunityTargeting) {
		this.oppertunityTargeting = oppertunityTargeting;
	}

	public boolean isOppertunityIdle() {
		return oppertunityIdle;
	}

	public void setOppertunityIdle(boolean oppertunityIdle) {
		this.oppertunityIdle = oppertunityIdle;
	}

	public float getHealth() {
		return health;
	}

	public void setHealth(float health) {
		this.health = health;
	}

	public float getConeWidth() {
		return coneWidth;
	}

	public void setConeWidth(float coneWidth) {
		this.coneWidth = coneWidth;
	}

	public float getConeHeight() {
		return coneHeight;
	}

	public void setConeHeight(float coneHeight) {
		this.coneHeight = coneHeight;
	}

	public float getMinRechargeSeconds() {
		return minRechargeSeconds;
	}

	public void setMinRechargeSeconds(float minRechargeSeconds) {
		this.minRechargeSeconds = minRechargeSeconds;
		if(fireProjectile != null) {
			recalculateDamagePerSecond(Float.parseFloat(OldSettings.getProperty(OldSettings.STANDARD_SHOOT_TIME)));
		}
	}

	public float getMaxRechargeSeconds() {
		return maxRechargeSeconds;
	}

	public void setMaxRechargeSeconds(float maxRechargeSeconds) {
		this.maxRechargeSeconds = maxRechargeSeconds;
		if(fireProjectile != null) {
			recalculateDamagePerSecond(Float.parseFloat(OldSettings.getProperty(OldSettings.STANDARD_SHOOT_TIME)));
		}
	}

	public float getFireDelay() {
		return fireDelay;
	}

	public String getEngineParticlesBone() {
		return engineParticlesBone;
	}

	public void setFireDelay(float fireDelay) {
		this.fireDelay = fireDelay;
		if(fireProjectile != null) {
			recalculateDamagePerSecond(Float.parseFloat(OldSettings.getProperty(OldSettings.STANDARD_SHOOT_TIME)));
		}
	}

	public float getFireRange() {
		return fireRange;
	}

	public void setFireRange(float fireRange) {
		this.fireRange = fireRange;
	}

	public float getRotateSpeed() {
		return rotateSpeed;
	}

	public void setRotateSpeed(float rotateSpeed) {
		this.rotateSpeed = rotateSpeed;
	}

	public float getRotateExtentDegrees() {
		return rotateExtentDegrees;
	}

	public void setRotateExtentDegrees(float rotateExtentDegrees) {
		this.rotateExtentDegrees = rotateExtentDegrees;
	}

	public float getElevateExtentDegrees() {
		return elevateExtentDegrees;
	}

	public void setElevateExtentDegrees(float elevateExtentDegrees) {
		this.elevateExtentDegrees = elevateExtentDegrees;
	}

	public int getFireCount() {
		return fireCount;
	}

	public void setFireCount(int fireCount) {
		this.fireCount = fireCount;
		if(fireProjectile != null) {
			recalculateDamagePerSecond(Float.parseFloat(OldSettings.getProperty(OldSettings.STANDARD_SHOOT_TIME)));
		}
	}

	public void setEngineParticlesBone(String engineParticlesBone) {
		this.engineParticlesBone = engineParticlesBone;
	}

	public void setFireProjectile(Projectile projectile) {
		this.fireProjectile = projectile;
		if(projectile != null) {
			this.projectile = projectile.getName();
			recalculateDamagePerSecond(Float.parseFloat(OldSettings.getProperty(OldSettings.STANDARD_SHOOT_TIME)));
		}
	}

	public Projectile getFireProjectile() {
		return fireProjectile;
	}

	@Override
	public String toString() {
		return "Hardpoint [name=" + name + ", type=" + type + ", tooltipText=" + tooltipText + ", modelToAttach="
				+ modelToAttach + ", attachmentBone=" + attachmentBone + ", collisionBone=" + collisionBone
				+ ", damageBone=" + damageBone + ", particlesBone=" + particlesBone + ", fireBoneA=" + fireBoneA
				+ ", fireBoneB=" + fireBoneB + ", projectile=" + projectile + ", fireSound=" + fireSound
				+ ", turretBone=" + turretBone + ", barrelBone=" + barrelBone + ", categoryRestrictions="
				+ categoryRestrictions + ", fireInaccuracies=" + fireInaccuracies + ", restAngle=" + restAngle
				+ ", rotationOffset=" + rotationOffset + ", isTargetable=" + isTargetable + ", isDestroyable="
				+ isDestroyable + ", isTurret=" + isTurret + ", randomizeFireBones=" + randomizeFireBones
				+ ", oppertunityTargeting=" + oppertunityTargeting + ", oppertunityIdle=" + oppertunityIdle
				+ ", health=" + health + ", coneWidth=" + coneWidth + ", coneHeight=" + coneHeight
				+ ", minRechargeSeconds=" + minRechargeSeconds + ", maxRechargeSeconds=" + maxRechargeSeconds
				+ ", fireDelay=" + fireDelay + ", fireRange=" + fireRange + ", rotateSpeed=" + rotateSpeed
				+ ", rotateExtentDegrees=" + rotateExtentDegrees + ", elevateExtentDegrees=" + elevateExtentDegrees
				+ ", fireCount=" + fireCount + "]";
	}

}
