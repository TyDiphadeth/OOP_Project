package com.thon.chey.map.mlusla;

import com.badlogic.gdx.Gdx;
import com.thon.chey.entity.Player;
import com.thon.chey.map.GameMap;
import com.thon.chey.map.SortedDrawable;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;

/**
 * Spawns, updates, and manages falling and grounded horse poop (from Setthi's horse)
 * and mlu-sla (from Thon Chey's shoulder bag).
 */
public class DroppedItemManager implements Disposable {

    private static final int MAX_POOP_DROPS = 5;
    private static final int MAX_MLU_SLA_DROPS = 10;

    private static final float POOP_FIRST_RUN_DELAY = 0.5f;
    private static final float POOP_RUN_INTERVAL = 1.0f;
    private static final float MLU_SLA_DROP_DISTANCE = 200f;

    private static final float POOP_FALL_FRAME_DURATION = 0.11f;
    private static final float MLU_SLA_FALL_FRAME_DURATION = 0.07f;

    private static final float POOP_DRAW_HEIGHT = 40f;
    private static final float POOP_GROUND_Y_OFFSET = -2f;
    private static final float MLU_SLA_DRAW_HEIGHT = 18f;
    private static final float MLU_SLA_POP_VZ = 24f;
    private static final float MLU_SLA_GRAVITY = -240f;

    private static final float MAP_EDGE_MARGIN = 10f;

    private final Array<Texture> loadedTextures = new Array<>();
    private final Animation<TextureRegion> poopFallAnim;
    private final TextureRegion poopGroundFrame;
    private final Animation<TextureRegion> mluSlaFallAnim;
    private final TextureRegion mluSlaGroundFrame;

    private final Array<DroppedItem> items = new Array<>();
    private boolean droppedPoopOnStop = false;
    private float poopRunTimer = POOP_RUN_INTERVAL - POOP_FIRST_RUN_DELAY;
    private float mluSlaDistanceSinceDrop = 0f;
    private float lastPlayerX;
    private float lastPlayerY;
    private boolean hasPlayerPosition = false;

    private int poopDroppedCount = 0;
    private int mluSlaDroppedCount = 0;
    private int pickedPoopCount = 0;
    private int pickedMluSlaCount = 0;

    public DroppedItemManager() {
        TextureRegion[] poopFallFrames = new TextureRegion[] {
                loadFullFrame("tilemaps/templates/objects/horse-poop/poop1.png"),
                loadFullFrame("tilemaps/templates/objects/horse-poop/poop2.png"),
                loadFullFrame("tilemaps/templates/objects/horse-poop/poop3.png")
        };
        poopFallAnim = new Animation<>(POOP_FALL_FRAME_DURATION, poopFallFrames);
        poopFallAnim.setPlayMode(Animation.PlayMode.NORMAL);
        poopGroundFrame = loadFullFrame("tilemaps/templates/objects/horse-poop/poop4.png");

        TextureRegion[] mluSlaAll = loadCroppedFrames(
                "tilemaps/templates/objects/mul-sla/mlu-sla1.png",
                "tilemaps/templates/objects/mul-sla/mlu-sla2.png",
                "tilemaps/templates/objects/mul-sla/mlu-sla3.png",
                "tilemaps/templates/objects/mul-sla/mlu-sla4.png",
                "tilemaps/templates/objects/mul-sla/mlu-sla5.png",
                "tilemaps/templates/objects/mul-sla/mlu-sla6.png",
                "tilemaps/templates/objects/mul-sla/mlu-sla7.png",
                "tilemaps/templates/objects/mul-sla/mlu-sla8.png"
        );
        TextureRegion[] mluSlaFallFrames = new TextureRegion[7];
        System.arraycopy(mluSlaAll, 0, mluSlaFallFrames, 0, 7);
        mluSlaFallAnim = new Animation<>(MLU_SLA_FALL_FRAME_DURATION, mluSlaFallFrames);
        mluSlaFallAnim.setPlayMode(Animation.PlayMode.LOOP);
        mluSlaGroundFrame = mluSlaAll[7];
    }

    public void update(float delta, SetthiHorseNpc setthi, Player player, boolean playerAppeared, GameMap map) {
        // 1) Horse poop: at most 3 total — drops 1 when Setthi stops (IDLE) and the rest when Setthi starts running again (RUN_TO_EXIT)
        if (poopDroppedCount < MAX_POOP_DROPS) {
            SetthiHorseNpc.State state = setthi.getState();
            if (!droppedPoopOnStop && state == SetthiHorseNpc.State.IDLE) {
                droppedPoopOnStop = true;
                if (spawnHorsePoop(setthi, map)) {
                    poopDroppedCount++;
                }
            } else if (state == SetthiHorseNpc.State.RUN_TO_EXIT) {
                poopRunTimer += delta;
                if (poopRunTimer >= POOP_RUN_INTERVAL) {
                    poopRunTimer -= POOP_RUN_INTERVAL;
                    if (spawnHorsePoop(setthi, map)) {
                        poopDroppedCount++;
                    }
                }
            }
        }

        // 2) Mlu-sla: at most 10 total — drop one after every short stretch of walking.
        if (playerAppeared && !hasPlayerPosition) {
            lastPlayerX = player.getX();
            lastPlayerY = player.getY();
            hasPlayerPosition = true;
        } else if (playerAppeared) {
            float dx = player.getX() - lastPlayerX;
            float dy = player.getY() - lastPlayerY;
            lastPlayerX = player.getX();
            lastPlayerY = player.getY();

            if (player.isMoving() && mluSlaDroppedCount < MAX_MLU_SLA_DROPS) {
                mluSlaDistanceSinceDrop += (float) Math.sqrt(dx * dx + dy * dy);
                if (mluSlaDistanceSinceDrop >= MLU_SLA_DROP_DISTANCE) {
                    mluSlaDistanceSinceDrop -= MLU_SLA_DROP_DISTANCE;
                    spawnMluSla(player, map);
                    mluSlaDroppedCount++;
                }
            }
        }

        // 3) Advance falling animations and gravity
        for (int i = 0; i < items.size; i++) {
            items.get(i).update(delta);
        }
    }

    private boolean spawnHorsePoop(SetthiHorseNpc setthi, GameMap map) {
        float jitterX = MathUtils.random(-3f, 3f);
        float jitterY = MathUtils.random(-2f, 2f);
        float spawnX = setthi.getButtX() + jitterX;
        float spawnY = setthi.getGroundY() + jitterY;

        if (spawnX < MAP_EDGE_MARGIN || spawnX > map.getWidth() - MAP_EDGE_MARGIN
                || spawnY < MAP_EDGE_MARGIN || spawnY > map.getHeight() - MAP_EDGE_MARGIN) {
            return false;
        }

        items.add(new DroppedItem(
                DroppedItem.Type.HORSE_POOP,
                poopFallAnim,
                poopGroundFrame,
                POOP_DRAW_HEIGHT,
                POOP_GROUND_Y_OFFSET,
                spawnX,
                spawnY,
                0f,
                0f,
                0f,
                0f,
                MAP_EDGE_MARGIN,
                map.getWidth() - MAP_EDGE_MARGIN
        ));
        return true;
    }

    private void spawnMluSla(Player player, GameMap map) {
        float bagX = player.getBagX();
        float groundY = MathUtils.clamp(
                player.getY() + MathUtils.random(-3f, 3f),
                MAP_EDGE_MARGIN,
                map.getHeight() - MAP_EDGE_MARGIN
        );

        float dirX = player.getBagDropDirectionX();
        float vx = dirX * MathUtils.random(12f, 22f);
        // Approximate landing X (~0.5s air time); if blocked, drop straight down from the bag instead.
        float predictedLandX = bagX + vx * 0.5f;
        if (map.isBlocked(predictedLandX - 6f, groundY, 12f, 10f)) {
            vx = 0f;
            if (map.isBlocked(bagX - 6f, groundY, 12f, 10f)) {
                bagX = player.getCenterX();
            }
        }

        items.add(new DroppedItem(
                DroppedItem.Type.MLU_SLA,
                mluSlaFallAnim,
                mluSlaGroundFrame,
                MLU_SLA_DRAW_HEIGHT,
                0f,
                bagX,
                groundY,
                player.getBagHeight(),
                vx,
                MLU_SLA_POP_VZ,
                MLU_SLA_GRAVITY,
                MAP_EDGE_MARGIN,
                map.getWidth() - MAP_EDGE_MARGIN
        ));
    }

    /** Returns the closest grounded item within maxRadius of (px, py), or null if none are in reach. */
    public DroppedItem findNearestPickable(float px, float py, float maxRadius) {
        float bestDist2 = maxRadius * maxRadius;
        DroppedItem best = null;
        for (int i = 0; i < items.size; i++) {
            DroppedItem item = items.get(i);
            if (!item.isPickable()) continue;
            float dx = item.getX() - px;
            float dy = (item.getGroundY() + 4f) - py;
            float dist2 = dx * dx + dy * dy;
            if (dist2 <= bestDist2) {
                bestDist2 = dist2;
                best = item;
            }
        }
        return best;
    }

    public boolean collect(DroppedItem item) {
        if (item == null || !item.isPickable()) return false;
        if (!items.removeValue(item, true)) return false;

        if (item.getType() == DroppedItem.Type.HORSE_POOP) {
            pickedPoopCount++;
        } else {
            pickedMluSlaCount++;
        }
        return true;
    }

    public void appendTo(Array<SortedDrawable> drawables) {
        for (int i = 0; i < items.size; i++) {
            drawables.add(items.get(i));
        }
    }

    public int getPickedPoopCount() {
        return pickedPoopCount;
    }

    public int getPickedMluSlaCount() {
        return pickedMluSlaCount;
    }

    public int getMaxPoopDrops() {
        return MAX_POOP_DROPS;
    }

    public int getMaxMluSlaDrops() {
        return MAX_MLU_SLA_DROPS;
    }

    private TextureRegion loadFullFrame(String path) {
        Texture texture = new Texture(Gdx.files.internal(path));
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        loadedTextures.add(texture);
        return new TextureRegion(texture);
    }

    /**
     * Crops a sequence of frames to their shared opaque vertical bounds so tall transparent
     * canvases (such as mlu-sla1..8 at 340x1530) render at a clean, consistent world scale.
     */
    private TextureRegion[] loadCroppedFrames(String... paths) {
        Texture[] textures = new Texture[paths.length];
        int minY = Integer.MAX_VALUE;
        int maxY = -1;

        for (int i = 0; i < paths.length; i++) {
            Pixmap pixmap = new Pixmap(Gdx.files.internal(paths[i]));
            int width = pixmap.getWidth();
            int height = pixmap.getHeight();
            int top = findTopOpaqueRow(pixmap, width, height);
            int bottom = findBottomOpaqueRow(pixmap, width, height);
            if (bottom >= top) {
                minY = Math.min(minY, top);
                maxY = Math.max(maxY, bottom);
            }

            Texture texture = new Texture(pixmap);
            pixmap.dispose();
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            loadedTextures.add(texture);
            textures[i] = texture;
        }

        if (maxY < minY) {
            minY = 0;
            maxY = textures[0].getHeight() - 1;
        }

        int pad = 4;
        int cropY = Math.max(0, minY - pad);
        int cropBottom = Math.min(textures[0].getHeight() - 1, maxY + pad);
        int cropHeight = cropBottom - cropY + 1;

        TextureRegion[] regions = new TextureRegion[paths.length];
        for (int i = 0; i < paths.length; i++) {
            Texture t = textures[i];
            int safeH = Math.min(cropHeight, t.getHeight() - cropY);
            regions[i] = new TextureRegion(t, 0, cropY, t.getWidth(), safeH);
        }
        return regions;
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

    @Override
    public void dispose() {
        for (Texture texture : loadedTextures) {
            texture.dispose();
        }
    }
}
