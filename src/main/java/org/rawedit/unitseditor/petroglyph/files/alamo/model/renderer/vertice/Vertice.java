package org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer.vertice;

/**
 * Simple 3D vertex container used by the ALO -> OpenGL conversion pipeline. Holds X/Y/Z coordinates as double precision
 * values and provides basic accessors and mutators.
 * <p>
 * This class is intentionally minimal: it stores raw vertex coordinates and offers convenience methods to read/write
 * components by index.
 */
public class Vertice {

    private double x = 0;
    private double y = 0;
    private double z = 0;

    /**
     * Creates a vertex with the specified coordinates.
     *
     * @param x X coordinate
     * @param y Y coordinate
     * @param z Z coordinate
     */
    public Vertice(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /**
     * Default constructor. Coordinates are initialized to 0.
     */
    public Vertice() {

    }

    /**
     * Returns the X coordinate.
     *
     * @return X coordinate
     */
    public double getX() {
        return x;
    }

    /**
     * Sets the X coordinate.
     *
     * @param x new X coordinate
     */
    public void setX(double x) {
        this.x = x;
    }

    /**
     * Returns the Y coordinate.
     *
     * @return Y coordinate
     */
    public double getY() {
        return y;
    }

    /**
     * Sets the Y coordinate.
     *
     * @param y new Y coordinate
     */
    public void setY(double y) {
        this.y = y;
    }

    /**
     * Returns the Z coordinate.
     *
     * @return Z coordinate
     */
    public double getZ() {
        return z;
    }

    /**
     * Sets the Z coordinate.
     *
     * @param z new Z coordinate
     */
    public void setZ(double z) {
        this.z = z;
    }

    /**
     * Returns the component at the given index (0 = x, 1 = y, 2 = z). If the index is out of range the method returns
     * 0.
     *
     * @param i component index
     *
     * @return component value or 0 for invalid index
     */
    public double get(int i) {
        switch (i) {
            case 0:
                return this.x;
            case 1:
                return this.y;
            case 2:
                return this.z;

            default:
                return 0;
        }
    }

    /**
     * Sets the component at the given index (0 = x, 1 = y, 2 = z). Out of range indices are ignored.
     *
     * @param i   component index
     * @param val new value
     */
    public void set(int i, double val) {
        switch (i) {
            case 0:
                this.x = val;
                break;
            case 1:
                this.y = val;
                break;
            case 2:
                this.z = val;
                break;

            default:
                break;
        }
    }

    @Override
    public String toString() {
        return "Vertice [x=" + x + ", y=" + y + ", z=" + z + "]";
    }

}
