package org.rawedit.unitseditor.petroglyph.files.alamo.file;

import javafx.event.EventHandler;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.Box;
import javafx.scene.text.Font;
import org.rawedit.unitseditor.hardpoints.Hardpoint;
import org.rawedit.unitseditor.hardpoints.HardpointTypes;
import org.rawedit.unitseditor.petroglyph.files.alamo.javafx.forms.Xform;

public class Bone {

	private int parentIndex = 0;

	private double x = 0d;
	private double y = 0d;
	private double z = 0d;

	private double rX;
	private double rY;
	private double rZ;

	private double[] xDirection = { 0, 0, 0 };
	private double[] yDirection = { 0, 0, 0 };
	private double[] zDirection = { 0, 0, 0 };

	private String name = "";

	private double[][] rMatrix;

	private AlamoObjectFile modelRef;

	public Bone(String name, AlamoObjectFile modelRef) {
		this.name = name;
		this.modelRef = modelRef;
	}

	public Xform getBoneModel(Hardpoint hardpoint, boolean mirror, boolean alwaysOnTop) {
		PhongMaterial yellowMaterial = new PhongMaterial();
		yellowMaterial.setSpecularColor(Color.YELLOW);
		yellowMaterial.setDiffuseColor(Color.YELLOW);
		PhongMaterial greenMaterial = new PhongMaterial();
		greenMaterial.setSpecularColor(Color.GREEN);
		greenMaterial.setDiffuseColor(Color.GREEN);
		PhongMaterial redMaterial = new PhongMaterial();
		redMaterial.setSpecularColor(Color.RED);
		redMaterial.setDiffuseColor(Color.RED);
		PhongMaterial blueMaterial = new PhongMaterial();
		blueMaterial.setSpecularColor(Color.BLUE);
		blueMaterial.setDiffuseColor(Color.BLUE);
		Box box = new Box(1, 1, 1);
		box.setMaterial(yellowMaterial);
		Box xAxis = new Box(2, 0.25, 0.25);
		xAxis.setTranslateX(1.5);
		xAxis.setMaterial(redMaterial);
		Box yAxis = new Box(0.25, 2, 0.25);
		yAxis.setTranslateY(1.5);
		yAxis.setMaterial(blueMaterial);
		Box zAxis = new Box(0.25, 0.25, 2);
		zAxis.setTranslateZ(-1.5);
		zAxis.setMaterial(greenMaterial);

		String tooltipText = "";
		if (HardpointTypes.isNoWeapon(hardpoint.getType())) {
			tooltipText = "Name: " + hardpoint.getName() + "\n" + "Attachment Bone: " + hardpoint.getAttachmentBone()
					+ "\n" + "Type: " + hardpoint.getType() + "\n";
		} else {
			tooltipText = "Name: " + hardpoint.getName() + "\n" + "Attachment Bone: " + hardpoint.getAttachmentBone()
					+ "\n" + "Type: " + hardpoint.getType() + "\n" + "Fire Bone A: " + hardpoint.getFireBoneA() + "\n"
					+ "Fire Bone B: " + hardpoint.getFireBoneB() + "\n" + "Projectile: " + hardpoint.getProjectile();
		}
		Tooltip hardpointTooltip = new Tooltip();
		hardpointTooltip.setText(tooltipText);
		hardpointTooltip.setFont(new Font(14));
		hardpointTooltip.setAutoHide(false);

		Xform boneForm = new Xform();
		boneForm.getChildren().addAll(box);
		boneForm.getChildren().addAll(xAxis, zAxis, yAxis);
		boneForm.setOnMousePressed(new EventHandler<MouseEvent>() {
			@Override
			public void handle(MouseEvent event) {
				if (event.isPrimaryButtonDown()) {
					hardpointTooltip.show(boneForm, event.getScreenX() + 10, event.getScreenY() + 10);
					PhongMaterial mat = new PhongMaterial();
					mat.setDiffuseColor(Color.DARKRED);
					mat.setSpecularColor(Color.RED);
					box.setMaterial(mat);
				}
			}
		});
		boneForm.setOnMouseReleased(new EventHandler<MouseEvent>() {
			@Override
			public void handle(MouseEvent event) {
				hardpointTooltip.hide();
				box.setMaterial(yellowMaterial);
			}
		});
		boneForm.setVisible(true);
		boneForm.setRotate(getAbsoluteXRotation(), getAbsoluteYRotation(), getAbsoluteZRotation());
		if (mirror) {
			boneForm.setTranslate(getAbsoluteX(), getAbsoluteZ(), getAbsoluteY());
		} else {
			boneForm.setTranslate(getAbsoluteX(), getAbsoluteZ(), -getAbsoluteY());
		}
		if (alwaysOnTop)
			boneForm.setViewOrder(0);
		return boneForm;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public double getX() {
		return x;
	}

	public double getAbsoluteX() {
		if (parentIndex > 0) {
			Bone parentBone = modelRef.getBones().get(parentIndex);
			return parentBone.getAbsoluteX() + x;
		} else {
			return x;
		}
	}

	public void setX(double x) {
		this.x = x;
	}

	public double getY() {
		return y;
	}

	public double getAbsoluteY() {
		if (parentIndex > 0) {
			Bone parentBone = modelRef.getBones().get(parentIndex);
			return parentBone.getAbsoluteY() + y;
		} else {
			return y;
		}
	}

	public void setY(double y) {
		this.y = y;
	}

	public double getZ() {
		return z;
	}

	public double getAbsoluteZ() {
		if (parentIndex > 0) {
			Bone parentBone = modelRef.getBones().get(parentIndex);
			return parentBone.getAbsoluteZ() + z;
		} else {
			return z;
		}
	}

	public void setZ(double z) {
		this.z = z;
	}

	public void setTranslation(double... translation) {
		this.x = translation[0];
		this.y = translation[1];
		this.z = translation[2];
	}

	public void setTranslation(float... translation) {
		this.x = translation[0];
		this.y = translation[1];
		this.z = translation[2];
	}

	@Override
	public String toString() {
		return "Bone [name=" + name + "]";
	}

	public int getParentIndex() {
		return parentIndex;
	}

	public void setParentIndex(int parentIndex) {
		this.parentIndex = parentIndex;
	}

	public double[] getXDirection() {
		return xDirection;
	}

	public void setXDirection(double... xDirection) {
		this.xDirection = xDirection;
	}

	public double[] getYDirection() {
		return yDirection;
	}

	public void setYDirection(double... yDirection) {
		this.yDirection = yDirection;
	}

	public double[] getZDirection() {
		return zDirection;
	}

	public void setZDirection(double... zDirection) {
		this.zDirection = zDirection;
	}

	public String getDirectionTransform() {
		return "X " + "{" + xDirection[0] + "," + xDirection[1] + "," + xDirection[2] + "}" + " Y " + "{"
				+ yDirection[0] + "," + yDirection[1] + "," + yDirection[2] + "}" + " Z " + "{" + zDirection[0] + ","
				+ zDirection[1] + "," + zDirection[2] + "}";
	}

	public double getXRotation() {
		return rX;
	}

	public double getAbsoluteXRotation() {
		if (parentIndex > 0) {
			Bone parentBone = modelRef.getBones().get(parentIndex);
			return parentBone.getAbsoluteXRotation() + rX;
		} else {
			return rX;
		}
	}

	public void setXRotation(double rX) {
		this.rX = rX;
	}

	public double getYRotation() {
		return rY;
	}

	public double getAbsoluteYRotation() {
		if (parentIndex > 0) {
			Bone parentBone = modelRef.getBones().get(parentIndex);
			return parentBone.getAbsoluteYRotation() + rY;
		} else {
			return rY;
		}
	}

	public void setYRotation(double rY) {
		this.rY = rY;
	}

	public double getZRotation() {
		return rZ;
	}

	public double getAbsoluteZRotation() {
		if (parentIndex > 0) {
			Bone parentBone = modelRef.getBones().get(parentIndex);
			return parentBone.getAbsoluteZRotation() + rZ;
		} else {
			return rZ;
		}
	}

	public void setZRotation(double rZ) {
		this.rZ = rZ;
	}

	public String getRotationTransform() {
		return "X " + this.getXRotation() + " Y " + this.getYRotation() + " Z " + this.getZRotation();
	}

	public void setRotationMatrix(double[][] matrix) {
		this.rMatrix = matrix;
	}

	public double[][] getRotationMatrix() {
		return this.rMatrix;
	}
}
