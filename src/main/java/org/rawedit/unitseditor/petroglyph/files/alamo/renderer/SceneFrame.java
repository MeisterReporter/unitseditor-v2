package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEngineParameter;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEngineValues;
import org.rawedit.unitseditor.petroglyph.files.fx.FxLighting;

/**
 * Everything that is the same for all objects of a picture: camera, lights and time, for the effects of the game as
 * well as for the built-in shaders.
 * <p>
 * Models, particles and lights are in the space of the game, a right-handed one with Z up. The built-in shaders and the
 * {@link Camera} use Y up, see {@link #GAME_TO_VIEWER}.
 */
public final class SceneFrame {

    /** Turns the game's space (Z up) into the one of the camera (Y up): (x, y, z) becomes (x, z, -y). */
    public static final Matrix4fc GAME_TO_VIEWER = new Matrix4f(
            1, 0, 0, 0,
            0, 0, -1, 0,
            0, 1, 0, 0,
            0, 0, 0, 1);

    private static final float SHADOW_EXTRUSION = 200f;

    private final int width;
    private final int height;
    private final float time;
    private final FxLighting lighting;
    private final Camera camera;
    private final Matrix4f projection;

    // In the game's space
    private final Matrix4f view;
    private final Matrix4f viewProjection;
    private final Vector3f eye;
    private final Vector3f right;
    private final Vector3f up;

    private final FxEngineValues engine = new FxEngineValues();
    private final float[] scratch = new float[16];

    /**
     * @param teamColor colour of the player, or {@code null} to use the one in the material
     */
    SceneFrame(Camera camera, int width, int height, double time, FxLighting lighting, Vector4f teamColor) {
        this.camera = camera;
        this.width = width;
        this.height = height;
        this.time = (float) time;
        this.lighting = lighting;
        this.projection = camera.getProjection(width, height, false);

        view = new Matrix4f(camera.getViewMatrix()).mul(GAME_TO_VIEWER);
        Matrix4f effectProjection = camera.getProjection(width, height, true);
        viewProjection = new Matrix4f(effectProjection).mul(view);
        Matrix4f viewInverse = view.invertAffine(new Matrix4f());
        eye = viewInverse.getTranslation(new Vector3f());
        right = viewInverse.getColumn(0, new Vector3f());
        up = viewInverse.getColumn(1, new Vector3f());

        set(FxEngineParameter.VIEW, view);
        set(FxEngineParameter.PROJECTION, effectProjection);
        set(FxEngineParameter.VIEWPROJECTION, viewProjection);
        set(FxEngineParameter.VIEWINVERSE, viewInverse);
        engine.set(FxEngineParameter.EYE_POSITION, eye.x, eye.y, eye.z, 1f);
        engine.set(FxEngineParameter.RESOLUTION_CONSTANTS, width, height, 0.5f / width, 0.5f / height);
        engine.set(FxEngineParameter.TIME, this.time);
        engine.set(FxEngineParameter.LIGHT_SCALE, 1f, 1f, 1f, 1f);
        engine.set(FxEngineParameter.SHADOW_EXTRUSION_DISTANCE, SHADOW_EXTRUSION);
        if (teamColor != null) {
            engine.set(FxEngineParameter.COLORIZATION, teamColor.x, teamColor.y, teamColor.z, teamColor.w);
        }
        lighting.apply(engine);
        setObject(new Matrix4f());
    }

    /** Column by column with column vectors is the same as Direct3D's row by row with row vectors. */
    private void set(FxEngineParameter parameter, Matrix4f matrix) {
        engine.set(parameter, matrix.get(scratch));
    }

    /**
     * Sets the object the next draws belong to.
     *
     * @param world from the object's to the game's space
     */
    public void setObject(Matrix4f world) {
        Matrix4f worldView = new Matrix4f(view).mul(world);
        Matrix4f worldInverse = world.invertAffine(new Matrix4f());
        set(FxEngineParameter.WORLD, world);
        set(FxEngineParameter.WORLDINVERSE, worldInverse);
        set(FxEngineParameter.WORLDVIEW, worldView);
        set(FxEngineParameter.WORLDVIEWINVERSE, worldView.invertAffine(new Matrix4f()));
        set(FxEngineParameter.WORLDVIEWPROJECTION, new Matrix4f(viewProjection).mul(world));

        Vector3f objectEye = worldInverse.transformPosition(eye, new Vector3f());
        engine.set(FxEngineParameter.EYE_OBJ_POSITION, objectEye.x, objectEye.y, objectEye.z, 1f);
        FxEngineParameter[] vectors = {FxEngineParameter.DIR_LIGHT_OBJ_VEC_0, FxEngineParameter.DIR_LIGHT_OBJ_VEC_1,
                FxEngineParameter.DIR_LIGHT_OBJ_VEC_2};
        for (int i = 0; i < vectors.length; i++) {
            Vector3f direction = worldInverse.transformDirection(new Vector3f(lighting.getDirection(i)));
            if (direction.lengthSquared() > 0f) {
                direction.normalize();
            }
            engine.set(vectors[i], direction.x, direction.y, direction.z, 0f);
        }
    }

    /**
     * Sets the uniforms all built-in shaders share. The shader has to be bound.
     */
    public void applyTo(ShaderProgram shader, Matrix4f world) {
        float[] sun = lighting.getDirection(0);
        Vector3f light = GAME_TO_VIEWER.transformDirection(new Vector3f(sun)).mul(10000f);
        shader.setUniform("projection", projection);
        shader.setUniform("view", camera.getViewMatrix());
        shader.setUniform("model", new Matrix4f(GAME_TO_VIEWER).mul(world));
        shader.setUniform("lightPos", light);
        shader.setUniform("viewPos", camera.getPosition());
        // The built-in shaders double their light, as the effects of the game do
        shader.setUniform("lightColor", new Vector3f(0.6f, 0.6f, 0.6f));
        shader.setUniform("time", time);
        float[] team = engine.get(FxEngineParameter.COLORIZATION);
        if (team != null) {
            shader.setUniform("Colorization", new Vector4f(team));
        }
    }

    /** The values effects read, for the object last set. */
    public FxEngineValues getEngine() {
        return engine;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    /** Position of the camera in the game's space. */
    public Vector3f getEye() {
        return eye;
    }

    /** Direction to the right of the picture in the game's space. */
    public Vector3f getRight() {
        return right;
    }

    /** Direction to the top of the picture in the game's space. */
    public Vector3f getUp() {
        return up;
    }

    /** Direction towards the sun in the game's space. */
    public Vector3f getSun() {
        return new Vector3f(lighting.getDirection(0));
    }
}
