package com.thon.chey;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.ExtendViewport;

/** The screen you reach after clicking NEW GAME: the map with Thon Chey on it. */
public class GameScreen implements Screen {

    // ======================= THINGS YOU CAN CHANGE =======================
    private static final String MAP_FILE = "tilemaps/maps/mlu-sla.tmx";
    // Where Thon Chey enters (in map pixels, (0,0) = bottom-left): top-left corner of the dirt road.
    private static final float START_X = 48f;
    private static final float START_Y = 620f;
    // How far Thon Chey auto-runs from the top-left corner after Setthi stops before player takes control.
    private static final float INTRO_RUN_DISTANCE = 120f;
    // How much of the map the camera shows. Smaller numbers = more zoomed in.
    // Keep the 3:2 shape, because the window is 960 x 640.
    private static final float VIEW_W = 640f;
    private static final float VIEW_H = VIEW_W * 640f / 960f;
    // ======================================================================

    private final Main game;
    private final OrthographicCamera camera = new OrthographicCamera();
    private final ExtendViewport viewport = new ExtendViewport(VIEW_W, VIEW_H, camera);
    private final GameMap map;
    private final Player player;
    private final SetthiHorseNpc setthi;
    private final Array<SortedDrawable> extras = new Array<>();   // things drawn together with the trees
    private final BitmapFont textFont;
    private final GlyphLayout layout = new GlyphLayout();
    private boolean playerAppeared = false;
    private boolean playerControllable = false;
    private boolean cameraLockedToPlayer = false;

    public GameScreen(Main game) {
        this.game = game;
        this.map = new GameMap(MAP_FILE, game.batch);
        this.player = new Player(START_X, START_Y);
        this.setthi = new SetthiHorseNpc();
        this.extras.add(setthi);
        this.textFont = Fonts.load("fonts/button.ttf", 14, Color.WHITE, 1.5f, Color.BLACK);
        snapCameraTo(setthi.getX(), setthi.getY());
    }

    @Override
    public void show() {
        Gdx.input.setInputProcessor(null);
    }

    @Override
    public void render(float delta) {
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            game.switchScreen(new MainMenuScreen(game));   // back to the menu
            return;
        }
        delta = Math.min(delta, 1 / 30f);   // avoids a big jump if the window freezes for a moment

        // 1) update NPC and reveal Thon Chey after Setthi stops at the separate way
        setthi.update(delta);
        if (!playerAppeared && setthi.hasStopped()) {
            playerAppeared = true;
            extras.add(player);
        }

        // 2) auto-run Thon Chey a short distance onto the road, then stop immediately for player control
        if (playerAppeared) {
            if (!playerControllable) {
                player.update(delta, 1f, -1f, map);
                if (Vector2.dst(START_X, START_Y, player.getX(), player.getY()) >= INTRO_RUN_DISTANCE) {
                    playerControllable = true;
                    player.update(0f, 0f, 0f, map);
                }
            } else {
                float moveX = 0f, moveY = 0f;
                if (Gdx.input.isKeyPressed(Input.Keys.LEFT) || Gdx.input.isKeyPressed(Input.Keys.A)) moveX -= 1f;
                if (Gdx.input.isKeyPressed(Input.Keys.RIGHT) || Gdx.input.isKeyPressed(Input.Keys.D)) moveX += 1f;
                if (Gdx.input.isKeyPressed(Input.Keys.UP) || Gdx.input.isKeyPressed(Input.Keys.W)) moveY += 1f;
                if (Gdx.input.isKeyPressed(Input.Keys.DOWN) || Gdx.input.isKeyPressed(Input.Keys.S)) moveY -= 1f;
                player.update(delta, moveX, moveY, map);
            }
        }
        updateCamera(delta);

        // 3) draw
        ScreenUtils.clear(0.05f, 0.07f, 0.05f, 1f);
        viewport.apply();
        map.render(camera, extras);
        drawTexts();
    }

    private void snapCameraTo(float targetX, float targetY) {
        camera.position.set(
                follow(targetX, VIEW_W, map.getWidth()),
                follow(targetY, VIEW_H, map.getHeight()),
                0f);
        camera.update();
    }

    /** Follows Setthi before Thon Chey appears, then smoothly transitions to follow Thon Chey. */
    private void updateCamera(float delta) {
        if (!playerAppeared) {
            snapCameraTo(setthi.getX(), setthi.getY());
            return;
        }

        float targetX = follow(player.getX(), VIEW_W, map.getWidth());
        float targetY = follow(player.getY(), VIEW_H, map.getHeight());
        if (cameraLockedToPlayer) {
            camera.position.set(targetX, targetY, 0f);
        } else {
            float alpha = 1f - (float) Math.exp(-5f * delta);
            camera.position.x = MathUtils.lerp(camera.position.x, targetX, alpha);
            camera.position.y = MathUtils.lerp(camera.position.y, targetY, alpha);
            if (Math.abs(camera.position.x - targetX) < 0.5f && Math.abs(camera.position.y - targetY) < 0.5f) {
                camera.position.set(targetX, targetY, 0f);
                cameraLockedToPlayer = true;
            }
        }
        camera.update();
    }

    private static float follow(float target, float viewSize, float mapSize) {
        if (mapSize <= viewSize) return mapSize / 2f;
        return MathUtils.clamp(target, viewSize / 2f, mapSize - viewSize / 2f);
    }

    /** The name above the player's head and a little help text in the corner. */
    private void drawTexts() {
        if (!playerAppeared) return;
        game.batch.setProjectionMatrix(camera.combined);
        game.batch.begin();

        textFont.draw(game.batch, layout, player.getX() - layout.width / 2f, player.getY() + 56f);


        game.batch.end();
    }

    @Override
    public void resize(int width, int height) {
        viewport.update(width, height);
    }

    @Override public void hide() { }

    @Override public void pause() { }

    @Override public void resume() { }

    @Override
    public void dispose() {
        map.dispose();
        player.dispose();
        setthi.dispose();
        textFont.dispose();
    }
}
