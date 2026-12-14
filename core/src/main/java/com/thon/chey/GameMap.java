package com.thon.chey;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.maps.MapLayer;
import com.badlogic.gdx.maps.MapLayers;
import com.badlogic.gdx.maps.MapObject;
import com.badlogic.gdx.maps.MapGroupLayer;
import com.badlogic.gdx.maps.MapProperties;
import com.badlogic.gdx.maps.objects.TextureMapObject;
import com.badlogic.gdx.maps.tiled.TiledMap;
import com.badlogic.gdx.maps.tiled.TiledMapTileLayer;
import com.badlogic.gdx.maps.tiled.TmxMapLoader;
import com.badlogic.gdx.maps.tiled.renderers.OrthogonalTiledMapRenderer;
import com.badlogic.gdx.maps.tiled.tiles.AnimatedTiledMapTile;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;

import java.util.Comparator;

/**
 * Loads the Tiled map (.tmx), draws it, and answers the question "can I walk here?".
 *
 * How the drawing works, from back to front:
 *   1. every TILE layer of the map (ground, road, pond, grass, fences...)
 *   2. flat decorations on the ground (flowers, pebbles, tree shadows...)
 *   3. standing things (trees) TOGETHER with the player, sorted by y
 */
public class GameMap implements Disposable {

    // ======================= THINGS YOU CAN CHANGE =======================
    /** Tile layers (names from Tiled) that the player cannot walk on. */
    private static final String[] BLOCKING_TILE_LAYERS = {"pond-tile", "f1", "f2"};
    /** Object layers whose pictures are flat on the ground (drawn under the player, never in front). */
    private static final String[] GROUND_OBJECT_LAYERS = {"stuff"};
    /**
     * Only pictures at least this tall (in pixels) count as "standing" things (palms, banana...).
     * Shorter ones (shadows, rocks, flowers) are treated as flat decoration on the ground.
     */
    private static final float MIN_STANDING_HEIGHT = 150f;
    /** Should trees block the player? */
    private static final boolean TREES_BLOCK_PLAYER = true;
    /** Size of the invisible box at the bottom of every tree trunk. */
    private static final float TRUNK_W = 22f;
    private static final float TRUNK_H = 14f;
    // ======================================================================

    /** Draws things with a higher y first (they are further away), lower y last (in front). */
    private static final Comparator<SortedDrawable> FAR_TO_NEAR =
            (a, b) -> Float.compare(b.getSortY(), a.getSortY());

    private final TiledMap map;
    private final OrthogonalTiledMapRenderer renderer;
    private final Batch batch;
    private final int tileWidth, tileHeight;
    private final float widthPx, heightPx;

    private final Array<Runnable> backgroundDraws = new Array<>();
    private final Array<TiledMapTileLayer> blockingLayers = new Array<>();
    private final Array<SortedDrawable> standingProps = new Array<>();
    private final Array<Rectangle> blockers = new Array<>();
    private final Array<SortedDrawable> drawList = new Array<>();
    private final Rectangle tmpRect = new Rectangle();

    public GameMap(String tmxPath, Batch batch) {
        this.batch = batch;
        // MapCheck.check(tmxPath);   // prints missing picture files (debug help)
        this.map = new ExternalTilesetImageMapLoader().load(tmxPath);

        MapProperties p = map.getProperties();
        tileWidth = p.get("tilewidth", Integer.class);
        tileHeight = p.get("tileheight", Integer.class);
        widthPx = p.get("width", Integer.class) * tileWidth;
        heightPx = p.get("height", Integer.class) * tileHeight;

        renderer = new OrthogonalTiledMapRenderer(map, 1f, batch);
        collectLayers(map.getLayers(), true);
    }

    // ---------------------------------------------------------------- reading the map

    /** Walks through all layers (also the ones inside Tiled "groups") and sorts them into our lists. */
    private void collectLayers(MapLayers layers, boolean parentVisible) {
        for (MapLayer layer : layers) {
            boolean visible = parentVisible && layer.isVisible();

            if (layer instanceof MapGroupLayer) {
                collectLayers(((MapGroupLayer) layer).getLayers(), visible);

            } else if (layer instanceof TiledMapTileLayer) {
                final TiledMapTileLayer tileLayer = (TiledMapTileLayer) layer;
                if (visible) backgroundDraws.add(() -> renderer.renderTileLayer(tileLayer));
                if (contains(BLOCKING_TILE_LAYERS, layer.getName())) blockingLayers.add(tileLayer);

            } else if (visible) {
                boolean flat = contains(GROUND_OBJECT_LAYERS, layer.getName());
                final Array<SortedDrawable> layerFlatProps = new Array<>();
                for (MapObject object : layer.getObjects()) {
                    if (object instanceof TextureMapObject) addProp((TextureMapObject) object, flat, layerFlatProps);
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

    /** A "prop" is a picture placed on the map in Tiled (a tree, a rock, a shadow...). */
    private void addProp(TextureMapObject object, boolean flat, Array<SortedDrawable> layerFlatProps) {
        final TextureRegion region = object.getTextureRegion();
        if (region == null) return;
        final float x = object.getX();
        final float y = object.getY();                 // y of the BOTTOM of the picture
        final float scaleX = object.getScaleX();
        final float scaleY = object.getScaleY();
        final float rotation = object.getRotation();  // Tiled turns clockwise, libGDX counter-clockwise

        SortedDrawable prop = new SortedDrawable() {
            @Override
            public float getSortY() {
                return y;
            }

            @Override
            public void draw(Batch b) {
                b.draw(region, x, y, 0f, 0f,
                        region.getRegionWidth(), region.getRegionHeight(), scaleX, scaleY, -rotation);
            }
        };

        // Flat = in a "ground" layer, rotated (tree shadows), or too short to be a tree.
        float heightPx = region.getRegionHeight() * scaleY;
        if (flat || rotation != 0f || heightPx < MIN_STANDING_HEIGHT) {
            layerFlatProps.add(prop);
        } else {
            standingProps.add(prop);
            if (TREES_BLOCK_PLAYER) {
                float width = region.getRegionWidth() * scaleX;
                blockers.add(new Rectangle(x + width / 2f - TRUNK_W / 2f, y, TRUNK_W, TRUNK_H));
            }
        }
    }

    private static boolean contains(String[] names, String name) {
        for (String n : names) if (n.equals(name)) return true;
        return false;
    }

    // ---------------------------------------------------------------- drawing

    /** Draws the whole map plus the extra things (the player) that must be sorted with the trees. */
    public void render(OrthographicCamera camera, Array<SortedDrawable> extras) {
        AnimatedTiledMapTile.updateAnimationBaseTime();   // keeps animated tiles (if you add some later) moving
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

    /** True if the rectangle touches water, a fence, a tree trunk or leaves the map. */
    public boolean isBlocked(float x, float y, float w, float h) {
        if (x < 0f || y < 0f || x + w > widthPx || y + h > heightPx) return true;

        int firstCol = (int) (x / tileWidth);
        int lastCol = (int) ((x + w) / tileWidth);
        int firstRow = (int) (y / tileHeight);
        int lastRow = (int) ((y + h) / tileHeight);
        for (TiledMapTileLayer layer : blockingLayers) {
            for (int row = firstRow; row <= lastRow; row++) {
                for (int col = firstCol; col <= lastCol; col++) {
                    if (layer.getCell(col, row) != null) return true;
                }
            }
        }

        tmpRect.set(x, y, w, h);
        for (int i = 0; i < blockers.size; i++) {
            if (blockers.get(i).overlaps(tmpRect)) return true;
        }
        return false;
    }

    public float getWidth() { return widthPx; }

    public float getHeight() { return heightPx; }

    @Override
    public void dispose() {
        renderer.dispose();
        map.dispose();
    }
}