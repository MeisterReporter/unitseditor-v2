package org.rawedit.unitseditor.petroglyph.files.alamo.model.file;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunk;

/**
 * A bone of a model's skeleton. Chunk ID: 0x00000202
 * <p>
 * The transform is relative to the parent bone.
 */
public class Bone {

    /**
     * How a bone turns towards the camera or a light.
     */
    public enum Billboard {
        NONE, PARALLEL, FACE, Z_VIEW, Z_LIGHT, Z_WIND, SUN_GLOW, SUN;

        public static Billboard fromId(int id) {
            return id >= 0 && id < values().length ? values()[id] : NONE;
        }
    }

    private final AlamoObjectFile modelRef;

    private AlamoChunk chunk;
    private String name;
    private int parentIndex = -1;
    private boolean visible = true;
    private int billboard = 0;

    /**
     * The transform as stored: three rows of four numbers, the translation is the last column.
     */
    private float[] matrix = {
            1, 0, 0, 0,
            0, 1, 0, 0,
            0, 0, 1, 0
    };

    public Bone(String name, AlamoObjectFile modelRef) {
        this.name = name;
        this.modelRef = modelRef;
    }

    /**
     * The chunk the bone was read from, or null for a new one.
     */
    public AlamoChunk getChunk() {
        return chunk;
    }

    public void setChunk(AlamoChunk chunk) {
        this.chunk = chunk;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    /**
     * Index of the parent bone. -1 for the root, which is the first bone.
     */
    public int getParentIndex() {
        return parentIndex;
    }

    public void setParentIndex(int parentIndex) {
        this.parentIndex = parentIndex;
    }

    public boolean isVisible() {
        return visible;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    /**
     * Number of the {@link Billboard} mode.
     */
    public int getBillboard() {
        return billboard;
    }

    public void setBillboard(int billboard) {
        this.billboard = billboard;
    }

    // ------------
    // Transform --
    // ------------

    /**
     * The transform as stored, see {@link #matrix}. The array must not be modified.
     */
    public float[] getMatrix() {
        return matrix;
    }

    public void setMatrix(float[] matrix) {
        if (matrix.length != 12) throw new IllegalArgumentException("A bone matrix has 12 numbers");
        this.matrix = matrix;
    }

    public double getX() {
        return matrix[3];
    }

    public double getY() {
        return matrix[7];
    }

    public double getZ() {
        return matrix[11];
    }

    /**
     * The transform relative to the parent bone.
     */
    public Matrix4f getLocalTransform() {
        // JOML names the elements by column first
        return new Matrix4f(
                matrix[0], matrix[4], matrix[8], 0,
                matrix[1], matrix[5], matrix[9], 0,
                matrix[2], matrix[6], matrix[10], 0,
                matrix[3], matrix[7], matrix[11], 1
        );
    }

    /**
     * The transform relative to the model, in the pose the model was made in.
     */
    public Matrix4f getWorldTransform() {
        Matrix4f transform = getLocalTransform();
        int parent = parentIndex;
        // The count guards against a damaged file whose bones are each other's parents
        for (int i = 0; i < modelRef.getBones().size(); i++) {
            if (parent < 0 || parent >= modelRef.getBones().size()) break;
            Bone bone = modelRef.getBones().get(parent);
            transform = bone.getLocalTransform().mul(transform);
            parent = bone.getParentIndex();
        }
        return transform;
    }

    /**
     * The rotation in degrees around X, Y and Z, applied in that order (Z is the outermost one).
     */
    public Vector3f getRotation() {
        Matrix3f rotation = getLocalTransform().get3x3(new Matrix3f());
        Vector3f scale = getScale();
        if (scale.x() == 0 || scale.y() == 0 || scale.z() == 0) return new Vector3f();
        rotation.scale(1 / scale.x(), 1 / scale.y(), 1 / scale.z());
        Vector3f angles = rotation.getEulerAnglesZYX(new Vector3f());
        return angles.mul((float) (180 / Math.PI));
    }

    /**
     * The scale of the three axes. A mirrored bone has a negative scale on X.
     */
    public Vector3f getScale() {
        Matrix3f linear = getLocalTransform().get3x3(new Matrix3f());
        Vector3f scale = linear.getScale(new Vector3f());
        if (linear.determinant() < 0) scale.x = -scale.x;
        return scale;
    }

    /**
     * Makes a matrix in the layout of {@link #getMatrix()}.
     *
     * @param rotation rotation in degrees, see {@link #getRotation()}
     */
    public static float[] matrixOf(Vector3f translation, Vector3f rotation, Vector3f scale) {
        Matrix4f m = new Matrix4f()
                .translation(translation)
                .rotateZYX((float) Math.toRadians(rotation.z()), (float) Math.toRadians(rotation.y()),
                        (float) Math.toRadians(rotation.x()))
                .scale(scale);
        return new float[]{
                m.m00(), m.m10(), m.m20(), m.m30(),
                m.m01(), m.m11(), m.m21(), m.m31(),
                m.m02(), m.m12(), m.m22(), m.m32()
        };
    }

    /**
     * The transform as a 4x4 matrix in [row][column] order.
     */
    public double[][] getRotationMatrix() {
        double[][] result = new double[4][4];
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 4; column++) {
                result[row][column] = matrix[row * 4 + column];
            }
        }
        result[3][3] = 1;
        return result;
    }

    @Override
    public String toString() {
        return "Bone [name=" + name + "]";
    }
}
