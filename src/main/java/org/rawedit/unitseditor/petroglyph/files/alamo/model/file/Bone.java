package org.rawedit.unitseditor.petroglyph.files.alamo.model.file;

public class Bone {

    private int parentIndex = 0;

    private double x = 0d;
    private double y = 0d;
    private double z = 0d;

    private double rX;
    private double rY;
    private double rZ;

    private double[] xDirection = {0, 0, 0};
    private double[] yDirection = {0, 0, 0};
    private double[] zDirection = {0, 0, 0};

    private String name = "";

    private double[][] rMatrix;

    private AlamoObjectFile modelRef;

    public Bone(String name, AlamoObjectFile modelRef) {
        this.name = name;
        this.modelRef = modelRef;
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
