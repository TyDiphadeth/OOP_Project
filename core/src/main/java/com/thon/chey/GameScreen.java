package com.thon.chey;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.ExtendViewport;

import java.util.Locale;

/** The screen you reach after clicking NEW GAME: the map with Thon Chey on it. */
public class GameScreen implements Screen {

    // ======================= THINGS YOU CAN CHANGE =======================
    private static final String MAP_FILE = "tilemaps/maps/mlu-sla.tmx";
    // Where Thon Chey enters (in map pixels, (0,0) = bottom-left): top-left corner of the dirt road.
    private static final float START_X = 48f;
    private static final float START_Y = 620f;
    // How far Thon Chey auto-runs from the top-left corner after Setthi stops before player takes control.
    private static final float INTRO_RUN_DISTANCE = 120f;
    // How close Thon Chey needs to be to pick up a grounded horse poop or mlu-sla.
    private static final float PICKUP_RADIUS = 34f;
    private static final float COLLECTION_TIME_LIMIT = 60f;
    // Minimum area of the map the camera shows. Wider windows reveal more of the map.
    private static final float VIEW_W = 640f;
    private static final float VIEW_H = VIEW_W * 640f / 960f;
    private static final String[] DIALOGUE = {
            "Sethe: Hey! Why can't you catch up with me?",
            "Thon Chey: Because I fear that I may drop the betel nut.",
            "Sethe: Next time, if something drops, you must pick them all up.",
            "Thon Chey: Yes, sir."
    };
    // ======================================================================

    private final Main game;
    private final OrthographicCamera camera = new OrthographicCamera();
    private final ExtendViewport viewport = new ExtendViewport(VIEW_W, VIEW_H, camera);
    private final GameMap map;
    private final Player player;
    private final SetthiHorseNpc setthi;
    private final DroppedItemManager droppedItems;
    private final Array<SortedDrawable> extras = new Array<>();   // things drawn together with the trees
    private final BitmapFont textFont;
    private final BitmapFont dialogueFont;
    private final ShapeRenderer dialogueShapes = new ShapeRenderer();
    private final Matrix4 uiProjection = new Matrix4();
    private final GlyphLayout layout = new GlyphLayout();
    private DroppedItem nearestPickable;
    private boolean playerAppeared = false;
    private boolean playerControllable = false;
    private boolean cameraLockedToPlayer = false;
    private boolean dialogueActive = false;
    private int dialogueIndex = 0;
    private boolean collectionTimerStarted = false;
    private boolean collectionComplete = false;
    private float collectionTimeRemaining = COLLECTION_TIME_LIMIT;

    public GameScreen(Main game) {
        this.game = game;
        this.map = new GameMap(MAP_FILE, game.batch);
        this.player = new Player(START_X, START_Y);
        this.setthi = new SetthiHorseNpc();
        this.droppedItems = new DroppedItemManager();
        this.textFont = Fonts.load("fonts/button.ttf", 14, Color.WHITE, 1.5f, Color.BLACK);
        this.dialogueFont = Fonts.load("fonts/button.ttf", 22, Color.WHITE, 1.5f, Color.BLACK);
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
        advanceDialogue();
        float elapsed = delta;
        delta = Math.min(delta, 1 / 30f);   // avoids a big jump if the window freezes for a moment
        if (updateCollectionTimer(elapsed)) return;

        // 1) update NPC and reveal Thon Chey after Setthi stops at the separate way
        setthi.update(delta);
        if (!playerAppeared && setthi.hasStopped()) {
            playerAppeared = true;
        }

        // 2) auto-run Thon Chey a short distance onto the road, then stop immediately for player control
        if (playerAppeared) {
            if (!playerControllable) {
                player.update(delta, 1f, -1f, map);
                if (Vector2.dst(START_X, START_Y, player.getX(), player.getY()) >= INTRO_RUN_DISTANCE) {
                    playerControllable = true;
                    dialogueActive = true;
                    player.update(0f, 0f, 0f, map);
                }
            } else if (!dialogueActive) {
                float moveX = 0f, moveY = 0f;
                if (Gdx.input.isKeyPressed(Input.Keys.LEFT) || Gdx.input.isKeyPressed(Input.Keys.A)) moveX -= 1f;
                if (Gdx.input.isKeyPressed(Input.Keys.RIGHT) || Gdx.input.isKeyPressed(Input.Keys.D)) moveX += 1f;
                if (Gdx.input.isKeyPressed(Input.Keys.UP) || Gdx.input.isKeyPressed(Input.Keys.W)) moveY += 1f;
                if (Gdx.input.isKeyPressed(Input.Keys.DOWN) || Gdx.input.isKeyPressed(Input.Keys.S)) moveY -= 1f;
                player.update(delta, moveX, moveY, map);
            } else {
                player.update(0f, 0f, 0f, map);
            }
        }

        // 3) update falling/grounded horse poop and mlu-sla, and handle pickup input (E or SPACE)
        droppedItems.update(delta, setthi, player, playerAppeared, map);
        nearestPickable = null;
        if (playerControllable && !player.isPicking()) {
            nearestPickable = droppedItems.findNearestPickable(player.getCenterX(), player.getCenterY(), PICKUP_RADIUS);
            if (nearestPickable != null
                    && (Gdx.input.isKeyJustPressed(Input.Keys.E) || Gdx.input.isKeyJustPressed(Input.Keys.SPACE))) {
                player.startPick(nearestPickable.getX(), nearestPickable.getGroundY());
                droppedItems.collect(nearestPickable);
                if (hasCollectedAllItems()) collectionComplete = true;
                else if (hasCollectedOnlyMluSla()) {
                    showEnding("Thon Chey collected only the Mlu-Sla. He remained Sethe's servant forever and never rose to a high position.");
                    return;
                }
                nearestPickable = null;
            }
        }

        updateCamera(delta);

        // 4) draw
        ScreenUtils.clear(0.05f, 0.07f, 0.05f, 1f);
        viewport.apply();
        extras.clear();
        extras.add(setthi);
        if (playerAppeared) extras.add(player);
        droppedItems.appendTo(extras);
        map.render(camera, extras);
        drawTexts();
    }

    private boolean updateCollectionTimer(float elapsed) {
        if (!playerControllable || dialogueActive || collectionComplete) return false;
        collectionTimerStarted = true;
        collectionTimeRemaining = Math.max(0f, collectionTimeRemaining - elapsed);
        if (collectionTimeRemaining > 0f) return false;
        if (hasCollectedAllItems()) {
            collectionComplete = true;
            return false;
        }

        showEnding("Thon Chey lost the route and could not find his way home.");
        return true;
    }

    private void showEnding(String ending) {
        game.switchScreen(new CutsceneScreen(
                () -> game.switchScreen(new MainMenuScreen(game)))
                .addSlide("cutscene/blackscreen.png", ending));
    }

    private boolean hasCollectedAllItems() {
        return droppedItems.getPickedPoopCount() >= droppedItems.getMaxPoopDrops()
                && droppedItems.getPickedMluSlaCount() >= droppedItems.getMaxMluSlaDrops();
    }

    private boolean hasCollectedOnlyMluSla() {
        return droppedItems.getPickedPoopCount() == 0
                && droppedItems.getPickedMluSlaCount() >= droppedItems.getMaxMluSlaDrops();
    }

    private void advanceDialogue() {
        if (!dialogueActive) return;
        if (Gdx.input.isKeyJustPressed(Input.Keys.ENTER)
                || Gdx.input.isKeyJustPressed(Input.Keys.SPACE)
                || Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            dialogueIndex++;
            if (dialogueIndex >= DIALOGUE.length) dialogueActive = false;
        }
    }

    private void snapCameraTo(float targetX, float targetY) {
        camera.position.set(
                follow(targetX, viewport.getWorldWidth(), map.getWidth()),
                follow(targetY, viewport.getWorldHeight(), map.getHeight()),
                0f);
        camera.update();
    }

    /** Follows Setthi before Thon Chey appears, then smoothly transitions to follow Thon Chey. */
    private void updateCamera(float delta) {
        if (!playerAppeared) {
            snapCameraTo(setthi.getX(), setthi.getY());
            return;
        }

        float viewWidth = viewport.getWorldWidth();
        float viewHeight = viewport.getWorldHeight();
        float targetX = follow(player.getX(), viewWidth, map.getWidth());
        float targetY = follow(player.getY(), viewHeight, map.getHeight());
        if (cameraLockedToPlayer) {
            camera.position.set(targetX, targetY, 0f);
        } else {
            float alpha = 1f - (float) Math.exp(-5f * delta);
            camera.position.x = follow(MathUtils.lerp(camera.position.x, targetX, alpha),
                    viewWidth, map.getWidth());
            camera.position.y = follow(MathUtils.lerp(camera.position.y, targetY, alpha),
                    viewHeight, map.getHeight());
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

    /** Draws pickup prompt over nearby items and the collected item counters in the corner. */
    private void drawTexts() {
        game.batch.setProjectionMatrix(camera.combined);
        game.batch.begin();

        if (playerAppeared && nearestPickable != null) {
            layout.setText(textFont, "[E]");
            textFont.draw(game.batch, layout,
                    nearestPickable.getX() - layout.width / 2f,
                    nearestPickable.getPromptY());
        }

        if (playerAppeared) {
            float camRight = camera.position.x + viewport.getWorldWidth() / 2f;
            float camTop = camera.position.y + viewport.getWorldHeight() / 2f;
            String hud = "Mlu-Sla: " + droppedItems.getPickedMluSlaCount()
                    + "   Horse Poop: " + droppedItems.getPickedPoopCount();
            if (collectionComplete) {
                hud += "   All items collected!";
            } else if (collectionTimerStarted) {
                int seconds = (int) Math.ceil(collectionTimeRemaining);
                hud += String.format(Locale.ROOT, "   Time: %02d:%02d", seconds / 60, seconds % 60);
            }
            layout.setText(textFont, hud);
            textFont.draw(game.batch, layout, camRight - layout.width - 12f, camTop - 10f);
        }
        game.batch.end();

        if (dialogueActive) drawDialogue();
    }

    private void drawDialogue() {
        float screenWidth = Gdx.graphics.getWidth();
        float screenHeight = Gdx.graphics.getHeight();
        float margin = Math.max(20f, screenWidth * 0.03f);
        float boxHeight = screenHeight * 0.20f;
        float boxY = margin;

        uiProjection.setToOrtho2D(0f, 0f, screenWidth, screenHeight);
        dialogueShapes.setProjectionMatrix(uiProjection);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        dialogueShapes.begin(ShapeRenderer.ShapeType.Filled);
        dialogueShapes.setColor(0f, 0f, 0f, 0.82f);
        dialogueShapes.rect(margin, boxY, screenWidth - margin * 2f, boxHeight);
        dialogueShapes.end();
        dialogueShapes.begin(ShapeRenderer.ShapeType.Line);
        dialogueShapes.setColor(0.9f, 0.78f, 0.47f, 1f);
        dialogueShapes.rect(margin, boxY, screenWidth - margin * 2f, boxHeight);
        dialogueShapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        game.batch.setProjectionMatrix(uiProjection);
        game.batch.begin();
        dialogueFont.draw(game.batch, DIALOGUE[dialogueIndex],
                margin + 18f, boxY + boxHeight - 18f,
                screenWidth - margin * 2f - 36f, Align.left, true);
        dialogueFont.draw(game.batch, "Click or press ENTER to continue",
                margin + 18f, boxY + 22f);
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
        droppedItems.dispose();
        textFont.dispose();
        dialogueFont.dispose();
        dialogueShapes.dispose();
    }
}
