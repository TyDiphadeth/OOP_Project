package com.thon.chey.map.mlusla;

import com.badlogic.gdx.Gdx;
import com.thon.chey.Main;
import com.thon.chey.map.town.AncientTownScreen;
import com.thon.chey.map.SortedDrawable;
import com.thon.chey.screen.BaseGameScreen;
import com.thon.chey.screen.CutsceneScreen;
import com.thon.chey.screen.MainMenuScreen;
import com.thon.chey.ui.DialogueBox;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;

/**
 * Map 1 (mlu-sla.tmx): Setthi rides ahead on horseback, drops horse poop while Thon Chey drops
 * mlu-sla from his bag, and the player must collect items and reach the road exit in time.
 */
public class MluSlaScreen extends BaseGameScreen {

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
    private static final String[] DIALOGUE = {
            "Setthi: Hey! Why can't you catch up with me?",
            "Thon Chey: Because I fear that I may drop the betel nut.",
            "Setthi: Next time, if something drops, you must pick them all up.",
            "Thon Chey: Yes, sir."
    };
    // ======================================================================

    private final SetthiHorseNpc setthi = new SetthiHorseNpc();
    private final DroppedItemManager droppedItems = new DroppedItemManager();
    private final DialogueBox dialogueBox = new DialogueBox();

    private DroppedItem nearestPickable;
    private boolean playerAppeared = false;
    private boolean playerControllable = false;
    private boolean endingStarted = false;
    private boolean collectionTimerStarted = false;
    private float collectionTimeRemaining = COLLECTION_TIME_LIMIT;
    private float setthiDepartureTimer = 0f;
    private boolean setthiDepartureStarted = false;

    // public MluSlaScreen(Main game) {
    //     super(game, MAP_FILE, START_X, START_Y);
    //     cameraLockedToPlayer = false;
    //     snapCameraTo(setthi.getX(), setthi.getY());
    // }
    private static final float AFTER_INTRO_X = START_X + INTRO_RUN_DISTANCE * 0.7071f;
    private static final float AFTER_INTRO_Y = START_Y - INTRO_RUN_DISTANCE * 0.7071f;

    public MluSlaScreen(Main game) {
        this(game, false);
    }

    public MluSlaScreen(Main game, boolean skipIntro) {
        super(game, MAP_FILE,
                skipIntro ? AFTER_INTRO_X : START_X,
                skipIntro ? AFTER_INTRO_Y : START_Y);
        if (skipIntro) {
            setthi.jumpToFork();
            playerAppeared = true;
            playerControllable = true;
            cameraLockedToPlayer = true;
            snapCameraTo(player.getX(), player.getY());
        } else {
            cameraLockedToPlayer = false;
            snapCameraTo(setthi.getX(), setthi.getY());
        }
    }

    @Override
    protected boolean updateScene(float delta, float rawDelta) {
        boolean dialogueConsumedInput = dialogueBox.handleInput();
        boolean dialogueActive = dialogueBox.isActive();

        // 1) update NPC and reveal Thon Chey after Setthi stops at the separate way
        updateSetthiDeparture(delta, dialogueActive);
        setthi.update(delta);
        if (!playerAppeared && setthi.hasStopped()) {
            playerAppeared = true;
        }

        // 2) auto-run Thon Chey a short distance onto the road, then start dialogue & player control
        if (playerAppeared) {
            if (!playerControllable) {
                player.update(delta, 1f, -1f, map);
                if (Vector2.dst(START_X, START_Y, player.getX(), player.getY()) >= INTRO_RUN_DISTANCE) {
                    playerControllable = true;
                    dialogueBox.start(DIALOGUE);
                    dialogueActive = true;
                    player.update(0f, 0f, 0f, map);
                }
            } else if (!dialogueActive) {
                updatePlayerMovement(delta, false);
            } else {
                player.update(0f, 0f, 0f, map);
            }
        }

        // 3) countdown timer and destination / timeout endings
        if (playerControllable && !dialogueActive) {
            collectionTimerStarted = true;
            collectionTimeRemaining = Math.max(0f, collectionTimeRemaining - rawDelta);
            if (hasReachedDestination()) {
                showEnding();
                return false;
            }
            if (collectionTimeRemaining <= 0f) {
                showLostRouteEnding();
                return false;
            }
        }

        // 4) update falling/grounded horse poop and mlu-sla, and handle pickup input (E or SPACE)
        nearestPickable = null;
        droppedItems.update(delta, setthi, player, playerAppeared, map);
        if (playerControllable && !dialogueActive && !dialogueConsumedInput && !player.isPicking()) {
            nearestPickable = droppedItems.findNearestPickable(player.getCenterX(), player.getCenterY(), PICKUP_RADIUS);
            if (nearestPickable != null
                    && (Gdx.input.isKeyJustPressed(Input.Keys.E) || Gdx.input.isKeyJustPressed(Input.Keys.SPACE))) {
                player.startPick(nearestPickable.getX(), nearestPickable.getGroundY());
                droppedItems.collect(nearestPickable);
                nearestPickable = null;
            }
        }

        return true;
    }

    @Override
    protected void updateCamera(float delta) {
        if (!playerAppeared) {
            snapCameraTo(setthi.getX(), setthi.getY());
            return;
        }
        smoothFollowCamera(player.getX(), player.getY(), delta);
    }

    @Override
    protected void collectDrawables(Array<SortedDrawable> drawables) {
        drawables.add(setthi);
        droppedItems.appendTo(drawables);
        if (playerAppeared) drawables.add(player);
    }

    @Override
    protected void drawWorldOverlay() {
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

    @Override
    protected void drawUiOverlay() {
        dialogueBox.draw(game.batch);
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

    private void updateSetthiDeparture(float delta, boolean dialogueActive) {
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
                () -> game.switchScreen(new MluSlaScreen(game,true)))
                .addSlide("cutscene/blackscreen.png",
                        "Thon Chey lost the route and could not find his way home."));
    }

    private void showEnding() {
        if (endingStarted) return;
        endingStarted = true;

        boolean collectedMluSla = droppedItems.getPickedMluSlaCount() > 3;
        boolean collectedPoop = droppedItems.getPickedPoopCount() > 3;
        Runnable onEndingFinished = collectedMluSla && collectedPoop
                ? () -> game.switchScreen(new AncientTownScreen(game))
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

    @Override
    protected void disposeScene() {
        setthi.dispose();
        droppedItems.dispose();
        dialogueBox.dispose();
    }
}
