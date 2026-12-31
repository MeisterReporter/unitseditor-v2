package org.rawedit.unitseditor.petroglyph.files.tec;

import java.util.List;

/**
 * Evaluates a camera path at any time as the game does: splines, arcs and orbits around the look-at point, holds and
 * easing. Ported from the movie mode of <i>EaW Advanced</i>.
 */
public final class TecPath {

    private final TecFile file;

    public TecPath(TecFile file) {
        this.file = file;
    }

    /**
     * The position of the camera at a time in steps.
     */
    public double[] camera(double time) {
        return point(file.keys(TecFile.Track.CAMERA), time, target(time));
    }

    /**
     * The point the camera looks at.
     */
    public double[] target(double time) {
        return point(file.keys(TecFile.Track.TARGET), time, null);
    }

    private static int segment(List<TecKey> keys, double time) {
        int segment = 0;
        while (segment + 1 < keys.size() && time >= keys.get(segment + 1).time()) {
            segment++;
        }
        return segment;
    }

    private static double[] point(List<TecKey> keys, double time, double[] around) {
        if (keys.isEmpty()) {
            return new double[3];
        }
        int segment = segment(keys, time);
        TecKey from = keys.get(segment);
        double[] p0 = from.point();
        if (segment + 1 >= keys.size() || from.mode() == TecKey.Mode.HOLD) {
            return p0; // a hold one step before the next key is a hard cut
        }
        TecKey to = keys.get(segment + 1);
        double[] p1 = to.point();
        double u = ease(time, from, to);
        double[] result = new double[3];
        if (from.mode() == TecKey.Mode.ORBIT && around != null) {
            double period = Math.max(from.getInt(TecKey.ORBIT_PERIOD), 1);
            double angle = (time - from.time()) % period / period * 2 * Math.PI
                    * (from.getBoolean(TecKey.ORBIT_REVERSE) ? -1 : 1);
            double x = p0[0] - around[0];
            double y = p0[1] - around[1];
            result[0] = around[0] + x * Math.cos(angle) - y * Math.sin(angle);
            result[1] = around[1] + x * Math.sin(angle) + y * Math.cos(angle);
            result[2] = p0[2];
            return result;
        }
        if (from.mode() == TecKey.Mode.ARC && around != null && arc(p0, p1, around, u, result)) {
            return result;
        }
        // Kochanek-Bartels spline; neighbours across a cut do not count
        double[] before = segment > 0 && keys.get(segment - 1).mode() != TecKey.Mode.HOLD
                ? keys.get(segment - 1).point() : p0;
        double[] after = segment + 2 < keys.size() && to.mode() != TecKey.Mode.HOLD
                ? keys.get(segment + 2).point() : p1;
        double u2 = u * u;
        double u3 = u2 * u;
        for (int i = 0; i < 3; i++) {
            double m0 = tangent(from, p0[i] - before[i], p1[i] - p0[i], 1);
            double m1 = tangent(to, p1[i] - p0[i], after[i] - p1[i], -1);
            result[i] = p0[i] * (2 * u3 - 3 * u2 + 1) + m0 * (u3 - 2 * u2 + u)
                    + p1[i] * (-2 * u3 + 3 * u2) + m1 * (u3 - u2);
        }
        return result;
    }

    /**
     * Interpolates direction and distance to the look-at point.
     */
    private static boolean arc(double[] p0, double[] p1, double[] around, double u, double[] result) {
        double l0 = 0, l1 = 0, dot = 0;
        for (int i = 0; i < 3; i++) {
            double a = p0[i] - around[i];
            double b = p1[i] - around[i];
            l0 += a * a;
            l1 += b * b;
            dot += a * b;
        }
        l0 = Math.sqrt(l0);
        l1 = Math.sqrt(l1);
        if (l0 < 1e-3 || l1 < 1e-3) {
            return false;
        }
        double theta = Math.acos(Math.max(-1, Math.min(1, dot / (l0 * l1))));
        double sine = Math.sin(theta);
        double w0 = sine > 1e-4 ? Math.sin((1 - u) * theta) / sine : 1 - u;
        double w1 = sine > 1e-4 ? Math.sin(u * theta) / sine : u;
        double length = l0 + (l1 - l0) * u;
        for (int i = 0; i < 3; i++) {
            result[i] = around[i] + ((p0[i] - around[i]) / l0 * w0 + (p1[i] - around[i]) / l1 * w1) * length;
        }
        return true;
    }

    /**
     * @param side 1 for the outgoing tangent of a key, -1 for the incoming one
     */
    private static double tangent(TecKey key, double previous, double next, int side) {
        double tension = 1 - key.getFloat(TecKey.TENSION);
        double continuity = key.getFloat(TecKey.CONTINUITY) * side;
        double bias = key.getFloat(TecKey.BIAS);
        return previous * tension * (1 + continuity) * (1 + bias) / 2
                + next * tension * (1 - continuity) * (1 - bias) / 2;
    }

    /**
     * The progress between two keys, accelerating and braking by the easing of the keys.
     */
    private static double ease(double time, TecKey from, TecKey to) {
        double u = Math.max(0, Math.min(1, (time - from.time()) / Math.max(to.time() - from.time(), 1)));
        double a = Math.max(from.getFloat(TecKey.EASE_OUT), 0);
        double b = Math.max(to.getFloat(TecKey.EASE_IN), 0);
        double sum = a + b;
        if (sum <= 0) {
            return u;
        }
        if (sum > 1) {
            a /= sum;
            b /= sum;
        }
        double k = 1 / (2 - a - b);
        if (u < a) {
            return k / a * u * u;
        }
        if (u < 1 - b) {
            return k * (2 * u - a);
        }
        double rest = 1 - u;
        return b == 0 ? 1 : 1 - k / b * rest * rest;
    }

    /**
     * Field of view or roll in degrees.
     */
    public double value(TecFile.Track track, double time, double fallback) {
        List<TecKey> keys = file.keys(track);
        if (keys.isEmpty()) {
            return fallback;
        }
        int segment = segment(keys, time);
        TecKey from = keys.get(segment);
        double value = from.getFloat(TecKey.VALUE);
        if (segment + 1 >= keys.size() || from.mode() == TecKey.Mode.HOLD || time <= from.time()) {
            return value;
        }
        TecKey to = keys.get(segment + 1);
        return value + (to.getFloat(TecKey.VALUE) - value) * ease(time, from, to);
    }
}
