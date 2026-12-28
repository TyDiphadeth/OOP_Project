package com.thon.chey.map.town;

import com.thon.chey.Main;
import com.thon.chey.map.GameMap;
import com.thon.chey.screen.BaseGameScreen;
import com.thon.chey.ui.StaminaBar;

/**
 * Map 2 (khmer-ancient-town.tmx): Free exploration of the ancient Khmer town with sprinting and stamina.
 */
public class AncientTownScreen extends BaseGameScreen {

    // ======================= THINGS YOU CAN CHANGE =======================
    private static final String MAP_FILE = "tilemaps/maps/khmer-ancient-town.tmx";
    // Right in front of the top-left house's steps & open front gate.
    private static final float START_X = 150f;
    private static final float START_Y = 2306f;
    // ======================================================================

    private final StaminaBar staminaBar;

    public AncientTownScreen(Main game) {
        super(game, MAP_FILE, START_X, START_Y);
        this.staminaBar = new StaminaBar(textFont);
    }

    @Override
    protected GameMap createMap(String mapFile) {
        return new TownMap(mapFile, game.batch);
    }

    @Override
    protected boolean updateScene(float delta, float rawDelta) {
        updatePlayerMovement(delta, true);
        return true;
    }

    @Override
    protected void drawUiOverlay() {
        staminaBar.draw(game.batch, player);
    }

    @Override
    protected void disposeScene() {
        staminaBar.dispose();
    }
}
