package com.thon.chey;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Array;

/**
 * The main character: Thon Chey.
 *
 * His picture is "thonchey.png", a sprite sheet made of 64 x 64 squares (13 columns x 54 rows).
 * We only use the WALK part: rows 8-11 = walking up / left / down / right.
 * In each row, column 0 is "standing still" and columns 1-8 are the walking animation.
 */
public class Player implements SortedDrawable {

    public enum Direction { UP, LEFT, DOWN, RIGHT }   // same order as the rows in the sheet

    // ======================= THINGS YOU CAN CHANGE =======================
    private static final String SHEET_FILE = "characters/thonchey.png";
    private static final float SPEED = 110f;           // pixels per second
    private static final float FRAME_TIME = 0.08f;     // seconds per walking frame (smaller = faster legs)
    // Size of his "feet box" used to bump into water, fences and trees
    private static final float BODY_W = 18f;
    private static final float BODY_H = 10f;
    // ======================================================================

    private static final int FRAME_SIZE = 64;
    private static final int WALK_FIRST_ROW = 8;
    private static final int WALK_COLUMNS = 9;
    private static final float FEET_OFFSET = 3f;       // transparent pixels below his feet inside each 64x64 square

    private final String name;
    private final Texture sheet;
    private final TextureRegion[] standing = new TextureRegion[4];            // one per Direction
    private final Array<Animation<TextureRegion>> walking = new Array<>();    // one per Direction

    private float x, y;                    // position of his FEET (bottom centre of the picture)
    private Direction facing = Direction.DOWN;
    private boolean moving = false;
    private float stateTime = 0f;          // how long he has been walking (drives the animation)

    public Player(String name, float startX, float startY) {
        this.name = name;
        this.x = startX;
        this.y = startY;

        sheet = new Texture(Gdx.files.internal(SHEET_FILE));
        TextureRegion[][] grid = TextureRegion.split(sheet, FRAME_SIZE, FRAME_SIZE);   // grid[row][column]

        for (Direction d : Direction.values()) {
            TextureRegion[] row = grid[WALK_FIRST_ROW + d.ordinal()];
            standing[d.ordinal()] = row[0];

            Array<TextureRegion> frames = new Array<>();
            for (int col = 1; col < WALK_COLUMNS; col++) frames.add(row[col]);
            walking.add(new Animation<>(FRAME_TIME, frames, Animation.PlayMode.LOOP));
        }
    }

    /**
     * Moves the player.
     * @param inputX -1 = left, +1 = right, 0 = none
     * @param inputY -1 = down, +1 = up, 0 = none
     */
    public void update(float delta, float inputX, float inputY, GameMap map) {
        moving = inputX != 0f || inputY != 0f;
        if (!moving) {
            stateTime = 0f;
            return;
        }

        // Diagonal movement must not be faster than straight movement.
        float length = (float) Math.sqrt(inputX * inputX + inputY * inputY);
        inputX /= length;
        inputY /= length;

        // Which way does he look?
        if (Math.abs(inputX) > Math.abs(inputY)) {
            facing = inputX < 0 ? Direction.LEFT : Direction.RIGHT;
        } else {
            facing = inputY > 0 ? Direction.UP : Direction.DOWN;
        }

        stateTime += delta;

        // Move on X and on Y separately: if one direction is blocked he can still slide along the wall.
        float step = SPEED * delta;
        float newX = x + inputX * step;
        if (!map.isBlocked(newX - BODY_W / 2f, y, BODY_W, BODY_H)) x = newX;
        float newY = y + inputY * step;
        if (!map.isBlocked(x - BODY_W / 2f, newY, BODY_W, BODY_H)) y = newY;
    }

    @Override
    public void draw(Batch batch) {
        TextureRegion frame = moving
                ? walking.get(facing.ordinal()).getKeyFrame(stateTime)
                : standing[facing.ordinal()];
        // Math.round keeps the pixel art sharp (no blurry half-pixels)
        batch.draw(frame, Math.round(x - FRAME_SIZE / 2f), Math.round(y - FEET_OFFSET));
    }

    @Override
    public float getSortY() {
        return y;
    }

    public float getX() { return x; }

    public float getY() { return y; }

    public String getName() { return name; }

    public void dispose() {
        sheet.dispose();
    }
}
