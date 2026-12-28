package com.thon.chey.screen;

import com.badlogic.gdx.Gdx;
import com.thon.chey.Main;
import com.thon.chey.entity.Player;
import com.thon.chey.map.GameMap;
import com.thon.chey.map.SortedDrawable;
import com.thon.chey.ui.Fonts;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.ExtendViewport;

/**
 * Shared base screen for every playable map: manages camera, viewport, Tiled map rendering,
 * player movement, ESC-to-menu handling, and resource cleanup.
 *
 * To add a new map/chapter, create a subclass that supplies its .tmx path and spawn position,
 * then override the scene hooks as needed.
 */
public abstract class BaseGameScreen implements Screen {

    // Minimum area of the map the camera shows. Wider windows reveal more of the map.
    protected static final float VIEW_W = 640f;
    protected static final float VIEW_H = VIEW_W * 640f / 960f;
    // DEBUG HITBOXES: set to false before releasing/submitting the finished game
    private static final boolean DEBUG_HITBOX_KEY_ENABLED = true;

    protected final Main game;
    protected final OrthographicCamera camera = new OrthographicCamera();
    protected final ExtendViewport viewport = new ExtendViewport(VIEW_W, VIEW_H, camera);
    protected final GameMap map;
    protected final Player player;
    protected final BitmapFont textFont;
    protected final GlyphLayout layout = new GlyphLayout();
    private final Array<SortedDrawable> extras = new Array<>();
    private ShapeRenderer debugShapes;
    private boolean showDebugHitboxes = false;

    protected boolean cameraLockedToPlayer = true;

    protected BaseGameScreen(Main game, String mapFile, float startX, float startY) {
        this.game = game;
        this.map = createMap(mapFile);
        this.player = new Player(startX, startY);
        this.textFont = Fonts.load("fonts/button.ttf", 14, Color.WHITE, 1.5f, Color.BLACK);
        snapCameraTo(player.getX(), player.getY());
    }

    /** Creates the map instance for this screen. Subclasses can override to return a specialized GameMap. */
    protected GameMap createMap(String mapFile) {
        return new GameMap(mapFile, game.batch);
    }

    @Override
    public void show() {
        Gdx.input.setInputProcessor(null);
    }

    @Override
    public final void render(float delta) {
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            onEscapePressed();
            return;
        }
        if (DEBUG_HITBOX_KEY_ENABLED && Gdx.input.isKeyJustPressed(Input.Keys.F3)) {
            showDebugHitboxes = !showDebugHitboxes;
        }

        float rawDelta = Math.max(0f, delta);
        float clampedDelta = Math.min(delta, 1 / 30f); // avoids a big jump if the window freezes briefly

        if (!updateScene(clampedDelta, rawDelta)) {
            return; // subclass switched screens
        }

        updateCamera(clampedDelta);

        ScreenUtils.clear(0.05f, 0.07f, 0.05f, 1f);
        viewport.apply();
        extras.clear();
        collectDrawables(extras);
        map.render(camera, extras);
        if (showDebugHitboxes) {
            drawDebugHitboxes();
        }

        drawWorldOverlay();
        drawUiOverlay();
    }

    /**
     * Updates scene-specific gameplay for this map.
     *
     * @param delta    clamped frame delta (safe for movement & animation)
     * @param rawDelta unclamped non-negative frame delta (useful for real-time countdown timers)
     * @return false if the screen switched during update (skips rendering this disposed screen)
     */
    protected abstract boolean updateScene(float delta, float rawDelta);

    /** Called when ESC is pressed. Defaults to returning to the main menu. */
    protected void onEscapePressed() {
        game.switchScreen(new MainMenuScreen(game));
    }

    /** Reads WASD / Arrow keys (and optional Shift sprint) and moves the player on the map. */
    protected void updatePlayerMovement(float delta, boolean allowSprint) {
        float moveX = 0f, moveY = 0f;
        if (Gdx.input.isKeyPressed(Input.Keys.LEFT) || Gdx.input.isKeyPressed(Input.Keys.A)) moveX -= 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.RIGHT) || Gdx.input.isKeyPressed(Input.Keys.D)) moveX += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.UP) || Gdx.input.isKeyPressed(Input.Keys.W)) moveY += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.DOWN) || Gdx.input.isKeyPressed(Input.Keys.S)) moveY -= 1f;
        boolean running = allowSprint
                && (Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
                || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT));
        player.update(delta, moveX, moveY, map, running);
    }

    /** Adds all dynamic entities to be Y-sorted alongside trees, fences, and buildings. */
    protected void collectDrawables(Array<SortedDrawable> drawables) {
        drawables.add(player);
    }

    /** Updates camera position each frame. Defaults to following the player smoothly or locked. */
    protected void updateCamera(float delta) {
        smoothFollowCamera(player.getX(), player.getY(), delta);
    }

    protected void snapCameraTo(float targetX, float targetY) {
        camera.position.set(
                clampCameraAxis(targetX, viewport.getWorldWidth(), map.getWidth()),
                clampCameraAxis(targetY, viewport.getWorldHeight(), map.getHeight()),
                0f);
        camera.update();
    }

    protected void smoothFollowCamera(float targetX, float targetY, float delta) {
        float viewWidth = viewport.getWorldWidth();
        float viewHeight = viewport.getWorldHeight();
        float clampedX = clampCameraAxis(targetX, viewWidth, map.getWidth());
        float clampedY = clampCameraAxis(targetY, viewHeight, map.getHeight());
        if (cameraLockedToPlayer) {
            camera.position.set(clampedX, clampedY, 0f);
        } else {
            float alpha = 1f - (float) Math.exp(-5f * delta);
            camera.position.x = clampCameraAxis(MathUtils.lerp(camera.position.x, clampedX, alpha),
                    viewWidth, map.getWidth());
            camera.position.y = clampCameraAxis(MathUtils.lerp(camera.position.y, clampedY, alpha),
                    viewHeight, map.getHeight());
            if (Math.abs(camera.position.x - clampedX) < 0.5f && Math.abs(camera.position.y - clampedY) < 0.5f) {
                camera.position.set(clampedX, clampedY, 0f);
                cameraLockedToPlayer = true;
            }
        }
        camera.update();
    }

    protected static float clampCameraAxis(float target, float viewSize, float mapSize) {
        if (mapSize <= viewSize) return mapSize / 2f;
        return MathUtils.clamp(target, viewSize / 2f, mapSize - viewSize / 2f);
    }

    // DEBUG HITBOXES: draws map colliders and player feet hitbox when F3 is active
    private void drawDebugHitboxes() {
        if (debugShapes == null) debugShapes = new ShapeRenderer();
        debugShapes.setProjectionMatrix(camera.combined);
        debugShapes.begin(ShapeRenderer.ShapeType.Line);
        map.renderDebug(camera, debugShapes);
        Rectangle pb = player.getBounds();
        debugShapes.setColor(Color.CYAN); // Cyan = player feet hitbox
        debugShapes.rect(pb.x, pb.y, pb.width, pb.height);
        debugShapes.end();
    }

    /** Optional hook for drawing world-space overlays (e.g., [E] prompts above objects). */
    protected void drawWorldOverlay() { }

    /** Optional hook for drawing screen-space UI (e.g., stamina bar, dialogue box). */
    protected void drawUiOverlay() { }

    /** Optional hook to dispose scene-specific resources (NPCs, managers, HUD widgets). */
    protected void disposeScene() { }

    @Override
    public void resize(int width, int height) {
        viewport.update(width, height);
    }

    @Override public void hide() { }
    @Override public void pause() { }
    @Override public void resume() { }

    @Override
    public final void dispose() {
        disposeScene();
        if (debugShapes != null) debugShapes.dispose();
        map.dispose();
        player.dispose();
        textFont.dispose();
    }
}
