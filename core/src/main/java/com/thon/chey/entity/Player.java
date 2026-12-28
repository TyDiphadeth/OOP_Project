package com.thon.chey.entity;

import com.badlogic.gdx.Gdx;
import com.thon.chey.map.GameMap;
import com.thon.chey.map.SortedDrawable;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;

/** Controllable player character with directional run animations and collision-aware movement. */
public class Player implements SortedDrawable {

    public enum Direction {
        DOWN, UP, LEFT, RIGHT  
    }

    public interface CollisionChecker {
        boolean isBlocked(Rectangle bounds);
    }

    private static final float MOVE_SPEED = 100f;
    private static final float RUN_SPEED = 150f;
    private static final float MAX_STAMINA = 100f;
    private static final float SPRINT_STAMINA_DRAIN = 25f;
    private static final float STAMINA_REGEN = 20f;
    private static final float FRAME_DURATION = 0.11f;
    private static final float HORIZONTAL_FRAME_DURATION = 0.07f;
    private static final float PICK_DURATION = 0.25f;
    private static final float DRAW_HEIGHT = 48f;
    private static final float HITBOX_WIDTH = 20f;
    private static final float HITBOX_HEIGHT = 14f;
    // Matches the vertical top/bottom margin ratios of Idle1.png (20px top, 7px bottom for a 220px sprite)
    private static final float TOP_PAD_RATIO = 20f / 220f;
    private static final float BOTTOM_PAD_RATIO = 7f / 220f;

    private final Rectangle bounds;
    private final Array<Texture> loadedTextures = new Array<>();
    private final TextureRegion idleFront;
    private final TextureRegion idleBack;
    private final TextureRegion pickFront;
    private final TextureRegion pickBack;
    private final TextureRegion pickLeft;
    private final TextureRegion pickRight;
    private final Animation<TextureRegion> walkDown;
    private final Animation<TextureRegion> walkUp;
    private final Animation<TextureRegion> walkLeft;
    private final Animation<TextureRegion> walkRight;

    private Direction facing = Direction.DOWN;
    private boolean moving;
    private boolean sprintExhausted;
    private float stateTime;
    private float pickTimer;
    private float stamina = MAX_STAMINA;

    public Player(float startX, float startY) {
        bounds = new Rectangle(startX, startY, HITBOX_WIDTH, HITBOX_HEIGHT);

        idleFront = loadFrame("player/Idle1.png");
        idleBack = loadFrame("player/Idle2.png");
        pickFront = loadFrame("player/pick-front.png");
        pickBack = loadFrame("player/pick-back.png");
        pickLeft = loadFrame("player/pick-left.png");
        pickRight = loadFrame("player/pick-right.png");

        walkDown = loadAnimation(
            "player/run-down1.png",
            "player/run-down2.png",
            "player/run-down3.png",
            "player/run-down4.png",
            "player/run-down5.png",
            "player/run-down6.png"
        );
        walkUp = loadAnimation(
            "player/run-up1.png",
            "player/run-up2.png",
            "player/run-up3.png",
            "player/run-up4.png",
            "player/run-up5.png",
            "player/run-up6.png"
        );
        walkLeft = loadAlignedAnimation(HORIZONTAL_FRAME_DURATION,
            "player/run-left1.png",
            "player/run-left2.png",
            "player/run-left3.png",
            "player/run-left4.png",
            "player/run-left5.png",
            "player/run-left6.png",
            "player/run-left7.png",
            "player/run-left8.png",
            "player/run-left9.png",
            "player/run-left10.png"
        );
        walkRight = loadAlignedAnimation(HORIZONTAL_FRAME_DURATION,
            "player/run-right1.png",
            "player/run-right2.png",
            "player/run-right3.png",
            "player/run-right4.png",
            "player/run-right5.png",
            "player/run-right6.png",
            "player/run-right7.png",
            "player/run-right8.png",
            "player/run-right9.png",
            "player/run-right10.png"
        );
    }

    private TextureRegion loadFrame(String path) {
        Texture texture = new Texture(Gdx.files.internal(path));
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        loadedTextures.add(texture);
        return new TextureRegion(texture);
    }

    private Animation<TextureRegion> loadAnimation(String... paths) {
        TextureRegion[] frames = new TextureRegion[paths.length];
        for (int i = 0; i < paths.length; i++) {
            frames[i] = loadFrame(paths[i]);
        }
        Animation<TextureRegion> animation = new Animation<>(FRAME_DURATION, frames);
        animation.setPlayMode(Animation.PlayMode.LOOP);
        return animation;
    }

    /**
     * Loads an animation and normalizes vertical transparent padding across frames so
     * visual character height and vertical alignment match the idle and up/down sprites.
     */
    private Animation<TextureRegion> loadAlignedAnimation(float frameDuration, String... paths) {
        Texture[] textures = new Texture[paths.length];
        int[] minYs = new int[paths.length];
        int maxSpan = 1;

        for (int i = 0; i < paths.length; i++) {
            Pixmap pixmap = new Pixmap(Gdx.files.internal(paths[i]));
            int width = pixmap.getWidth();
            int height = pixmap.getHeight();
            int minY = findTopOpaqueRow(pixmap, width, height);
            int maxY = findBottomOpaqueRow(pixmap, width, height);

            Texture texture = new Texture(pixmap);
            pixmap.dispose();
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            loadedTextures.add(texture);

            textures[i] = texture;
            minYs[i] = minY;
            if (maxY >= minY) {
                maxSpan = Math.max(maxSpan, maxY - minY + 1);
            }
        }

        int topPad = Math.round(maxSpan * TOP_PAD_RATIO);
        int bottomPad = Math.round(maxSpan * BOTTOM_PAD_RATIO);
        int targetCropHeight = maxSpan + topPad + bottomPad;

        TextureRegion[] frames = new TextureRegion[paths.length];
        for (int i = 0; i < paths.length; i++) {
            Texture texture = textures[i];
            int cropHeight = Math.min(texture.getHeight(), targetCropHeight);
            int cropY = MathUtils.clamp(minYs[i] - topPad, 0, texture.getHeight() - cropHeight);
            frames[i] = new TextureRegion(texture, 0, cropY, texture.getWidth(), cropHeight);
        }

        Animation<TextureRegion> animation = new Animation<>(frameDuration, frames);
        animation.setPlayMode(Animation.PlayMode.LOOP);
        return animation;
    }

    private static int findTopOpaqueRow(Pixmap pixmap, int width, int height) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if ((pixmap.getPixel(x, y) & 0xFF) > 10) {
                    return y;
                }
            }
        }
        return 0;
    }

    private static int findBottomOpaqueRow(Pixmap pixmap, int width, int height) {
        for (int y = height - 1; y >= 0; y--) {
            for (int x = 0; x < width; x++) {
                if ((pixmap.getPixel(x, y) & 0xFF) > 10) {
                    return y;
                }
            }
        }
        return height - 1;
    }

    public void update(float delta, float mapWidth, float mapHeight, CollisionChecker collisionChecker) {
        float dx = 0f;
        float dy = 0f;

        if (Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT)) dx -= 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT)) dx += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP)) dy += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN)) dy -= 1f;

        boolean running = Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
                || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT);
        update(delta, dx, dy, mapWidth, mapHeight, collisionChecker, running);
    }

    public void update(float delta, float inputX, float inputY, GameMap map) {
        update(delta, inputX, inputY, map, false);
    }

    public void update(float delta, float inputX, float inputY, GameMap map, boolean running) {
        update(delta, inputX, inputY, map.getWidth(), map.getHeight(),
            bounds -> map.isBlocked(bounds.x, bounds.y, bounds.width, bounds.height), running);
    }

    private void update(float delta, float dx, float dy, float mapWidth, float mapHeight,
                        CollisionChecker collisionChecker, boolean running) {
        if (pickTimer > 0f) {
            pickTimer = Math.max(0f, pickTimer - delta);
            moving = false;
            stamina = Math.min(MAX_STAMINA, stamina + STAMINA_REGEN * delta);
            return;
        }

        moving = dx != 0f || dy != 0f;
        if (!running) sprintExhausted = false;
        boolean sprintRequested = running && moving;
        boolean sprinting = sprintRequested && !sprintExhausted && stamina > 0f;
        if (sprinting) {
            stamina = Math.max(0f, stamina - SPRINT_STAMINA_DRAIN * delta);
            if (stamina == 0f) sprintExhausted = true;
        } else {
            stamina = Math.min(MAX_STAMINA, stamina + STAMINA_REGEN * delta);
        }

        if (!moving) {
            stateTime = 0f;
            return;
        }

        float moveSpeed = sprinting ? RUN_SPEED : MOVE_SPEED;
        stateTime += delta * moveSpeed / MOVE_SPEED;
        updateFacing(dx, dy);

        if (dx != 0f && dy != 0f) {
            float invSqrt2 = 1f / (float) Math.sqrt(2.0);
            dx *= invSqrt2;
            dy *= invSqrt2;
        }

        float oldX = bounds.x;
        bounds.x = MathUtils.clamp(oldX + dx * moveSpeed * delta, 0f, mapWidth - bounds.width);
        if (collisionChecker.isBlocked(bounds)) bounds.x = oldX;

        float oldY = bounds.y;
        bounds.y = MathUtils.clamp(oldY + dy * moveSpeed * delta, 0f, mapHeight - bounds.height);
        if (collisionChecker.isBlocked(bounds)) bounds.y = oldY;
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
        float drawX = bounds.x + (bounds.width - drawWidth) / 2f;
        batch.draw(frame, drawX, bounds.y, drawWidth, DRAW_HEIGHT);
    }

    /** Plays the directional pick-up pose facing toward the target ground item. */
    public void startPick(float targetX, float targetY) {
        float dx = targetX - getCenterX();
        float dy = targetY - getCenterY();
        if (dx != 0f || dy != 0f) {
            updateFacing(dx, dy);
        }
        pickTimer = PICK_DURATION;
        moving = false;
        stateTime = 0f;
    }

    public boolean isPicking() {
        return pickTimer > 0f;
    }

    public boolean isMoving() {
        return moving;
    }

    public float getStamina() {
        return stamina;
    }

    public float getMaxStamina() {
        return MAX_STAMINA;
    }

    /** World X of Thon Chey's shoulder bag based on his current facing direction. */
    public float getBagX() {
        switch (facing) {
            case LEFT:
                return getCenterX() + 8f;
            case RIGHT:
                return getCenterX() - 8f;
            case UP:
                return getCenterX() - 7f;
            case DOWN:
            default:
                return getCenterX() + 7f;
        }
    }

    /** Height of Thon Chey's bag above ground Y (bounds.y). */
    public float getBagHeight() {
        return 19f;
    }

    /** Horizontal direction (+1 right, -1 left) pointing outward from the bag side. */
    public float getBagDropDirectionX() {
        return (facing == Direction.RIGHT || facing == Direction.UP) ? -1f : 1f;
    }

    private TextureRegion getCurrentFrame() {
        if (pickTimer > 0f) {
            switch (facing) {
                case UP:
                    return pickBack;
                case LEFT:
                    return pickLeft;
                case RIGHT:
                    return pickRight;
                case DOWN:
                default:
                    return pickFront;
            }
        }
        if (!moving) {
            return facing == Direction.UP ? idleBack : idleFront;
        }
        Animation<TextureRegion> animation;
        switch (facing) {
            case UP:
                animation = walkUp;
                break;
            case LEFT:
                animation = walkLeft;
                break;
            case RIGHT:
                animation = walkRight;
                break;
            case DOWN:
            default:
                animation = walkDown;
                break;
        }
        return animation.getKeyFrame(stateTime, true);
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

    public Rectangle getBounds() {
        return bounds;
    }

    @Override
    public float getSortY() {
        return bounds.y;
    }

    @Override
    public void draw(Batch batch) {
        render(batch);
    }

    public void dispose() {
        for (Texture texture : loadedTextures) {
            texture.dispose();
        }
    }
}
