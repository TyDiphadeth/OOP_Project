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
    private static final float COLLECTION_TIME_LIMIT = 30f;
    private static final float SETTHI_DEPARTURE_DELAY = 3f;
    private static final float DESTINATION_EDGE_MARGIN = 4f;
    private static final float DESTINATION_BOTTOM_EXIT_WIDTH = 128f;
    private static final float DESTINATION_RIGHT_EXIT_HEIGHT = 128f;
    // Where Thon Chey starts on the second map: right in front of the top-left house's steps & open front gate.
    private static final float CONTINUATION_START_X = 150f;
    private static final float CONTINUATION_START_Y = 2306f;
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
    private final boolean continuationMap;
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
    private boolean endingStarted = false;
    private boolean collectionTimerStarted = false;
    private float collectionTimeRemaining = COLLECTION_TIME_LIMIT;
    private float setthiDepartureTimer = 0f;
    private boolean setthiDepartureStarted = false;

    public GameScreen(Main game) {
        this(game, MAP_FILE, false);
    }

    private GameScreen(Main game, String mapFile, boolean continuationMap) {
        this.game = game;
        this.continuationMap = continuationMap;
        this.map = new GameMap(mapFile, game.batch);
        float playerStartX = continuationMap ? CONTINUATION_START_X : START_X;
        float playerStartY = continuationMap ? CONTINUATION_START_Y : START_Y;
        this.player = new Player(playerStartX, playerStartY);
        this.setthi = continuationMap ? null : new SetthiHorseNpc();
        this.droppedItems = continuationMap ? null : new DroppedItemManager();
        this.textFont = Fonts.load("fonts/button.ttf", 14, Color.WHITE, 1.5f, Color.BLACK);
        this.dialogueFont = Fonts.load("fonts/button.ttf", 22, Color.WHITE, 1.5f, Color.BLACK);
        if (continuationMap) {
            playerAppeared = true;
            playerControllable = true;
            cameraLockedToPlayer = true;
            snapCameraTo(player.getX(), player.getY());
        } else {
            snapCameraTo(setthi.getX(), setthi.getY());
        }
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
        float elapsed = Math.max(0f, delta);
        delta = Math.min(delta, 1 / 30f);   // avoids a big jump if the window freezes for a moment

        // 1) update NPC and reveal Thon Chey after Setthi stops at the separate way
        if (!continuationMap) {
            updateSetthiDeparture(delta);
            setthi.update(delta);
        }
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
                boolean running = continuationMap
                        && (Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
                        || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT));
                player.update(delta, moveX, moveY, map, running);
            } else {
                player.update(0f, 0f, 0f, map);
            }
        }

        if (!continuationMap && playerControllable && !dialogueActive) {
            collectionTimerStarted = true;
            collectionTimeRemaining = Math.max(0f, collectionTimeRemaining - elapsed);
            if (hasReachedDestination()) {
                showEnding();
                return;
            }
            if (collectionTimeRemaining <= 0f) {
                showLostRouteEnding();
                return;
            }
        }

        // 3) update falling/grounded horse poop and mlu-sla, and handle pickup input (E or SPACE)
        nearestPickable = null;
        if (!continuationMap) {
            droppedItems.update(delta, setthi, player, playerAppeared, map);
            if (playerControllable && !player.isPicking()) {
                nearestPickable = droppedItems.findNearestPickable(player.getCenterX(), player.getCenterY(), PICKUP_RADIUS);
                if (nearestPickable != null
                        && (Gdx.input.isKeyJustPressed(Input.Keys.E) || Gdx.input.isKeyJustPressed(Input.Keys.SPACE))) {
                    player.startPick(nearestPickable.getX(), nearestPickable.getGroundY());
                    droppedItems.collect(nearestPickable);
                    nearestPickable = null;
                }
            }
        }

        updateCamera(delta);

        // 4) draw
        ScreenUtils.clear(0.05f, 0.07f, 0.05f, 1f);
        viewport.apply();
        extras.clear();
        if (!continuationMap) {
            extras.add(setthi);
            droppedItems.appendTo(extras);
        }
        if (playerAppeared) extras.add(player);
        map.render(camera, extras);
        drawTexts();
    }

    private boolean hasReachedDestination() {
        float right = player.getX() + player.getBounds().width;
        float bottom = player.getY();
        boolean atBottomRoadExit = bottom <= DESTINATION_EDGE_MARGIN
                && right >= map.getWidth() - DESTINATION_BOTTOM_EXIT_WIDTH;
        boolean atRightRoadExit = right >= map.getWidth() - DESTINATION_EDGE_MARGIN
                && bottom <= DESTINATION_RIGHT_EXIT_HEIGHT;
        return atBottomRoadExit || atRightRoadExit;
    }

    private void updateSetthiDeparture(float delta) {
        if (!playerControllable || dialogueActive || setthiDepartureStarted) return;
        setthiDepartureTimer += delta;
        if (setthiDepartureTimer >= SETTHI_DEPARTURE_DELAY) {
            setthiDepartureStarted = true;
            setthi.startDeparture();
        }
    }

    private void showLostRouteEnding() {
        if (endingStarted) return;
        endingStarted = true;
        game.switchScreen(new CutsceneScreen(
                () -> game.switchScreen(new MainMenuScreen(game)))
                .addSlide("cutscene/blackscreen.png",
                        "Thon Chey lost the route and could not find his way home."));
    }

    private void showEnding() {
        if (endingStarted) return;
        endingStarted = true;

        boolean collectedMluSla = droppedItems.getPickedMluSlaCount() > 0;
        boolean collectedPoop = droppedItems.getPickedPoopCount() > 0;
        Runnable onEndingFinished = collectedMluSla && collectedPoop
                ? () -> game.switchScreen(new GameScreen(game,
                        "tilemaps/maps/khmer-ancient-town.tmx", true))
                : () -> game.switchScreen(new MainMenuScreen(game));
        CutsceneScreen ending = new CutsceneScreen(onEndingFinished);

        if (collectedMluSla && collectedPoop) {
            ending.addSlide("cutscene/scene1/bothitems/p1.jpg", "Setthi arrives at the meeting place.")
                    .addSlide("cutscene/scene1/bothitems/p1.jpg", "Setthi sits with the ministers and says, \"Last time, I came with empty hands. This time, I won't disappoint you.\"")
                    .addSlide("cutscene/scene1/bothitems/p2.jpg", "Setthi calls Thon Chey to bring his Mlu-Sla bag.")
                    .addSlide("cutscene/scene1/bothitems/pomlu.jpg", "The bag is opened. Horse poop is mixed in with the Mlu-Sla.")
                    .addSlide("cutscene/scene1/bothitems/p4.jpg", "Setthi is embarrassed in front of the other ministers.");
        } else if (collectedMluSla) {
            ending.addSlide("cutscene/blackscreen.png", "Setthi arrives at the meeting place.")
                    .addSlide("cutscene/scene1/bothitems/p1.jpg", "Setthi sits with the ministers and says, \"Last time, I came with empty hands. This time, I won't disappoint you.\"")
                    .addSlide("cutscene/scene1/bothitems/p2.jpg", "Setthi calls Thon Chey to bring his Mlu-Sla bag.")
                    .addSlide("cutscene/scene1/bothitems/mlu.jpg", "The bag contains only Mlu-Sla. There is no horse poop.")
                    .addSlide("cutscene/scene1/bothitems/happysethe.jpg", "Setthi praises Thon Chey: \"Good kid! Next time, follow me here again.\"")
                    .addSlide("cutscene/scene1/bothitems/9.jpg", "Thon Chey stayed as the servant forever...")
                    .addSlide("cutscene/scene1/bothitems/end1.png", "Ending: NEUTRAL END");
        } else if (collectedPoop) {
            ending.addSlide("cutscene/scene1/bothitems/p1.jpg", "Setthi arrives at the meeting place and asks Thon Chey for the bag.")
                    .addSlide("cutscene/scene1/bothitems/po.jpg", "The bag contains only horse poop. There is no Mlu-Sla.")
                    .addSlide("cutscene/blackscreen.png", "Setthi blames Thon Chey for the empty-handed meeting.");
        } else {
            ending.addSlide("cutscene/blackscreen.png", "Setthi reaches the meeting place, but Thon Chey has brought nothing.")
                    .addSlide("cutscene/blackscreen.png", "Game over! You have to take something.");
        }

        game.switchScreen(ending);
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
        if (!continuationMap) {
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
                if (collectionTimerStarted) {
                    hud += "   Time: " + (int) Math.ceil(collectionTimeRemaining) + "s";
                }
                layout.setText(textFont, hud);
                textFont.draw(game.batch, layout, camRight - layout.width - 12f, camTop - 10f);
            }
            game.batch.end();
        }

        if (continuationMap) drawStaminaBar();
        if (dialogueActive) drawDialogue();
    }

    private void drawStaminaBar() {
        float screenWidth = Gdx.graphics.getWidth();
        float screenHeight = Gdx.graphics.getHeight();
        float x = 24f;
        float y = screenHeight - 40f;
        float width = Math.max(1f, Math.min(220f, screenWidth - x * 2f));
        float height = 14f;
        float staminaRatio = player.getStamina() / player.getMaxStamina();

        uiProjection.setToOrtho2D(0f, 0f, screenWidth, screenHeight);
        dialogueShapes.setProjectionMatrix(uiProjection);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        dialogueShapes.begin(ShapeRenderer.ShapeType.Filled);
        dialogueShapes.setColor(0f, 0f, 0f, 0.75f);
        dialogueShapes.rect(x, y, width, height);
        if (staminaRatio < 0.25f) {
            dialogueShapes.setColor(0.9f, 0.2f, 0.15f, 1f);
        } else if (staminaRatio < 0.55f) {
            dialogueShapes.setColor(0.95f, 0.7f, 0.15f, 1f);
        } else {
            dialogueShapes.setColor(0.25f, 0.8f, 0.3f, 1f);
        }
        dialogueShapes.rect(x, y, width * staminaRatio, height);
        dialogueShapes.end();
        dialogueShapes.begin(ShapeRenderer.ShapeType.Line);
        dialogueShapes.setColor(Color.WHITE);
        dialogueShapes.rect(x, y, width, height);
        dialogueShapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        game.batch.setProjectionMatrix(uiProjection);
        game.batch.begin();
        textFont.draw(game.batch, "Stamina", x, y + height + 17f);
        game.batch.end();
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
        if (setthi != null) setthi.dispose();
        if (droppedItems != null) droppedItems.dispose();
        textFont.dispose();
        dialogueFont.dispose();
        dialogueShapes.dispose();
    }
}
