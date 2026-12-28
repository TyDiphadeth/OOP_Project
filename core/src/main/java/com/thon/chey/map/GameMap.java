package com.thon.chey.map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.maps.MapGroupLayer;
import com.badlogic.gdx.maps.MapLayer;
import com.badlogic.gdx.maps.MapLayers;
import com.badlogic.gdx.maps.MapObject;
import com.badlogic.gdx.maps.MapProperties;
import com.badlogic.gdx.maps.objects.RectangleMapObject;
import com.badlogic.gdx.maps.objects.TextureMapObject;
import com.badlogic.gdx.maps.tiled.TiledMap;
import com.badlogic.gdx.maps.tiled.TiledMapTileLayer;
import com.badlogic.gdx.maps.tiled.renderers.OrthogonalTiledMapRenderer;
import com.badlogic.gdx.maps.tiled.tiles.AnimatedTiledMapTile;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;

import java.util.Comparator;

/**
 * Generic Tiled (.tmx) map loader, Y-sorted renderer, and collision checker.
 *
 * Out of the box, any map gets:
 *   - Flat ground tile layers & animated tiles
 *   - Water tile layers ("water", "pond-tile", "pond", "river", "sea", "sea2")
 *   - Blocking tile layers ("f1", "f2", "solid", "wall", "walls")
 *   - Generic Tiled collision object layers ("collision", "collisions") using plain rectangles
 *   - Y-sorted standing props (tall trees) vs flat ground props ("stuff", "grass", "grass0", "object")
 *
 * Maps with specialized geometry (such as {@code TownMap}) can subclass {@code GameMap} and
 * override {@link #handleTileLayer}, {@link #handleTextureObject}, {@link #isWaterWalkable},
 * or {@link #isExtraBlocked}.
 */
public class GameMap implements Disposable {

    /** Water tile layers: blocking unless overridden by a subclass (e.g. walkable bridges). */
    private static final String[] WATER_TILE_LAYERS = {"water", "pond-tile", "pond", "river", "sea", "sea2"};
    /** Simple flat-rendered blocking tile layers (Map 1 fences or generic "solid"/"wall" layers). */
    private static final String[] BLOCKING_TILE_LAYERS = {"f1", "f2", "solid", "wall", "walls"};
    /** Generic collision object layers containing plain Tiled rectangles (not rendered). */
    private static final String[] COLLISION_OBJECT_LAYERS = {"collision", "collisions"};
    /** Object layers whose pictures are always flat on the ground (drawn under the player). */
    private static final String[] GROUND_OBJECT_LAYERS = {"stuff", "grass", "grass0", "object"};

    /**
     * In generic object layers (e.g. Map 1 "tree"), only pictures at least this tall count as standing trees.
     * Shorter ones (shadows, rocks, flowers) are treated as flat ground decoration.
     */
    private static final float MIN_STANDING_HEIGHT = 150f;
    protected static final boolean TREES_BLOCK_PLAYER = true;
    private static final float TRUNK_W = 22f;
    protected static final float TRUNK_H = 14f;

    /** Draws things with a higher y first (further away), lower y last (in front). */
    private static final Comparator<SortedDrawable> FAR_TO_NEAR =
            (a, b) -> Float.compare(b.getSortY(), a.getSortY());

    protected final TiledMap map;
    protected final OrthogonalTiledMapRenderer renderer;
    protected final Batch batch;
    protected final int tileWidth, tileHeight;
    protected final int mapTilesWidth, mapTilesHeight;
    protected final float widthPx, heightPx;

    protected final Array<Runnable> backgroundDraws = new Array<>();
    protected final Array<TiledMapTileLayer> waterLayers = new Array<>();
    protected final Array<TiledMapTileLayer> blockingLayers = new Array<>();
    protected final Array<SortedDrawable> standingProps = new Array<>();
    protected final Array<Rectangle> blockers = new Array<>();

    private final Array<SortedDrawable> drawList = new Array<>();
    private final Rectangle tmpRect = new Rectangle();
    private final Rectangle tmpWaterRect = new Rectangle();

    public GameMap(String tmxPath, Batch batch) {
        this(tmxPath, batch, true);
    }

    /**
     * Subclass constructor: pass {@code autoBuild = false}, initialize subclass fields,
     * and then call {@link #buildLayers()}.
     */
    protected GameMap(String tmxPath, Batch batch, boolean autoBuild) {
        this.batch = batch;
        this.map = new ExternalTilesetImageMapLoader().load(tmxPath);

        MapProperties p = map.getProperties();
        tileWidth = p.get("tilewidth", Integer.class);
        tileHeight = p.get("tileheight", Integer.class);
        mapTilesWidth = p.get("width", Integer.class);
        mapTilesHeight = p.get("height", Integer.class);
        widthPx = mapTilesWidth * tileWidth;
        heightPx = mapTilesHeight * tileHeight;

        renderer = new OrthogonalTiledMapRenderer(map, 1f, batch);

        if (autoBuild) {
            buildLayers();
        }
    }

    protected final void buildLayers() {
        MapPixmapScanner scanner = new MapPixmapScanner();
        try {
            collectLayers(map.getLayers(), true, scanner);
            onLayersBuilt(scanner);
        } finally {
            scanner.dispose();
        }
    }

    /** Hook called once after all map layers have been collected, while the pixel scanner is still open. */
    protected void onLayersBuilt(MapPixmapScanner scanner) { }

    // ---------------------------------------------------------------- reading the map

    /** Walks through all layers (including Tiled groups) and sorts them into draw and collision lists. */
    private void collectLayers(MapLayers layers, boolean parentVisible, MapPixmapScanner scanner) {
        for (MapLayer layer : layers) {
            boolean visible = parentVisible && layer.isVisible();
            String name = layer.getName();

            if (layer instanceof MapGroupLayer) {
                collectLayers(((MapGroupLayer) layer).getLayers(), visible, scanner);

            } else if (layer instanceof TiledMapTileLayer) {
                TiledMapTileLayer tileLayer = (TiledMapTileLayer) layer;
                if (!handleTileLayer(tileLayer, name, visible, scanner)) {
                    if (visible) backgroundDraws.add(() -> renderer.renderTileLayer(tileLayer));
                    if (containsIgnoreCase(WATER_TILE_LAYERS, name)) waterLayers.add(tileLayer);
                    if (containsIgnoreCase(BLOCKING_TILE_LAYERS, name)) blockingLayers.add(tileLayer);
                }

            } else if (containsIgnoreCase(COLLISION_OBJECT_LAYERS, name)) {
                collectCollisionObjects(layer);

            } else if (visible) {
                boolean flat = containsIgnoreCase(GROUND_OBJECT_LAYERS, name);
                final Array<SortedDrawable> layerFlatProps = new Array<>();

                for (MapObject object : layer.getObjects()) {
                    if (!(object instanceof TextureMapObject)) continue;
                    TextureMapObject texObj = (TextureMapObject) object;
                    if (!handleTextureObject(name, texObj, layerFlatProps, scanner)) {
                        addGenericProp(texObj, flat, layerFlatProps);
                    }
                }
                if (layerFlatProps.size > 0) {
                    backgroundDraws.add(() -> {
                        for (int i = 0; i < layerFlatProps.size; i++) {
                            layerFlatProps.get(i).draw(batch);
                        }
                    });
                }
            }
        }
    }

    /** Hook for subclasses to handle custom tile layers (returns true if handled). */
    protected boolean handleTileLayer(TiledMapTileLayer tileLayer, String name, boolean visible, MapPixmapScanner scanner) {
        return false;
    }

    /** Hook for subclasses to handle custom object layers (returns true if handled). */
    protected boolean handleTextureObject(String layerName, TextureMapObject object,
                                          Array<SortedDrawable> layerFlatProps, MapPixmapScanner scanner) {
        return false;
    }

    /** Collects plain Tiled rectangle objects from a "collision" / "collisions" object layer. */
    private void collectCollisionObjects(MapLayer layer) {
        for (MapObject object : layer.getObjects()) {
            if (object instanceof RectangleMapObject) {
                Rectangle rect = ((RectangleMapObject) object).getRectangle();
                if (rect.width > 0f && rect.height > 0f) {
                    blockers.add(new Rectangle(rect));
                }
            }
        }
    }

    /** Generic prop handling: shadows/short items are flat, tall non-rotated trees are standing. */
    private void addGenericProp(TextureMapObject object, boolean flat, Array<SortedDrawable> layerFlatProps) {
        TextureRegion region = object.getTextureRegion();
        if (region == null) return;
        float x = object.getX();
        float y = object.getY();
        float scaleX = object.getScaleX();
        float scaleY = object.getScaleY();
        float rotation = object.getRotation();
        float width = region.getRegionWidth() * scaleX;
        float height = region.getRegionHeight() * scaleY;
        if (width <= 1f || height <= 1f) return;

        SortedDrawable prop = createTextureDrawable(region, x, y, scaleX, scaleY, rotation, y);

        if (flat || rotation != 0f || height < MIN_STANDING_HEIGHT) {
            layerFlatProps.add(prop);
        } else {
            standingProps.add(prop);
            if (TREES_BLOCK_PLAYER) {
                blockers.add(new Rectangle(x + width / 2f - TRUNK_W / 2f, y, TRUNK_W, TRUNK_H));
            }
        }
    }

    protected static SortedDrawable createTextureDrawable(
            TextureRegion region, float x, float y, float scaleX, float scaleY, float rotation, float sortY) {
        return new SortedDrawable() {
            @Override
            public float getSortY() {
                return sortY;
            }

            @Override
            public void draw(Batch b) {
                b.draw(region, x, y, 0f, 0f,
                        region.getRegionWidth(), region.getRegionHeight(), scaleX, scaleY, -rotation);
            }
        };
    }

    protected static boolean containsIgnoreCase(String[] names, String name) {
        if (name == null) return false;
        for (String n : names) if (n.equalsIgnoreCase(name)) return true;
        return false;
    }

    // ---------------------------------------------------------------- drawing

    /** Draws the whole map plus dynamic entities (player, NPCs, items) sorted together with standing objects. */
    public void render(OrthographicCamera camera, Array<SortedDrawable> extras) {
        AnimatedTiledMapTile.updateAnimationBaseTime();
        renderer.setView(camera);

        batch.begin();
        for (int i = 0; i < backgroundDraws.size; i++) backgroundDraws.get(i).run();

        drawList.clear();
        drawList.addAll(standingProps);
        drawList.addAll(extras);
        drawList.sort(FAR_TO_NEAR);
        for (SortedDrawable d : drawList) d.draw(batch);
        batch.end();
    }

    // ---------------------------------------------------------------- collision

    /** True if the rectangle touches unbridged water, a blocking layer, a solid blocker, or leaves the map. */
    public boolean isBlocked(float x, float y, float w, float h) {
        if (x < 0f || y < 0f || x + w > widthPx || y + h > heightPx) return true;

        int firstCol = MathUtils.clamp((int) (x / tileWidth), 0, mapTilesWidth - 1);
        int lastCol = MathUtils.clamp((int) ((x + w - 0.01f) / tileWidth), 0, mapTilesWidth - 1);
        int firstRow = MathUtils.clamp((int) (y / tileHeight), 0, mapTilesHeight - 1);
        int lastRow = MathUtils.clamp((int) ((y + h - 0.01f) / tileHeight), 0, mapTilesHeight - 1);

        // 1) Simple blocking tile layers (Map 1 fences or generic solid/wall tile layers)
        for (int i = 0; i < blockingLayers.size; i++) {
            TiledMapTileLayer layer = blockingLayers.get(i);
            for (int row = firstRow; row <= lastRow; row++) {
                for (int col = firstCol; col <= lastCol; col++) {
                    if (layer.getCell(col, row) != null) return true;
                }
            }
        }

        // 2) Water tile layers: each overlapping water patch is blocked unless walkable (e.g. on a bridge).
        for (int i = 0; i < waterLayers.size; i++) {
            TiledMapTileLayer layer = waterLayers.get(i);
            for (int row = firstRow; row <= lastRow; row++) {
                for (int col = firstCol; col <= lastCol; col++) {
                    if (layer.getCell(col, row) == null) continue;
                    Rectangle wRect = getWaterCellBounds(layer, col, row, tmpWaterRect);
                    if (wRect == null) continue;
                    float ix0 = Math.max(x, wRect.x);
                    float iy0 = Math.max(y, wRect.y);
                    float ix1 = Math.min(x + w, wRect.x + wRect.width);
                    float iy1 = Math.min(y + h, wRect.y + wRect.height);
                    if (ix1 <= ix0 || iy1 <= iy0) continue;
                    if (!isWaterWalkable(ix0, iy0, ix1, iy1)) return true;
                }
            }
        }

        // 3) Subclass-specific collision checks (e.g. bridge railings)
        if (isExtraBlocked(x, y, w, h)) return true;

        // 4) Solid rectangle blockers (collision layers, trees, buildings, walls, etc.)
        tmpRect.set(x, y, w, h);
        for (int i = 0; i < blockers.size; i++) {
            if (blockers.get(i).overlaps(tmpRect)) return true;
        }
        return false;
    }

    /**
     * Returns the blocking rectangle for a water tile at (col, row), or null if covered by dry land.
     * Subclasses can override to provide shoreline-trimmed water bounds.
     */
    protected Rectangle getWaterCellBounds(TiledMapTileLayer layer, int col, int row, Rectangle out) {
        return out.set(col * tileWidth, row * tileHeight, tileWidth, tileHeight);
    }

    /** Hook for subclasses to allow walking over water tiles (e.g. bridges). */
    protected boolean isWaterWalkable(float x0, float y0, float x1, float y1) {
        return false;
    }

    /** Hook for subclasses to add custom non-rectangular collision checks (e.g. rotated railings). */
    protected boolean isExtraBlocked(float x, float y, float w, float h) {
        return false;
    }

    // DEBUG HITBOXES: draws collision outlines in world space when F3 is toggled
    public void renderDebug(OrthographicCamera camera, ShapeRenderer shapes) {
        float halfW = camera.viewportWidth * camera.zoom * 0.5f;
        float halfH = camera.viewportHeight * camera.zoom * 0.5f;
        int minCol = MathUtils.clamp((int) ((camera.position.x - halfW) / tileWidth) - 1, 0, mapTilesWidth - 1);
        int maxCol = MathUtils.clamp((int) ((camera.position.x + halfW) / tileWidth) + 1, 0, mapTilesWidth - 1);
        int minRow = MathUtils.clamp((int) ((camera.position.y - halfH) / tileHeight) - 1, 0, mapTilesHeight - 1);
        int maxRow = MathUtils.clamp((int) ((camera.position.y + halfH) / tileHeight) + 1, 0, mapTilesHeight - 1);

        shapes.setColor(0.25f, 0.65f, 1f, 1f); // Blue = water tiles
        for (int i = 0; i < waterLayers.size; i++) {
            TiledMapTileLayer layer = waterLayers.get(i);
            for (int r = minRow; r <= maxRow; r++) {
                for (int c = minCol; c <= maxCol; c++) {
                    if (layer.getCell(c, r) != null) {
                        Rectangle wRect = getWaterCellBounds(layer, c, r, tmpWaterRect);
                        if (wRect != null) {
                            shapes.rect(wRect.x, wRect.y, wRect.width, wRect.height);
                        }
                    }
                }
            }
        }

        shapes.setColor(Color.ORANGE); // Orange = blocking tile layers (f1, f2, wall, solid)
        for (int i = 0; i < blockingLayers.size; i++) {
            TiledMapTileLayer layer = blockingLayers.get(i);
            for (int r = minRow; r <= maxRow; r++) {
                for (int c = minCol; c <= maxCol; c++) {
                    if (layer.getCell(c, r) != null) {
                        shapes.rect(c * tileWidth, r * tileHeight, tileWidth, tileHeight);
                    }
                }
            }
        }

        shapes.setColor(Color.RED); // Red = solid blockers (houses, trees, fences, collision objects)
        for (int i = 0; i < blockers.size; i++) {
            Rectangle b = blockers.get(i);
            shapes.rect(b.x, b.y, b.width, b.height);
        }

        renderExtraDebug(shapes);
    }

    // DEBUG HITBOXES: hook for subclasses (e.g. TownMap bridges)
    protected void renderExtraDebug(ShapeRenderer shapes) { }

    public float getWidth() { return widthPx; }

    public float getHeight() { return heightPx; }

    @Override
    public void dispose() {
        renderer.dispose();
        map.dispose();
    }
}
