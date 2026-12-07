package com.thon.chey;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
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
    private boolean moving;
    private float stateTime;

    public Player(float startX, float startY) {
        bounds = new Rectangle(startX, startY, HITBOX_WIDTH, HITBOX_HEIGHT);

        walkDown = loadAnimation(
            "characters/thonchey/run-down1.png",
            "characters/thonchey/run-down2.png",
            "characters/thonchey/run-down3.png"
        );
        walkUp = loadAnimation(
            "characters/thonchey/run-up1.png",
            "characters/thonchey/run-up2.png",
            "characters/thonchey/run-up3.png"
        );
        walkLeft = loadAnimation(
            "characters/thonchey/run-left1.png",
            "characters/thonchey/run-left2.png",
            "characters/thonchey/run-left3.png",
            "characters/thonchey/run-left4.png",
            "characters/thonchey/run-left5.png"
        );
        walkRight = loadAnimation(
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

    public void update(float delta, float mapWidth, float mapHeight, CollisionChecker collisionChecker) {
        float dx = 0f;
        float dy = 0f;

        if (Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT)) dx -= 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT)) dx += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP)) dy += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN)) dy -= 1f;

        update(delta, dx, dy, mapWidth, mapHeight, collisionChecker);
    }

    public void update(float delta, float inputX, float inputY, GameMap map) {
        update(delta, inputX, inputY, map.getWidth(), map.getHeight(),
            bounds -> map.isBlocked(bounds.x, bounds.y, bounds.width, bounds.height));
    }

    private void update(float delta, float dx, float dy, float mapWidth, float mapHeight,
                        CollisionChecker collisionChecker) {
        moving = dx != 0f || dy != 0f;
        if (!moving) {
            stateTime = 0f;
            return;
        }

        stateTime += delta;
        updateFacing(dx, dy);

        if (dx != 0f && dy != 0f) {
            float invSqrt2 = 1f / (float) Math.sqrt(2.0);
            dx *= invSqrt2;
            dy *= invSqrt2;
        }

        float oldX = bounds.x;
        bounds.x = MathUtils.clamp(oldX + dx * MOVE_SPEED * delta, 0f, mapWidth - bounds.width);
        if (collisionChecker.isBlocked(bounds)) bounds.x = oldX;

        float oldY = bounds.y;
        bounds.y = MathUtils.clamp(oldY + dy * MOVE_SPEED * delta, 0f, mapHeight - bounds.height);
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

    private TextureRegion getCurrentFrame() {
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
        return moving ? animation.getKeyFrame(stateTime, true) : animation.getKeyFrame(0f);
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
