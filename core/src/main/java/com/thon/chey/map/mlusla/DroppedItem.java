package com.thon.chey.map.mlusla;

import com.badlogic.gdx.graphics.g2d.Animation;
import com.thon.chey.map.SortedDrawable;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;

/**
 * A world object (horse poop or mlu-sla) that falls onto the ground and then becomes pickable by Thon Chey.
 */
public class DroppedItem implements SortedDrawable {

    public enum Type {
        HORSE_POOP,
        MLU_SLA
    }

    private final Type type;
    private final Animation<TextureRegion> fallAnim;
    private final TextureRegion groundFrame;
    private final float drawHeight;
    private final float groundYOffset;
    private final float groundY;
    private final float gravity;
    private final float minX;
    private final float maxX;

    private float x;
    private float height;
    private float vx;
    private float vz;
    private float stateTime;
    private boolean grounded;

    public DroppedItem(
            Type type,
            Animation<TextureRegion> fallAnim,
            TextureRegion groundFrame,
            float drawHeight,
            float groundYOffset,
            float startX,
            float groundY,
            float startHeight,
            float vx,
            float vz,
            float gravity,
            float minX,
            float maxX) {
        this.type = type;
        this.fallAnim = fallAnim;
        this.groundFrame = groundFrame;
        this.drawHeight = drawHeight;
        this.groundYOffset = groundYOffset;
        this.x = MathUtils.clamp(startX, minX, maxX);
        this.groundY = groundY;
        this.height = startHeight;
        this.vx = vx;
        this.vz = vz;
        this.gravity = gravity;
        this.minX = minX;
        this.maxX = maxX;
    }

    public void update(float delta) {
        if (grounded) return;

        stateTime += delta;
        if (type == Type.HORSE_POOP) {
            if (fallAnim.isAnimationFinished(stateTime)) {
                grounded = true;
            }
        } else {
            x = MathUtils.clamp(x + vx * delta, minX, maxX);
            vz += gravity * delta;
            height += vz * delta;
            if (height <= 0f) {
                height = 0f;
                vx = 0f;
                vz = 0f;
                grounded = true;
            }
        }
    }

    public Type getType() {
        return type;
    }

    public boolean isPickable() {
        return grounded;
    }

    public float getX() {
        return x;
    }

    public float getGroundY() {
        return groundY;
    }

    public float getPromptY() {
        return groundY + (type == Type.HORSE_POOP ? 22f : 20f);
    }

    @Override
    public float getSortY() {
        // While falling, draw slightly in front so it is clearly visible dropping from the horse or bag;
        // once resting on the ground, sort slightly behind feet so characters walk cleanly past it.
        return grounded ? groundY + 4f : groundY - 0.5f;
    }

    @Override
    public void draw(Batch batch) {
        TextureRegion frame = grounded
                ? groundFrame
                : fallAnim.getKeyFrame(stateTime, type == Type.MLU_SLA);
        float aspect = (float) frame.getRegionWidth() / frame.getRegionHeight();
        float drawWidth = drawHeight * aspect;
        batch.draw(frame, x - drawWidth / 2f, groundY + height + groundYOffset, drawWidth, drawHeight);
    }
}
