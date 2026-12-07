// package com.thon.chey;

// import com.badlogic.gdx.Gdx;
// import com.badlogic.gdx.graphics.Texture;
// import com.badlogic.gdx.graphics.g2d.Animation;
// import com.badlogic.gdx.graphics.g2d.Batch;
// import com.badlogic.gdx.graphics.g2d.TextureRegion;
// import com.badlogic.gdx.utils.Array;

// /**
//  * The main character: Thon Chey.
//  *
//  * His picture is "thonchey.png", a sprite sheet made of 64 x 64 squares (13 columns x 54 rows).
//  * We only use the WALK part: rows 8-11 = walking up / left / down / right.
//  * In each row, column 0 is "standing still" and columns 1-8 are the walking animation.
//  */
// public class Player implements SortedDrawable {

//     public enum Direction { UP, LEFT, DOWN, RIGHT }   // same order as the rows in the sheet

//     // ======================= THINGS YOU CAN CHANGE =======================
//     private static final String SHEET_FILE = "characters/thonchey.png";
//     private static final 
//     private static final float SPEED = 110f;           // pixels per second
//     private static final float FRAME_TIME = 0.08f;     // seconds per walking frame (smaller = faster legs)
//     // Size of his "feet box" used to bump into water, fences and trees
//     private static final float BODY_W = 18f;
//     private static final float BODY_H = 10f;
//     // ======================================================================

//     private static final int FRAME_SIZE = 64;
//     private static final int WALK_FIRST_ROW = 8;
//     private static final int WALK_COLUMNS = 9;
//     private static final float FEET_OFFSET = 3f;       // transparent pixels below his feet inside each 64x64 square

//     private final Texture sheet;
//     private final TextureRegion[] standing = new TextureRegion[4];            // one per Direction
//     private final Array<Animation<TextureRegion>> walking = new Array<>();    // one per Direction

//     private float x, y;                    // position of his FEET (bottom centre of the picture)
//     private Direction facing = Direction.DOWN;
//     private boolean moving = false;
//     private float stateTime = 0f;          // how long he has been walking (drives the animation)

//     public Player(float startX, float startY) {
//         this.x = startX;
//         this.y = startY;

//         sheet = new Texture(Gdx.files.internal(SHEET_FILE));
//         TextureRegion[][] grid = TextureRegion.split(sheet, FRAME_SIZE, FRAME_SIZE);   // grid[row][column]

//         for (Direction d : Direction.values()) {
//             TextureRegion[] row = grid[WALK_FIRST_ROW + d.ordinal()];
//             standing[d.ordinal()] = row[0];

//             Array<TextureRegion> frames = new Array<>();
//             for (int col = 1; col < WALK_COLUMNS; col++) frames.add(row[col]);
//             walking.add(new Animation<>(FRAME_TIME, frames, Animation.PlayMode.LOOP));
//         }
//     }

//     /**
//      * Moves the player.
//      * @param inputX -1 = left, +1 = right, 0 = none
//      * @param inputY -1 = down, +1 = up, 0 = none
//      */
//     public void update(float delta, float inputX, float inputY, GameMap map) {
//         moving = inputX != 0f || inputY != 0f;
//         if (!moving) {
//             stateTime = 0f;
//             return;
//         }

//         // Diagonal movement must not be faster than straight movement.
//         float length = (float) Math.sqrt(inputX * inputX + inputY * inputY);
//         inputX /= length;
//         inputY /= length;

//         // Which way does he look?
//         if (Math.abs(inputX) > Math.abs(inputY)) {
//             facing = inputX < 0 ? Direction.LEFT : Direction.RIGHT;
//         } else {
//             facing = inputY > 0 ? Direction.UP : Direction.DOWN;
//         }

//         stateTime += delta;

//         // Move on X and on Y separately: if one direction is blocked he can still slide along the wall.
//         float step = SPEED * delta;
//         float newX = x + inputX * step;
//         if (!map.isBlocked(newX - BODY_W / 2f, y, BODY_W, BODY_H)) x = newX;
//         float newY = y + inputY * step;
//         if (!map.isBlocked(x - BODY_W / 2f, newY, BODY_W, BODY_H)) y = newY;
//     }

//     @Override
//     public void draw(Batch batch) {
//         TextureRegion frame = moving
//                 ? walking.get(facing.ordinal()).getKeyFrame(stateTime)
//                 : standing[facing.ordinal()];
//         // Math.round keeps the pixel art sharp (no blurry half-pixels)
//         batch.draw(frame, Math.round(x - FRAME_SIZE / 2f), Math.round(y - FEET_OFFSET));
//     }

//     @Override
//     public float getSortY() {
//         return y;
//     }

//     public float getX() { return x; }

//     public float getY() { return y; }

//     public void dispose() {
//         sheet.dispose();
//     }
// }

package com.thon.chey;

import com.badlogic.gdx.Gdx;
<<<<<<< HEAD
import com.badlogic.gdx.Input;
=======
<<<<<<< HEAD
import com.badlogic.gdx.Input;
=======
>>>>>>> 716259c84842da554d055a966731ef76cfab2ca9
>>>>>>> ddf2e2b40407168b64409d41556b6c5d1fdb7aff
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
<<<<<<< HEAD
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
=======
<<<<<<< HEAD
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;

/**
 * Controllable player character with directional run animations and collision-aware movement.
 */
public class Player {

    public enum Direction {
        DOWN, UP, LEFT, RIGHT
    }

    /** Collision checker callback so Player stays decoupled from map internals. */
    public interface CollisionChecker {
        boolean isBlocked(Rectangle bounds);
    }

    private static final float MOVE_SPEED = 140f;
    private static final float FRAME_DURATION = 0.11f;
    private static final float DRAW_HEIGHT = 48f;
    private static final float HITBOX_WIDTH = 20f;
    private static final float HITBOX_HEIGHT = 14f;

    private final Rectangle bounds;
    private final Array<Texture> loadedTextures = new Array<>();

    private final Animation<TextureRegion> walkDown;
    private final Animation<TextureRegion> walkUp;
    private final Animation<TextureRegion> walkLeft;
    private final Animation<TextureRegion> walkRight;

    private Direction facing = Direction.DOWN;
    private boolean moving = false;
    private float stateTime = 0f;

    public Player(float startX, float startY) {
        this.bounds = new Rectangle(startX, startY, HITBOX_WIDTH, HITBOX_HEIGHT);

        this.walkDown = loadAnimation(
            "player/run-down1.png",
            "player/run-down2.png",
            "player/run-down3.png"
        );
        this.walkUp = loadAnimation(
            "player/run-up1.png",
            "player/run-up2.png",
            "player/run-up3.png"
        );
        this.walkLeft = loadAnimation(
            "player/run-left1.png",
            "player/run-left2.png",
            "player/run-left3.png",
            "player/run-left4.png",
            "player/run-left5.png"
        );
        this.walkRight = loadAnimation(
            "player/run-right1.png",
            "player/run-right2.png",
            "player/run-right3.png",
            "player/run-right.png",
            "player/run-right5.png"
        );
    }

    private Animation<TextureRegion> loadAnimation(String... paths) {
        TextureRegion[] frames = new TextureRegion[paths.length];
        for (int i = 0; i < paths.length; i++) {
            Texture texture = new Texture(Gdx.files.internal(paths[i]));
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            loadedTextures.add(texture);
            frames[i] = new TextureRegion(texture);
        }
        Animation<TextureRegion> animation = new Animation<>(FRAME_DURATION, frames);
        animation.setPlayMode(Animation.PlayMode.LOOP);
        return animation;
    }

    /**
     * Reads movement input, moves along X and Y independently, and prevents crossing blocked tiles.
     */
    public void update(float delta, float mapWidth, float mapHeight, CollisionChecker collisionChecker) {
        float dx = 0f;
        float dy = 0f;

        if (Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT)) {
            dx -= 1f;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT)) {
            dx += 1f;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP)) {
            dy += 1f;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN)) {
            dy -= 1f;
        }

        moving = dx != 0f || dy != 0f;
=======
>>>>>>> ddf2e2b40407168b64409d41556b6c5d1fdb7aff
import com.badlogic.gdx.utils.Array;

/**
 * Controllable player character with directional run animations and collision-aware movement.
 */
public class Player implements SortedDrawable {

    public enum Direction {
        DOWN, UP, LEFT, RIGHT
    }

    /** Collision checker callback so Player stays decoupled from map internals. */
    public interface CollisionChecker {
        boolean isBlocked(Rectangle bounds);
    }

    private static final float MOVE_SPEED = 140f;
    private static final float FRAME_DURATION = 0.11f;
    private static final float DRAW_HEIGHT = 48f;
    private static final float HITBOX_WIDTH = 20f;
    private static final float HITBOX_HEIGHT = 14f;

    private final Rectangle bounds;
    private final Array<Texture> loadedTextures = new Array<>();

    private final Animation<TextureRegion> walkDown;
    private final Animation<TextureRegion> walkUp;
    private final Animation<TextureRegion> walkLeft;
    private final Animation<TextureRegion> walkRight;

    private Direction facing = Direction.DOWN;
    private boolean moving = false;
    private float stateTime = 0f;

    public Player(float startX, float startY) {
        this.bounds = new Rectangle(startX, startY, HITBOX_WIDTH, HITBOX_HEIGHT);

        this.walkDown = loadAnimation(
            "characters/thonchey/run-down1.png",
            "characters/thonchey/run-down2.png",
            "characters/thonchey/run-down3.png"
        );
        this.walkUp = loadAnimation(
            "characters/thonchey/run-up1.png",
            "characters/thonchey/run-up2.png",
            "characters/thonchey/run-up3.png"
        );
        this.walkLeft = loadAnimation(
            "characters/thonchey/run-left1.png",
            "characters/thonchey/run-left2.png",
            "characters/thonchey/run-left3.png",
            "characters/thonchey/run-left4.png",
            "characters/thonchey/run-left5.png"
        );
        this.walkRight = loadAnimation(
            "characters/thonchey/run-right1.png",
            "characters/thonchey/run-right2.png",
            "characters/thonchey/run-right3.png",
            "characters/thonchey/run-right.png",
            "characters/thonchey/run-right5.png"
        );
    }

    private Animation<TextureRegion> loadAnimation(String... paths) {
        TextureRegion[] frames = new TextureRegion[paths.length];
        for (int i = 0; i < paths.length; i++) {
            Texture texture = new Texture(Gdx.files.internal(paths[i]));
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            loadedTextures.add(texture);
            frames[i] = new TextureRegion(texture);
        }
        Animation<TextureRegion> animation = new Animation<>(FRAME_DURATION, frames);
        animation.setPlayMode(Animation.PlayMode.LOOP);
        return animation;
    }

    /**
     * Reads movement input, moves along X and Y independently, and prevents crossing blocked tiles.
     */
    public void update(float delta, float mapWidth, float mapHeight, CollisionChecker collisionChecker) {
        float dx = 0f;
        float dy = 0f;

        if (Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT)) {
            dx -= 1f;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT)) {
            dx += 1f;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP)) {
            dy += 1f;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN)) {
            dy -= 1f;
        }

        update(delta, dx, dy, mapWidth, mapHeight, collisionChecker);
    }

    public void update(float delta, float inputX, float inputY, GameMap map) {
<<<<<<< HEAD
        update(delta, inputX, inputY, map.getWidth(), map.getHeight(),
            bounds -> map.isBlocked(bounds.x, bounds.y, bounds.width, bounds.height));
    }

    private void update(float delta, float dx, float dy, float mapWidth, float mapHeight,
                        CollisionChecker collisionChecker) {

        moving = dx != 0f || dy != 0f;
=======
        moving = inputX != 0f || inputY != 0f;
>>>>>>> 716259c84842da554d055a966731ef76cfab2ca9
>>>>>>> ddf2e2b40407168b64409d41556b6c5d1fdb7aff
        if (!moving) {
            stateTime = 0f;
            return;
        }

<<<<<<< HEAD
        stateTime += delta;
        updateFacing(dx, dy);
=======
<<<<<<< HEAD
        stateTime += delta;
        updateFacing(dx, dy);

        // Normalize diagonal input so diagonal speed matches cardinal speed.
        if (dx != 0f && dy != 0f) {
            float invSqrt2 = 1f / (float) Math.sqrt(2.0);
            dx *= invSqrt2;
            dy *= invSqrt2;
        }

        float oldX = bounds.x;
        bounds.x = MathUtils.clamp(oldX + dx * MOVE_SPEED * delta, 0f, mapWidth - bounds.width);
        if (collisionChecker.isBlocked(bounds)) {
            bounds.x = oldX;
        }

        float oldY = bounds.y;
        bounds.y = MathUtils.clamp(oldY + dy * MOVE_SPEED * delta, 0f, mapHeight - bounds.height);
        if (collisionChecker.isBlocked(bounds)) {
            bounds.y = oldY;
        }
    }

    private void updateFacing(float dx, float dy) {
        if (Math.abs(dx) >= Math.abs(dy)) {
            facing = dx < 0f ? Direction.LEFT : Direction.RIGHT;
        } else {
            facing = dy < 0f ? Direction.DOWN : Direction.UP;
        }
    }

    public void render(Batch batch) {
        TextureRegion frame = getCurrentFrame();
        float aspect = (float) frame.getRegionWidth() / frame.getRegionHeight();
        float drawWidth = DRAW_HEIGHT * aspect;

        // Center sprite horizontally on the feet hitbox and align its bottom edge with hitbox.y.
        float drawX = bounds.x + (bounds.width - drawWidth) / 2f;
        float drawY = bounds.y;
        batch.draw(frame, drawX, drawY, drawWidth, DRAW_HEIGHT);
    }

    private TextureRegion getCurrentFrame() {
        Animation<TextureRegion> anim;
        switch (facing) {
            case UP:
                anim = walkUp;
                break;
            case LEFT:
                anim = walkLeft;
                break;
            case RIGHT:
                anim = walkRight;
                break;
            case DOWN:
            default:
                anim = walkDown;
                break;
        }
        return moving ? anim.getKeyFrame(stateTime, true) : anim.getKeyFrame(0f);
    }

    public float getCenterX() {
        return bounds.x + bounds.width / 2f;
    }

    public float getCenterY() {
        return bounds.y + bounds.height / 2f;
    }

    public Rectangle getBounds() {
        return bounds;
    }

    public void dispose() {
        for (Texture texture : loadedTextures) {
            texture.dispose();
        }
=======
        // Diagonal movement must not be faster than straight movement.
        float length = (float) Math.sqrt(inputX * inputX + inputY * inputY);
        inputX /= length;
        inputY /= length;
>>>>>>> ddf2e2b40407168b64409d41556b6c5d1fdb7aff

        // Normalize diagonal input so diagonal speed matches cardinal speed.
        if (dx != 0f && dy != 0f) {
            float invSqrt2 = 1f / (float) Math.sqrt(2.0);
            dx *= invSqrt2;
            dy *= invSqrt2;
        }

        float oldX = bounds.x;
        bounds.x = MathUtils.clamp(oldX + dx * MOVE_SPEED * delta, 0f, mapWidth - bounds.width);
        if (collisionChecker.isBlocked(bounds)) {
            bounds.x = oldX;
        }

        float oldY = bounds.y;
        bounds.y = MathUtils.clamp(oldY + dy * MOVE_SPEED * delta, 0f, mapHeight - bounds.height);
        if (collisionChecker.isBlocked(bounds)) {
            bounds.y = oldY;
        }
    }

    private void updateFacing(float dx, float dy) {
        if (Math.abs(dx) >= Math.abs(dy)) {
            facing = dx < 0f ? Direction.LEFT : Direction.RIGHT;
        } else {
            facing = dy < 0f ? Direction.DOWN : Direction.UP;
        }
    }

    public void render(Batch batch) {
        TextureRegion frame = getCurrentFrame();
        float aspect = (float) frame.getRegionWidth() / frame.getRegionHeight();
        float drawWidth = DRAW_HEIGHT * aspect;

        // Center sprite horizontally on the feet hitbox and align its bottom edge with hitbox.y.
        float drawX = bounds.x + (bounds.width - drawWidth) / 2f;
        float drawY = bounds.y;
        batch.draw(frame, drawX, drawY, drawWidth, DRAW_HEIGHT);
    }

    private TextureRegion getCurrentFrame() {
        Animation<TextureRegion> anim;
        switch (facing) {
            case UP:
                anim = walkUp;
                break;
            case LEFT:
                anim = walkLeft;
                break;
            case RIGHT:
                anim = walkRight;
                break;
            case DOWN:
            default:
                anim = walkDown;
                break;
        }
        return moving ? anim.getKeyFrame(stateTime, true) : anim.getKeyFrame(0f);
    }

    public float getCenterX() {
        return bounds.x + bounds.width / 2f;
    }

    public float getCenterY() {
        return bounds.y + bounds.height / 2f;
    }

    public float getX() {
        return bounds.x;
    }

    public float getY() {
        return bounds.y;
    }

    @Override
    public float getSortY() {
        return bounds.y;
    }

    @Override
    public void draw(Batch batch) {
        render(batch);
    }

    public Rectangle getBounds() {
        return bounds;
    }

    public void dispose() {
<<<<<<< HEAD
        for (Texture texture : loadedTextures) {
            texture.dispose();
        }
=======
        sheet.dispose();
>>>>>>> 716259c84842da554d055a966731ef76cfab2ca9
>>>>>>> ddf2e2b40407168b64409d41556b6c5d1fdb7aff
    }
}
