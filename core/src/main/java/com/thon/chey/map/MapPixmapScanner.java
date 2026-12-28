package com.thon.chey.map;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.maps.tiled.TiledMapTile;
import com.badlogic.gdx.maps.tiled.TiledMapTileLayer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.ObjectMap;

/**
 * Temporary load-time pixel inspector used by {@link GameMap} subclasses to derive tight
 * collision bounds and ground baselines for buildings, trees, fences, and archway gates.
 */
public final class MapPixmapScanner implements Disposable {

    public static final class SpriteBounds {
        public final float bottomPad;
        public final float baseMinX;
        public final float baseMaxX;
        public final float trunkCenterX;

        public SpriteBounds(float bottomPad, float baseMinX, float baseMaxX, float trunkCenterX) {
            this.bottomPad = bottomPad;
            this.baseMinX = baseMinX;
            this.baseMaxX = baseMaxX;
            this.trunkCenterX = trunkCenterX;
        }
    }

    public static final class TileOpaqueBox {
        public static final TileOpaqueBox EMPTY = new TileOpaqueBox(true, 0, 0, 0, 0);
        public final boolean empty;
        public final float minX, maxX, minY, maxY;

        public TileOpaqueBox(boolean empty, float minX, float maxX, float minY, float maxY) {
            this.empty = empty;
            this.minX = minX;
            this.maxX = maxX;
            this.minY = minY;
            this.maxY = maxY;
        }

        public float width() { return empty ? 0f : (maxX - minX); }
        public float height() { return empty ? 0f : (maxY - minY); }
    }

    private final ObjectMap<Texture, Pixmap> pixmaps = new ObjectMap<>();
    private final ObjectMap<Texture, Boolean> shouldDispose = new ObjectMap<>();
    private final ObjectMap<Texture, SpriteBounds> buildingCache = new ObjectMap<>();
    private final ObjectMap<Texture, SpriteBounds> treeCache = new ObjectMap<>();
    private final ObjectMap<TiledMapTile, TileOpaqueBox> rawTileCache = new ObjectMap<>();

    private Pixmap getPixmap(Texture texture) {
        Pixmap pm = pixmaps.get(texture);
        if (pm != null) return pm;
        TextureData data = texture.getTextureData();
        if (!data.isPrepared()) data.prepare();
        pm = data.consumePixmap();
        pixmaps.put(texture, pm);
        shouldDispose.put(texture, data.disposePixmap());
        return pm;
    }

    public SpriteBounds scanBuilding(TextureRegion region) {
        Texture tex = region.getTexture();
        SpriteBounds base = buildingCache.get(tex);
        if (base == null) {
            Pixmap pm = getPixmap(tex);
            int w = pm.getWidth(), h = pm.getHeight();
            int step = Math.max(1, w / 120);
            int minY = h, maxY = -1;
            int minX = w, maxX = -1;
            for (int py = 0; py < h; py += step) {
                for (int px = 0; px < w; px += step) {
                    if ((pm.getPixel(px, py) & 0xFF) > 200) {
                        if (py < minY) minY = py;
                        if (py > maxY) maxY = py;
                        if (px < minX) minX = px;
                        if (px > maxX) maxX = px;
                    }
                }
            }
            if (maxY < minY) {
                base = new SpriteBounds(0.08f, 0.1f, 0.9f, 0.5f);
            } else {
                // Skip narrow protruding front staircases to find where the actual house stilts/foundation start.
                float fullSpanX = Math.max(1f, maxX - minX);
                int bodyMaxY = maxY;
                for (int py = maxY; py >= minY; py -= step) {
                    int rowMinX = w, rowMaxX = -1;
                    for (int px = 0; px < w; px += step) {
                        if ((pm.getPixel(px, py) & 0xFF) > 200) {
                            if (px < rowMinX) rowMinX = px;
                            if (px > rowMaxX) rowMaxX = px;
                        }
                    }
                    if (rowMaxX >= rowMinX && (rowMaxX - rowMinX) >= fullSpanX * 0.50f) {
                        bodyMaxY = py;
                        break;
                    }
                }

                int baseTopY = Math.max(minY, bodyMaxY - Math.round((bodyMaxY - minY) * 0.26f));
                int bMinX = w, bMaxX = -1;
                for (int py = baseTopY; py <= bodyMaxY; py += step) {
                    for (int px = 0; px < w; px += step) {
                        if ((pm.getPixel(px, py) & 0xFF) > 200) {
                            if (px < bMinX) bMinX = px;
                            if (px > bMaxX) bMaxX = px;
                        }
                    }
                }
                float botPad = (h - 1 - bodyMaxY) / (float) h;
                float minXF = bMaxX >= bMinX ? bMinX / (float) w : 0.1f;
                float maxXF = bMaxX >= bMinX ? bMaxX / (float) w : 0.9f;
                base = new SpriteBounds(botPad, minXF, maxXF, (minXF + maxXF) * 0.5f);
            }
            buildingCache.put(tex, base);
        }
        if (region.isFlipX()) {
            return new SpriteBounds(base.bottomPad, 1f - base.baseMaxX, 1f - base.baseMinX, 1f - base.trunkCenterX);
        }
        return base;
    }

    public SpriteBounds scanTree(TextureRegion region) {
        Texture tex = region.getTexture();
        SpriteBounds base = treeCache.get(tex);
        if (base == null) {
            Pixmap pm = getPixmap(tex);
            int w = pm.getWidth(), h = pm.getHeight();
            int step = Math.max(1, w / 120);
            int minY = h, maxY = -1;
            for (int py = 0; py < h; py += step) {
                for (int px = 0; px < w; px += step) {
                    if ((pm.getPixel(px, py) & 0xFF) > 200) {
                        if (py < minY) minY = py;
                        if (py > maxY) maxY = py;
                    }
                }
            }
            if (maxY < minY) {
                base = new SpriteBounds(0.05f, 0.4f, 0.6f, 0.5f);
            } else {
                int baseTopY = maxY - Math.round((maxY - minY) * 0.12f);
                long sumX = 0;
                int countX = 0;
                for (int py = baseTopY; py <= maxY; py += step) {
                    for (int px = 0; px < w; px += step) {
                        if ((pm.getPixel(px, py) & 0xFF) > 200) {
                            sumX += px;
                            countX++;
                        }
                    }
                }
                float botPad = (h - 1 - maxY) / (float) h;
                float cx = countX > 0 ? (sumX / (float) countX) / w : 0.5f;
                base = new SpriteBounds(botPad, cx - 0.1f, cx + 0.1f, cx);
            }
            treeCache.put(tex, base);
        }
        if (region.isFlipX()) {
            return new SpriteBounds(base.bottomPad, 1f - base.baseMaxX, 1f - base.baseMinX, 1f - base.trunkCenterX);
        }
        return base;
    }

    public TileOpaqueBox scanCell(TiledMapTileLayer.Cell cell) {
        TiledMapTile tile = cell.getTile();
        TileOpaqueBox raw = rawTileCache.get(tile);
        TextureRegion region = tile.getTextureRegion();
        int rw = region.getRegionWidth();
        int rh = region.getRegionHeight();

        if (raw == null) {
            Pixmap pm = getPixmap(region.getTexture());
            int rx = region.getRegionX();
            int ry = region.getRegionY();
            int minX = rw, maxX = -1, minYFromBottom = rh, maxYFromBottom = -1;
            for (int y = 0; y < rh; y++) {
                for (int x = 0; x < rw; x++) {
                    int alpha = pm.getPixel(rx + x, ry + y) & 0xFF;
                    if (alpha > 40) {
                        int yBottom = rh - 1 - y;
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (yBottom < minYFromBottom) minYFromBottom = yBottom;
                        if (yBottom > maxYFromBottom) maxYFromBottom = yBottom;
                    }
                }
            }
            raw = maxX < minX
                    ? TileOpaqueBox.EMPTY
                    : new TileOpaqueBox(false, minX, maxX + 1, minYFromBottom, maxYFromBottom + 1);
            rawTileCache.put(tile, raw);
        }

        if (raw.empty) return raw;
        float minX = raw.minX, maxX = raw.maxX, minY = raw.minY, maxY = raw.maxY;
        if (cell.getFlipHorizontally()) {
            float nMinX = rw - maxX;
            float nMaxX = rw - minX;
            minX = nMinX;
            maxX = nMaxX;
        }
        if (cell.getFlipVertically()) {
            float nMinY = rh - maxY;
            float nMaxY = rh - minY;
            minY = nMinY;
            maxY = nMaxY;
        }
        return new TileOpaqueBox(false, minX, maxX, minY, maxY);
    }

    public boolean isCellPixelTransparent(TiledMapTileLayer.Cell cell, int localX, int yFromBottom) {
        int rgba = sampleCellRgba(cell, localX, yFromBottom);
        return (rgba & 0xFF) <= 40;
    }

    /**
     * Computes the tight bounding box of visible blue water pixels in {@code waterCell}, excluding
     * dry shore pixels (sand/dirt) and any pixels covered by opaque land tiles painted above it.
     */
    public TileOpaqueBox scanVisibleWaterCell(TiledMapTileLayer.Cell waterCell, Array<TiledMapTileLayer.Cell> coveringCells) {
        TextureRegion region = waterCell.getTile().getTextureRegion();
        int rw = region.getRegionWidth();
        int rh = region.getRegionHeight();

        int minX = rw, maxX = -1, minY = rh, maxY = -1;
        int exposedCount = 0;

        for (int dy = 0; dy < rh; dy++) {
            for (int dx = 0; dx < rw; dx++) {
                int rgba = sampleCellRgba(waterCell, dx, dy);
                int a = rgba & 0xFF;
                if (a <= 100) continue;
                int r = (rgba >>> 24) & 0xFF;
                int b = (rgba >>> 8) & 0xFF;
                // Only count bluish/teal water pixels (skips dry sand/dirt edges baked into shoreline tiles).
                if (b <= r + 12) continue;

                boolean covered = false;
                if (coveringCells != null) {
                    for (int i = 0; i < coveringCells.size; i++) {
                        int coverRgba = sampleCellRgba(coveringCells.get(i), dx, dy);
                        if ((coverRgba & 0xFF) > 180) {
                            covered = true;
                            break;
                        }
                    }
                }
                if (covered) continue;

                exposedCount++;
                if (dx < minX) minX = dx;
                if (dx > maxX) maxX = dx;
                if (dy < minY) minY = dy;
                if (dy > maxY) maxY = dy;
            }
        }

        // Ignore tiny corner slivers (< 32px^2) so rounded shoreline corners stay smoothly walkable.
        if (exposedCount < 32 || maxX < minX || maxY < minY) {
            return TileOpaqueBox.EMPTY;
        }
        return new TileOpaqueBox(false, minX, maxX + 1, minY, maxY + 1);
    }

    /** Samples a tile cell's RGBA8888 pixel at drawn coordinates (dx, dyFromBottom), honoring flip & rotation. */
    private int sampleCellRgba(TiledMapTileLayer.Cell cell, int dx, int dyFromBottom) {
        TextureRegion region = cell.getTile().getTextureRegion();
        int rw = region.getRegionWidth();
        int rh = region.getRegionHeight();

        int fx, fy;
        switch (cell.getRotation() & 3) {
            case TiledMapTileLayer.Cell.ROTATE_90:
                fx = dyFromBottom;
                fy = rw - 1 - dx;
                break;
            case TiledMapTileLayer.Cell.ROTATE_180:
                fx = rw - 1 - dx;
                fy = rh - 1 - dyFromBottom;
                break;
            case TiledMapTileLayer.Cell.ROTATE_270:
                fx = rh - 1 - dyFromBottom;
                fy = dx;
                break;
            case TiledMapTileLayer.Cell.ROTATE_0:
            default:
                fx = dx;
                fy = dyFromBottom;
                break;
        }

        int sx = cell.getFlipHorizontally() ? (rw - 1 - fx) : fx;
        int syBottom = cell.getFlipVertically() ? (rh - 1 - fy) : fy;
        sx = MathUtils.clamp(sx, 0, rw - 1);
        int syTop = MathUtils.clamp(rh - 1 - syBottom, 0, rh - 1);

        Pixmap pm = getPixmap(region.getTexture());
        return pm.getPixel(region.getRegionX() + sx, region.getRegionY() + syTop);
    }

    @Override
    public void dispose() {
        for (ObjectMap.Entry<Texture, Pixmap> entry : pixmaps.entries()) {
            Boolean disposeFlag = shouldDispose.get(entry.key);
            if (Boolean.TRUE.equals(disposeFlag)) {
                entry.value.dispose();
            }
        }
        pixmaps.clear();
        shouldDispose.clear();
    }
}
