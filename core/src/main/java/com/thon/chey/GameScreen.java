package com.thon.chey;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;

/** The screen you reach after clicking NEW GAME: the map with Thon Chey on it. */
public class GameScreen implements Screen {

    // ======================= THINGS YOU CAN CHANGE =======================
    private static final String MAP_FILE = "tilemaps/maps/mlu-sla.tmx";
    private static final String PLAYER_NAME = "Thon Chey";
    // Where he appears (in map pixels, (0,0) = bottom-left). This is on the dirt road.
    private static final float START_X = 480f;
    private static final float START_Y = 330f;
    // How much of the map the camera shows. Smaller numbers = more zoomed in.
    // Keep the 3:2 shape, because the window is 960 x 640.
    private static final float VIEW_W = 640f;
    private static final float VIEW_H = VIEW_W * 640f / 960f;
    // ======================================================================

    private final Main game;
    private final OrthographicCamera camera = new OrthographicCamera();
    private final FitViewport viewport = new FitViewport(VIEW_W, VIEW_H, camera);
    private final GameMap map;
    private final Player player;
    private final Array<SortedDrawable> extras = new Array<>();   // things drawn together with the trees
    private final BitmapFont textFont;
    private final GlyphLayout layout = new GlyphLayout();

    public GameScreen(Main game) {
        this.game = game;
        this.map = new GameMap(MAP_FILE, game.batch);
        this.player = new Player(PLAYER_NAME, START_X, START_Y);
        this.extras.add(player);
        this.textFont = Fonts.load("fonts/button.ttf", 14, Color.WHITE, 1.5f, Color.BLACK);
        updateCamera();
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

        // 1) read the keyboard
        float moveX = 0f, moveY = 0f;
        if (Gdx.input.isKeyPressed(Input.Keys.LEFT) || Gdx.input.isKeyPressed(Input.Keys.A)) moveX -= 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.RIGHT) || Gdx.input.isKeyPressed(Input.Keys.D)) moveX += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.UP) || Gdx.input.isKeyPressed(Input.Keys.W)) moveY += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.DOWN) || Gdx.input.isKeyPressed(Input.Keys.S)) moveY -= 1f;

        // 2) update the world
        player.update(delta, moveX, moveY, map);
        updateCamera();

        // 3) draw
        ScreenUtils.clear(0.05f, 0.07f, 0.05f, 1f);
        viewport.apply();
        map.render(camera, extras);
        drawTexts();
    }

    /** The camera follows the player but never shows anything outside the map. */
    private void updateCamera() {
        camera.position.set(
                follow(player.getX(), VIEW_W, map.getWidth()),
                follow(player.getY(), VIEW_H, map.getHeight()),
                0f);
        camera.update();
    }

    private static float follow(float target, float viewSize, float mapSize) {
        if (mapSize <= viewSize) return mapSize / 2f;
        return MathUtils.clamp(target, viewSize / 2f, mapSize - viewSize / 2f);
    }

    /** The name above the player's head and a little help text in the corner. */
    private void drawTexts() {
        game.batch.setProjectionMatrix(camera.combined);
        game.batch.begin();

        layout.setText(textFont, player.getName());
        textFont.draw(game.batch, layout, player.getX() - layout.width / 2f, player.getY() + 56f);

        textFont.draw(game.batch, "WASD / Arrows: move     ESC: menu",
                camera.position.x - VIEW_W / 2f + 8f, camera.position.y + VIEW_H / 2f - 8f);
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
        textFont.dispose();
    }
}
