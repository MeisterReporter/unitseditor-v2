package org.rawedit.unitseditor.hardpoints;

public class Rotator {

    private double rotationX = 0.0f;
    private double rotationY = 0.0f;
    private double rotationZ = 0.0f;

    public Rotator() {
    }

    public Rotator(double x, double y, double z) {
        this.rotationX = x;
        this.rotationY = y;
        this.rotationZ = z;
    }

    public double getRotationX() {
        return rotationX;
    }

    public void setRotationX(double rotationX) {
        this.rotationX = rotationX;
    }

    public double getRotationY() {
        return rotationY;
    }

    public void setRotationY(double rotationY) {
        this.rotationY = rotationY;
    }

    public double getRotationZ() {
        return rotationZ;
    }

    public void setRotationZ(double rotationZ) {
        this.rotationZ = rotationZ;
    }

    @Override
    public String toString() {
        return rotationX + ", " + rotationY + ", " + rotationZ;
    }
}
