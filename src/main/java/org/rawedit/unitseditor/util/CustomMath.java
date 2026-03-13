package org.rawedit.unitseditor.util;

import org.apache.commons.math3.complex.Quaternion;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer.vertice.Vertice;

import java.util.Random;

public final class CustomMath {

    /**
     * Get a random float with given bounds [origin, bounds) safely. Normally any random generator crashes if the origin
     * is greater or equal to bounds. This is okay behavior, but in some cases you want to specifically allow the origin
     * to be greater or equal to the bounds.
     *
     * @param random The random source
     * @param origin The lower bound
     * @param bounds The upper bound
     *
     * @return A random number between [origin, bounds). If origin is greater or equal to bounds the method will return
     *         origin.
     */
    public static float sRndFloat(Random random, float origin, float bounds) {
        if (origin >= bounds) return origin;
        return random.nextFloat(origin, bounds);
    }

    // ──────────────
    // Matrix Math ──
    // ──────────────

    public static double[][] multiplyMatrices(double[][] firstMatrix, double[][] secondMatrix) {
        double[][] result = new double[firstMatrix.length][secondMatrix[0].length];

        for (int row = 0; row < result.length; row++) {
            for (int col = 0; col < result[row].length; col++) {
                result[row][col] = multiplyMatricesCell(firstMatrix, secondMatrix, row, col);
            }
        }

        return result;
    }

    public static double multiplyMatricesCell(double[][] firstMatrix, double[][] secondMatrix, int row, int col) {
        double cell = 0;
        for (int i = 0; i < secondMatrix.length; i++) {
            cell += firstMatrix[row][i] * secondMatrix[i][col];
        }
        return cell;
    }

    public static Quaternion matrixToQuaternion(double[][] r) {
        final double m00 = r[0][0];
        final double m10 = r[1][0];
        final double m20 = r[2][0];
        final double m01 = r[0][1];
        final double m11 = r[1][1];
        final double m21 = r[2][1];
        final double m02 = r[0][2];
        final double m12 = r[1][2];
        final double m22 = r[2][2];

        double tr = m00 + m11 + m22;

        Quaternion q = null;

        if (tr > 0) {
            double S = Math.sqrt(tr + 1.0) * 2;
            q = new Quaternion(0.25f * S, new double[]{(m21 - m12) / S, (m02 - m20) / S, (m10 - m01) / S});
        } else if ((m00 > m11) & (m00 > m22)) {
            double S = Math.sqrt(1.0 + m00 - m11 - m22) * 2;
            q = new Quaternion((m21 - m12) / S, new double[]{0.25f * S, (m01 + m10) / S, (m02 + m20) / S});
        } else if (m11 > m22) {
            double S = Math.sqrt(1.0 + m11 - m00 - m22) * 2; //
            q = new Quaternion((m02 - m20) / S, new double[]{(m01 + m10) / S, 0.25f * S, (m12 + m21) / S});
        } else {
            double S = Math.sqrt(1.0 + m22 - m00 - m11) * 2; //
            q = new Quaternion((m10 - m01) / S, new double[]{(m02 + m20) / S, (m12 + m21) / S, 0.25f * S});
        }

        return q;
    }

    public static Vertice multiplyMatrixByVector(double[][] matrix, Vertice v) {
        Vertice nV = new Vertice();
        nV.setX(matrix[0][0] * v.getX() + matrix[1][0] * v.getY() + matrix[2][0] * v.getZ());
        nV.setY(matrix[0][1] * v.getX() + matrix[1][1] * v.getY() + matrix[2][1] * v.getZ());
        nV.setZ(matrix[0][2] * v.getX() + matrix[1][2] * v.getY() + matrix[2][2] * v.getZ());
        return nV;
    }

    // ──────────────────
    // Quaternion Math ──
    // ──────────────────

    public static double[] quaternionToEuler(Quaternion q1) {
        double sqw = q1.getQ0() * q1.getQ0();
        double sqx = q1.getQ1() * q1.getQ1();
        double sqy = q1.getQ2() * q1.getQ2();
        double sqz = q1.getQ3() * q1.getQ3();

        double[] euler = new double[3];
        euler[1] = Math.atan2(2.0 * (q1.getQ1() * q1.getQ2() + q1.getQ3() * q1.getQ0()), (sqx - sqy - sqz + sqw));
        euler[0] = Math.atan2(2.0 * (q1.getQ2() * q1.getQ3() + q1.getQ1() * q1.getQ0()), (-sqx - sqy + sqz + sqw));
        euler[2] = Math.asin(-2.0 * (q1.getQ1() * q1.getQ3() - q1.getQ2() * q1.getQ0()) / (sqx + sqy + sqz + sqw));

        return euler;
    }

    /**
     * Wraps a value to a range. The returning values will always between the defined boundaries and wraps around when
     * the value is outside the range.
     *
     * @param in  The value to wrap.
     * @param min The minimum value of the range (inclusive).
     * @param max The maximum value of the range (exclusive).
     *
     * @return The wrapped value from [min, max).
     */
    public static int wrap(int in, int min, int max) {
        if (in < min) {
            return in + max;
        }
        return in % max;
    }

    /**
     * Wraps a value to a range. The returning values will always between the defined boundaries and wraps around when
     * the value is outside the range.
     *
     * @param in  The value to wrap.
     * @param min The minimum value of the range (inclusive).
     * @param max The maximum value of the range (exclusive).
     *
     * @return The wrapped value from [min, max).
     */
    public static double wrap(double in, double min, double max) {
        if (in < min) {
            return in + max;
        }
        return in % max;
    }

    public static double clamp(double min, double val, double max) {
        return Math.max(min, Math.min(max, val));
    }

    public static double round(double val, int decimals) {
        double factor = Math.pow(10, decimals);
        return Math.round(val * factor) / factor;
    }

    // ─────────────────────
    // Marked for Removal ──
    // ─────────────────────

    @Deprecated
    public static float ClampRange(float in, float max, float min) {
        if (in > max) {
            return in - max;
        } else if (in < min) {
            return in - min;
        } else {
            return in;
        }
    }
}
