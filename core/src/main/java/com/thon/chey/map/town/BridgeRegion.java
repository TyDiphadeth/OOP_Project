package com.thon.chey.map.town;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;

/**
 * Represents a bridge's walkable deck (overriding water tiles) and side railings.
 * Supports rotated vertical stone bridges (bridge.png) and sloped/arched horizontal bridges (bridge2.png).
 */
final class BridgeRegion {
    // Horizontal bridge (bridge2.png) ramp shape: flat across [20%..80%], sloping down at both ends.
    private static final float H_RAMP_OUTER = 0.04f;
    private static final float H_RAMP_INNER = 0.20f;
    private static final float H_RAMP_DROP_FRAC = 0.085f;
    private static final float H_DECK_BOT_FRAC = 0.40f;
    private static final float H_DECK_TOP_FRAC = 0.68f;
    private static final float H_TOP_RAIL_THICK_FRAC = 0.055f;
    private static final float H_ARCH_BASE_FRAC = 0.26f;

    final float x, y, w, h;
    final boolean vertical;

    // Straight world-space channel for vertical bridges so hugging either railing never snags at the ends.
    private final float vDeckLeftX;
    private final float vDeckRightX;
    private final float vLeftRailW;
    private final float vRightRailW;
    private final float vDeckMinY;
    private final float vDeckMaxY;
    private final float vRailMinY;
    private final float vRailMaxY;

    BridgeRegion(float x, float y, float w, float h, float rotationDeg) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.vertical = h > w;

        // Forward rotation used by batch.draw(..., -rotationDeg) around bottom-left (x, y).
        float rad = -rotationDeg * MathUtils.degreesToRadians;
        float cos = MathUtils.cos(rad);
        float sin = MathUtils.sin(rad);

        // Average rotated world X of the stone roadway center across bottom (t=0.15) and top (t=0.80),
        // biased slightly right to clear the arched left balustrade cleanly.
        float botCenterX = x + (0.66f * w) * cos - (0.15f * h) * sin;
        float topCenterX = x + (0.37f * w) * cos - (0.80f * h) * sin;
        float centerX = (botCenterX + topCenterX) * 0.5f + w * 0.03f;
        float halfDeckW = w * 0.165f;

        this.vDeckLeftX = centerX - halfDeckW;
        this.vDeckRightX = centerX + halfDeckW;
        this.vLeftRailW = Math.max(14f, w * 0.14f);
        this.vRightRailW = Math.max(10f, w * 0.08f);

        float midLocalX = 0.50f * w;
        this.vDeckMinY = y + midLocalX * sin + (0.04f * h) * cos;
        this.vDeckMaxY = y + midLocalX * sin + (0.90f * h) * cos;
        this.vRailMinY = y + midLocalX * sin + (0.10f * h) * cos;
        this.vRailMaxY = y + midLocalX * sin + (0.83f * h) * cos;
    }

    /** Downward Y drop along the sloped left/right ramps of the arched horizontal bridge (bridge2.png). */
    private float horizontalRampDrop(float worldX) {
        float xFrac = MathUtils.clamp((worldX - x) / w, 0f, 1f);
        float ramp = 0f;
        if (xFrac < H_RAMP_INNER) {
            ramp = MathUtils.clamp((H_RAMP_INNER - xFrac) / (H_RAMP_INNER - H_RAMP_OUTER), 0f, 1f);
        } else if (xFrac > 1f - H_RAMP_INNER) {
            ramp = MathUtils.clamp((xFrac - (1f - H_RAMP_INNER)) / (H_RAMP_INNER - H_RAMP_OUTER), 0f, 1f);
        }
        return ramp * h * H_RAMP_DROP_FRAC;
    }

    private float hDeckBotY(float worldX) {
        return y + h * H_DECK_BOT_FRAC - horizontalRampDrop(worldX);
    }

    private float hDeckTopY(float worldX) {
        return y + h * H_DECK_TOP_FRAC - horizontalRampDrop(worldX);
    }

    /**
     * True if the water overlap patch lies within the bridge's walkable span.
     * Slightly wider than the inner curb so smooth side-railing collision guides the player
     * instead of jagged 32x32 water tile corners.
     */
    boolean coversDeck(float rx0, float ry0, float rx1, float ry1) {
        if (vertical) {
            float slack = 10f;
            return rx0 >= vDeckLeftX - slack && rx1 <= vDeckRightX + slack
                    && ry0 >= vDeckMinY && ry1 <= vDeckMaxY;
        } else {
            float deckMinX = x + w * 0.01f;
            float deckMaxX = x + w * 0.99f;
            if (rx0 < deckMinX || rx1 > deckMaxX) return false;
            float midX = (rx0 + rx1) * 0.5f;
            float slack = 5f;
            return ry0 >= hDeckBotY(midX) - slack && ry1 <= hDeckTopY(midX) + slack;
        }
    }

    boolean hitsRailing(float rx, float ry, float rw, float rh) {
        float rx1 = rx + rw;
        float ry1 = ry + rh;

        if (vertical) {
            if (ry1 <= vRailMinY || ry >= vRailMaxY) return false;
            boolean hitLeft = rx < vDeckLeftX && rx1 > vDeckLeftX - vLeftRailW;
            boolean hitRight = rx1 > vDeckRightX && rx < vDeckRightX + vRightRailW;
            return hitLeft || hitRight;
        } else {
            float railMinX = x + w * H_RAMP_OUTER;
            float railMaxX = x + w * (1f - H_RAMP_OUTER);
            if (rx1 <= railMinX || rx >= railMaxX) return false;

            float sampleX = MathUtils.clamp((rx + rx1) * 0.5f, railMinX, railMaxX);
            float deckBot = hDeckBotY(sampleX);
            float deckTop = hDeckTopY(sampleX);
            float archBase = y + h * H_ARCH_BASE_FRAC;
            float topRailOuter = deckTop + h * H_TOP_RAIL_THICK_FRAC;

            boolean hitBottom = ry < deckBot && ry1 > archBase;
            boolean hitTop = ry1 > deckTop && ry < topRailOuter;
            return hitBottom || hitTop;
        }
    }

    // DEBUG HITBOXES: remove when deleting debug rendering
    void renderDebug(ShapeRenderer shapes) {
        if (vertical) {
            shapes.setColor(Color.LIME);
            shapes.rect(vDeckLeftX, vDeckMinY, vDeckRightX - vDeckLeftX, vDeckMaxY - vDeckMinY);
            shapes.setColor(Color.YELLOW);
            shapes.rect(vDeckLeftX - vLeftRailW, vRailMinY, vLeftRailW, vRailMaxY - vRailMinY);
            shapes.rect(vDeckRightX, vRailMinY, vRightRailW, vRailMaxY - vRailMinY);
        } else {
            float xL0 = x + w * H_RAMP_OUTER;
            float xL1 = x + w * H_RAMP_INNER;
            float xR1 = x + w * (1f - H_RAMP_INNER);
            float xR0 = x + w * (1f - H_RAMP_OUTER);

            float botEnd = hDeckBotY(xL0);
            float botMid = hDeckBotY(xL1);
            float topEnd = hDeckTopY(xL0);
            float topMid = hDeckTopY(xL1);
            float archBase = y + h * H_ARCH_BASE_FRAC;
            float topRailH = h * H_TOP_RAIL_THICK_FRAC;

            // Sloped walkable deck polygon (green)
            shapes.setColor(Color.LIME);
            shapes.polygon(new float[] {
                    xL0, botEnd,
                    xL1, botMid,
                    xR1, botMid,
                    xR0, botEnd,
                    xR0, topEnd,
                    xR1, topMid,
                    xL1, topMid,
                    xL0, topEnd
            });

            // Sloped top railing & sloped bottom railing/arch polygons (yellow)
            shapes.setColor(Color.YELLOW);
            shapes.polygon(new float[] {
                    xL0, topEnd,
                    xL1, topMid,
                    xR1, topMid,
                    xR0, topEnd,
                    xR0, topEnd + topRailH,
                    xR1, topMid + topRailH,
                    xL1, topMid + topRailH,
                    xL0, topEnd + topRailH
            });
            shapes.polygon(new float[] {
                    xL0, archBase,
                    xR0, archBase,
                    xR0, botEnd,
                    xR1, botMid,
                    xL1, botMid,
                    xL0, botEnd
            });
        }
    }
}
