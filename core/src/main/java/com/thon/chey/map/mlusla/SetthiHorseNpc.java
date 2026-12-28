package com.thon.chey.map.mlusla;

import com.badlogic.gdx.Gdx;
import com.thon.chey.map.SortedDrawable;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;

/**
 * NPC for Setthi riding a horse:
 *   1. Rides (run animation) from the top-left corner along the road to the fork ("separate way").
 *   2. Plays the stop animation while braking smoothly to a halt at the separate way.
 *   3. Waits at the fork until the conversation is finished.
 *   4. Plays the rise animation once, then rides out along the road.
 */
public class SetthiHorseNpc implements SortedDrawable, Disposable {

    public enum State {
        RUN_TO_FORK,
        STOPPING,
        IDLE,
        RISING,
        RUN_TO_EXIT,
        FINISHED
    }

    // ======================= THINGS YOU CAN CHANGE =======================
    // Waypoints in map pixels ((0,0) = bottom-left, map is 960 x 640).
    // Start at the top-left corner of the road.
    private static final float START_X = 32f;
    private static final float START_Y = 636f;
    // Stop at the separate way (Y-junction on the road).
    private static final float STOP_X = 416f;
    private static final float STOP_Y = 300f;
    // Continue straight along the road past the bottom-right corner (940, 20) until off-map.
    private static final float END_X = 1045f;
    private static final float END_Y = -36f;

    // Movement and timing
    private static final float RUN_SPEED = 120f;
    // Animation speeds (seconds per frame)
    private static final float RUN_FRAME_DURATION = 0.09f;
    private static final float STOP_FRAME_DURATION = 0.11f;
    private static final float IDLE_FRAME_DURATION = 0.14f;
    private static final float RISE_FRAME_DURATION = 0.10f;

    // Visual size (314x314 sprites have top padding, so 110px tall gives ~77px visible horse + rider)
    private static final float DRAW_HEIGHT = 110f;
    // =====================================================================

    private final Array<Texture> loadedTextures = new Array<>();
    private final Animation<TextureRegion> runAnim;
    private final Animation<TextureRegion> stopAnim;
    private final Animation<TextureRegion> idleAnim;
    private final Animation<TextureRegion> riseAnim;

    private final float totalDistToStop;
    private final float brakingDistance;

    private State state = State.RUN_TO_FORK;
    private float x = START_X;
    private float y = START_Y;
    private float brakeStartX;
    private float brakeStartY;
    private float stateTime;
    private boolean passedHalfway;

    public SetthiHorseNpc() {
        runAnim = loadAnimation(RUN_FRAME_DURATION, Animation.PlayMode.LOOP,
                "npc/setthi-horse/run1.png",
                "npc/setthi-horse/run2.png",
                "npc/setthi-horse/run3.png",
                "npc/setthi-horse/run4.png",
                "npc/setthi-horse/run5.png",
                "npc/setthi-horse/run7.png"
        );
        stopAnim = loadAnimation(STOP_FRAME_DURATION, Animation.PlayMode.NORMAL,
                "npc/setthi-horse/stop1.png",
                "npc/setthi-horse/stop2.png",
                "npc/setthi-horse/stop3.png",
                "npc/setthi-horse/stop4.png",
                "npc/setthi-horse/stop5.png",
                "npc/setthi-horse/stop6.png"
        );
        idleAnim = loadAnimation(IDLE_FRAME_DURATION, Animation.PlayMode.LOOP,
                "npc/setthi-horse/idle1.png",
                "npc/setthi-horse/idle2.png",
                "npc/setthi-horse/idle3.png",
                "npc/setthi-horse/idle4.png",
                "npc/setthi-horse/idle5.png",
                "npc/setthi-horse/idle6.png",
                "npc/setthi-horse/idle7.png",
                "npc/setthi-horse/idle8.png"
        );
        riseAnim = loadAnimation(RISE_FRAME_DURATION, Animation.PlayMode.NORMAL,
                "npc/setthi-horse/rise1.png",
                "npc/setthi-horse/rise2.png",
                "npc/setthi-horse/rise3.png",
                "npc/setthi-horse/rise4.png",
                "npc/setthi-horse/rise5.png",
                "npc/setthi-horse/rise6.png",
                "npc/setthi-horse/rise7.png",
                "npc/setthi-horse/rise8.png"
        );

        totalDistToStop = Vector2.dst(START_X, START_Y, STOP_X, STOP_Y);
        // Constant deceleration from RUN_SPEED to 0 over the stop animation's duration
        brakingDistance = Math.min(0.5f * RUN_SPEED * stopAnim.getAnimationDuration(), totalDistToStop * 0.45f);
    }

    private Animation<TextureRegion> loadAnimation(float frameDuration, Animation.PlayMode playMode, String... paths) {
        TextureRegion[] frames = new TextureRegion[paths.length];
        for (int i = 0; i < paths.length; i++) {
            Texture texture = new Texture(Gdx.files.internal(paths[i]));
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            loadedTextures.add(texture);
            frames[i] = new TextureRegion(texture);
        }
        Animation<TextureRegion> animation = new Animation<>(frameDuration, frames);
        animation.setPlayMode(playMode);
        return animation;
    }

    public void update(float delta) {
        if (state == State.FINISHED) return;

        stateTime += delta;

        switch (state) {
            case RUN_TO_FORK:
                updateRunToFork(delta);
                break;
            case STOPPING:
                updateStopping();
                break;
            case IDLE:
                break;
            case RISING:
                if (riseAnim.isAnimationFinished(stateTime)) {
                    enterState(State.RUN_TO_EXIT);
                }
                break;
            case RUN_TO_EXIT:
                updateRunToExit(delta);
                break;
            case FINISHED:
                break;
        }
    }
    /// skip intro for thon chey lost the route
    public void jumpToFork() {
        x = STOP_X;
        y = STOP_Y;
        passedHalfway = true;
        enterState(State.IDLE);
    }

    private void updateRunToFork(float delta) {
        float dx = STOP_X - x;
        float dy = STOP_Y - y;
        float remaining = (float) Math.sqrt(dx * dx + dy * dy);
        float step = RUN_SPEED * delta;

        if (remaining <= brakingDistance || remaining - step <= brakingDistance) {
            // Advance exactly to the braking point (if not already past it) and start stopping
            if (remaining > brakingDistance && remaining > 0f) {
                float move = remaining - brakingDistance;
                x += (dx / remaining) * move;
                y += (dy / remaining) * move;
            }
            checkHalfway();
            brakeStartX = x;
            brakeStartY = y;
            enterState(State.STOPPING);
            return;
        }

        x += (dx / remaining) * step;
        y += (dy / remaining) * step;
        checkHalfway();
    }

    private void updateStopping() {
        float duration = stopAnim.getAnimationDuration();
        float t = Math.min(stateTime / duration, 1f);
        // Smooth ease-out deceleration so velocity matches RUN_SPEED at t=0 and 0 at t=1
        float eased = 1f - (1f - t) * (1f - t);
        x = brakeStartX + (STOP_X - brakeStartX) * eased;
        y = brakeStartY + (STOP_Y - brakeStartY) * eased;
        checkHalfway();

        if (stateTime >= duration) {
            x = STOP_X;
            y = STOP_Y;
            passedHalfway = true;
            enterState(State.IDLE);
        }
    }

    private void updateRunToExit(float delta) {
        float dx = END_X - x;
        float dy = END_Y - y;
        float remaining = (float) Math.sqrt(dx * dx + dy * dy);
        float step = RUN_SPEED * delta;

        if (remaining <= step) {
            x = END_X;
            y = END_Y;
            enterState(State.FINISHED);
            return;
        }

        x += (dx / remaining) * step;
        y += (dy / remaining) * step;
    }

    private void checkHalfway() {
        if (!passedHalfway && Vector2.dst(START_X, START_Y, x, y) >= totalDistToStop * 0.5f) {
            passedHalfway = true;
        }
    }

    private void enterState(State next) {
        state = next;
        stateTime = 0f;
    }

    private TextureRegion getCurrentFrame() {
        switch (state) {
            case RUN_TO_FORK:
            case RUN_TO_EXIT:
                return runAnim.getKeyFrame(stateTime, true);
            case STOPPING:
                return stopAnim.getKeyFrame(stateTime, false);
            case IDLE:
                return idleAnim.getKeyFrame(stateTime, true);
            case RISING:
                return riseAnim.getKeyFrame(stateTime, false);
            case FINISHED:
            default:
                return null;
        }
    }

    @Override
    public float getSortY() {
        return y;
    }

    @Override
    public void draw(Batch batch) {
        if (state == State.FINISHED) return;
        TextureRegion frame = getCurrentFrame();
        if (frame == null) return;

        float aspect = (float) frame.getRegionWidth() / frame.getRegionHeight();
        float drawWidth = DRAW_HEIGHT * aspect;
        float drawX = x - drawWidth / 2f;
        batch.draw(frame, drawX, y, drawWidth, DRAW_HEIGHT);
    }

    public boolean hasPassedHalfway() {
        return passedHalfway;
    }

    public void startDeparture() {
        if (state == State.IDLE) {
            enterState(State.RISING);
        }
    }

    public boolean hasStopped() {
        return state == State.IDLE
                || state == State.RISING
                || state == State.RUN_TO_EXIT
                || state == State.FINISHED;
    }

    public boolean isFinished() {
        return state == State.FINISHED;
    }

    public State getState() {
        return state;
    }

    public float getX() {
        return x;
    }

    public float getY() {
        return y;
    }

    /** Approximate world X directly under the horse's rear/tail. */
    public float getButtX() {
        return x - 26f;
    }

    /** Ground Y at the horse's hooves. */
    public float getGroundY() {
        return y + 2f;
    }

    public boolean isMoving() {
        return state == State.RUN_TO_FORK || state == State.STOPPING || state == State.RUN_TO_EXIT;
    }

    @Override
    public void dispose() {
        for (Texture texture : loadedTextures) {
            texture.dispose();
        }
    }
}
