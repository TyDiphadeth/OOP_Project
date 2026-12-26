package com.thon.chey;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.maps.MapGroupLayer;
import com.badlogic.gdx.maps.MapLayer;
import com.badlogic.gdx.maps.MapLayers;
import com.badlogic.gdx.maps.MapObject;
import com.badlogic.gdx.maps.MapProperties;
import com.badlogic.gdx.maps.objects.TextureMapObject;
import com.badlogic.gdx.maps.tiled.TiledMap;
import com.badlogic.gdx.maps.tiled.TiledMapTile;
import com.badlogic.gdx.maps.tiled.TiledMapTileLayer;
import com.badlogic.gdx.maps.tiled.renderers.OrthogonalTiledMapRenderer;
import com.badlogic.gdx.maps.tiled.tiles.AnimatedTiledMapTile;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.ObjectMap;

import java.util.Comparator;

/**
 * Loads a Tiled map (.tmx), draws it with proper depth sorting, and answers "can I walk here?".
 *
 * Drawing order from back to front:
 *   1. Flat ground tile layers & flat ground decorations (ground, water, roads, bridges, grass tufts...)
 *   2. Standing props (trees, houses, palace), Y-sorted fences/walls/archways, and dynamic entities
 *      (player, NPCs, items), all sorted by their ground baseline Y (far to near).
 *
 * Collision rules:
 *   - Map boundaries block the player.
 *   - Water tile layers block the player EXCEPT where a walkable bridge deck crosses them.
 *   - Bridge side railings keep the player on the bridge deck.
 *   - Fence/wall tile layers block the player using tight opaque bounds (leaving open gates walkable).
 *   - Trees block at their trunk base; houses and the palace block at their building footprints.
 */
public class GameMap implements Disposable {

    /** Water tile layers: blocking unless overridden by a walkable bridge deck. */
    private static final String[] WATER_TILE_LAYERS = {"pond-tile", "pond", "river", "sea", "sea2"};
    /** Simple flat-rendered blocking tile layers (Map 1 fences). */
    private static final String[] BLOCKING_TILE_LAYERS = {"f1", "f2"};
    /** Standing fence/wall tile layers that are BOTH Y-sorted with the player AND blocking. */
    private static final String[] SORTED_WALL_TILE_LAYERS = {"bamboo fence", "bamboo2", "stone-fence", "s-f"};
    /** Object layers whose pictures are always flat on the ground (drawn under the player). */
    private static final String[] GROUND_OBJECT_LAYERS = {"stuff", "grass", "grass0", "object"};
    /** Object layers containing bridges (drawn flat over water, walkable over water, railings block sides). */
    private static final String[] BRIDGE_OBJECT_LAYERS = {"bridge"};
    /** Object layers containing buildings (houses and palace). */
    private static final String[] BUILDING_OBJECT_LAYERS = {"house"};
    /** Object layers where every valid non-rotated object is a standing tree (Map 2). */
    private static final String[] TREE_OBJECT_LAYERS = {"tree1", "tree2"};

    /**
     * In generic object layers (Map 1 "tree"), only pictures at least this tall count as standing trees.
     * Shorter ones (shadows, rocks, flowers) are treated as flat ground decoration.
     */
    private static final float MIN_STANDING_HEIGHT = 150f;
    private static final boolean TREES_BLOCK_PLAYER = true;
    private static final float TRUNK_W = 22f;
    private static final float TRUNK_H = 14f;
    private static final float PALACE_MIN_WIDTH = 700f;
    private static final float BRIDGE_MIN_SIZE = 50f;
    private static final float GATE_DOORWAY_HALF_WIDTH = 16f;

    /** Draws things with a higher y first (further away), lower y last (in front). */
    private static final Comparator<SortedDrawable> FAR_TO_NEAR =
            (a, b) -> Float.compare(b.getSortY(), a.getSortY());

    private final TiledMap map;
    private final OrthogonalTiledMapRenderer renderer;
    private final Batch batch;
    private final int tileWidth, tileHeight;
    private final int mapTilesWidth, mapTilesHeight;
    private final float widthPx, heightPx;

    private final Array<Runnable> backgroundDraws = new Array<>();
    private final Array<TiledMapTileLayer> waterLayers = new Array<>();
    private final Array<TiledMapTileLayer> blockingLayers = new Array<>();
    private final Array<SortedDrawable> standingProps = new Array<>();
    private final Array<Rectangle> blockers = new Array<>();
    private final Array<BridgeRegion> bridges = new Array<>();
    private final Array<SortedDrawable> drawList = new Array<>();
    private final Rectangle tmpRect = new Rectangle();

    public GameMap(String tmxPath, Batch batch) {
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

        PixmapScanner scanner = new PixmapScanner();
        try {
            collectLayers(map.getLayers(), true, scanner);
        } finally {
            scanner.dispose();
        }
    }

    // ---------------------------------------------------------------- reading the map

    /** Walks through all layers (including Tiled groups) and sorts them into draw and collision lists. */
    private void collectLayers(MapLayers layers, boolean parentVisible, PixmapScanner scanner) {
        for (MapLayer layer : layers) {
            boolean visible = parentVisible && layer.isVisible();

            if (layer instanceof MapGroupLayer) {
                collectLayers(((MapGroupLayer) layer).getLayers(), visible, scanner);

            } else if (layer instanceof TiledMapTileLayer) {
                TiledMapTileLayer tileLayer = (TiledMapTileLayer) layer;
                String name = layer.getName();

                if (contains(SORTED_WALL_TILE_LAYERS, name)) {
                    collectSortedWallLayer(tileLayer, visible, scanner);
                } else {
                    if (visible) backgroundDraws.add(() -> renderer.renderTileLayer(tileLayer));
                    if (contains(WATER_TILE_LAYERS, name)) waterLayers.add(tileLayer);
                    if (contains(BLOCKING_TILE_LAYERS, name)) blockingLayers.add(tileLayer);
                }

            } else if (visible) {
                String name = layer.getName();
                boolean flat = contains(GROUND_OBJECT_LAYERS, name);
                boolean isBridgeLayer = contains(BRIDGE_OBJECT_LAYERS, name);
                boolean isBuildingLayer = contains(BUILDING_OBJECT_LAYERS, name);
                boolean isTreeLayer = contains(TREE_OBJECT_LAYERS, name);

                final Array<SortedDrawable> layerFlatProps = new Array<>();
                for (MapObject object : layer.getObjects()) {
                    if (!(object instanceof TextureMapObject)) continue;
                    TextureMapObject texObj = (TextureMapObject) object;
                    if (isBridgeLayer) {
                        addBridgeOrDecor(texObj, layerFlatProps);
                    } else if (isBuildingLayer) {
                        addBuilding(texObj, scanner);
                    } else if (isTreeLayer) {
                        addTownTree(texObj, scanner);
                    } else {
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

    // ---------------------------------------------------------------- bridges

    private void addBridgeOrDecor(TextureMapObject object, Array<SortedDrawable> layerFlatProps) {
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

        // Bridges and small tufts in this layer always render under the player.
        layerFlatProps.add(createTextureDrawable(region, x, y, scaleX, scaleY, rotation, y));

        if (width >= BRIDGE_MIN_SIZE && height >= BRIDGE_MIN_SIZE) {
            bridges.add(new BridgeRegion(x, y, width, height));
        }
    }

    // ---------------------------------------------------------------- buildings (houses & palace)

    private void addBuilding(TextureMapObject object, PixmapScanner scanner) {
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

        if (width >= PALACE_MIN_WIDTH) {
            // Top-down cross-shaped royal palace: draw under player on courtyard steps,
            // and block the cross-shaped building footprint while leaving perimeter roads open.
            float sortY = y + height * 0.92f;
            standingProps.add(createTextureDrawable(region, x, y, scaleX, scaleY, rotation, sortY));

            // Horizontal main palace wing
            blockers.add(new Rectangle(
                    x + width * 0.08f,
                    y + height * 0.05f,
                    width * 0.84f,
                    height * 0.63f));
            // Vertical central palace wing (stops cleanly at the northern steps)
            blockers.add(new Rectangle(
                    x + width * 0.35f,
                    y + height * 0.05f,
                    width * 0.30f,
                    height * 0.83f));
            return;
        }

        // Traditional Khmer stilt house: compute tight ground baseline and lower-body footprint.
        SpriteBounds bounds = scanner.scanBuilding(region);
        float groundY = y + height * bounds.bottomPad;
        float sortY = groundY + height * 0.04f;
        standingProps.add(createTextureDrawable(region, x, y, scaleX, scaleY, rotation, sortY));

        float baseLeft = x + width * bounds.baseMinX;
        float baseRight = x + width * bounds.baseMaxX;
        float insetX = Math.min(18f, (baseRight - baseLeft) * 0.06f);
        float blockX = baseLeft + insetX;
        float blockW = Math.max(24f, (baseRight - baseLeft) - insetX * 2f);
        float blockY = groundY + 4f;
        float blockH = Math.max(28f, height * 0.34f);
        blockers.add(new Rectangle(blockX, blockY, blockW, blockH));
    }

    // ---------------------------------------------------------------- trees

    private void addTownTree(TextureMapObject object, PixmapScanner scanner) {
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

        SpriteBounds bounds = scanner.scanTree(region);
        float groundY = y + height * bounds.bottomPad;
        standingProps.add(createTextureDrawable(region, x, y, scaleX, scaleY, rotation, groundY));

        if (TREES_BLOCK_PLAYER && rotation == 0f) {
            float trunkCenterX = x + width * bounds.trunkCenterX;
            float trunkW = MathUtils.clamp(width * 0.14f, 16f, 26f);
            blockers.add(new Rectangle(trunkCenterX - trunkW / 2f, groundY, trunkW, TRUNK_H));
        }
    }

    /** Generic prop handling (used by Map 1: shadows/short items are flat, tall trees are standing). */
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

    private static SortedDrawable createTextureDrawable(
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

    // ---------------------------------------------------------------- Y-sorted fence & wall tile layers

    /**
     * Converts a fence/wall tile layer into Y-sorted drawables and tight opaque collision boxes.
     * Supports horizontal bamboo fences, vertical bamboo posts, horizontal stone walls,
     * vertical stone walls, and walkable stone archway gates (such as the palace gate).
     */
    private void collectSortedWallLayer(TiledMapTileLayer layer, boolean visible, PixmapScanner scanner) {
        int cols = layer.getWidth();
        int rows = layer.getHeight();
        boolean isGateCapableLayer = "s-f".equals(layer.getName());
        boolean isStoneWallLayer = "stone-fence".equals(layer.getName());

        boolean[][] handled = new boolean[cols][rows];

        // 1) Detect and handle walkable stone archway gates (e.g. palace front archway in "s-f").
        if (isGateCapableLayer) {
            collectArchwayGates(layer, visible, scanner, handled);
        }

        // 2) Process remaining fence/wall tiles column by column from bottom (row 0) to top.
        for (int col = 0; col < cols; col++) {
            int row = 0;
            while (row < rows) {
                TiledMapTileLayer.Cell cell = layer.getCell(col, row);
                if (handled[col][row] || cell == null || cell.getTile() == null) {
                    row++;
                    continue;
                }

                TileOpaqueBox box = scanner.scanCell(cell);
                if (box.empty) {
                    handled[col][row] = true;
                    row++;
                    continue;
                }

                // Narrow tile (<= 16px wide) -> vertical fence post or vertical stone wall segment.
                if (box.width() <= 16f && !isStoneWallLayer) {
                    float worldX = col * tileWidth;
                    float worldY = row * tileHeight;
                    float sortY = worldY + box.minY;
                    if (visible) {
                        standingProps.add(createSingleCellDrawable(cell, worldX, worldY, sortY));
                    }
                    // Tiny overhang tips (<= 8px tall sitting at bottom edge of tile) don't block.
                    if (box.height() > 8f) {
                        blockers.add(new Rectangle(
                                worldX + box.minX,
                                worldY + box.minY,
                                box.width(),
                                box.height()));
                    }
                    handled[col][row] = true;
                    row++;
                    continue;
                }

                // Horizontal fence or stone wall: collect vertically stacked rows belonging to the same wall.
                int runEnd = row;
                while (runEnd + 1 < rows && !handled[col][runEnd + 1]) {
                    TiledMapTileLayer.Cell next = layer.getCell(col, runEnd + 1);
                    if (next == null || next.getTile() == null) break;
                    TileOpaqueBox nextBox = scanner.scanCell(next);
                    if (nextBox.empty) break;
                    if (!isStoneWallLayer) {
                        // Horizontal bamboo fence only attaches its 1-tile top-tip overhang (<= 8px tall at bottom).
                        if (nextBox.width() > 16f && nextBox.height() <= 8f && nextBox.minY <= 2f) {
                            runEnd++;
                        }
                        break;
                    }
                    // Stone wall: attach stacked wall rows up to 4 tiles tall, stopping after top battlements/finials.
                    if (runEnd + 1 - row >= 4) break;
                    runEnd++;
                    if (nextBox.maxY < tileHeight - 2f) break;
                }

                float baseWorldX = col * tileWidth;
                float baseWorldY = row * tileHeight;
                float sortY = baseWorldY + box.minY;

                Array<CellDrawEntry> strip = new Array<>(runEnd - row + 1);
                for (int r = row; r <= runEnd; r++) {
                    handled[col][r] = true;
                    TiledMapTileLayer.Cell c = layer.getCell(col, r);
                    if (visible && c != null && c.getTile() != null) {
                        strip.add(createCellDrawEntry(c, col * tileWidth, r * tileHeight));
                    }
                }
                if (visible && strip.size > 0) {
                    standingProps.add(createStripDrawable(strip, sortY));
                }

                // Collision for horizontal fence/wall: block the lower solid base so the player
                // can walk right up behind the fence/wall and be partially occluded behind it.
                if (isStoneWallLayer) {
                    int solidTopRow = Math.min(runEnd, row + 1);
                    float blockBottom = baseWorldY + box.minY;
                    float blockTop = (solidTopRow + 1) * tileHeight;
                    if (blockTop > blockBottom) {
                        blockers.add(new Rectangle(baseWorldX + box.minX, blockBottom, box.width(), blockTop - blockBottom));
                    }
                } else {
                    // Horizontal bamboo fence: ignore standalone 4px tip cells; otherwise block bottom 16px of posts.
                    if (box.height() > 8f) {
                        float blockH = Math.min(16f, box.height());
                        blockers.add(new Rectangle(baseWorldX + box.minX, baseWorldY + box.minY, box.width(), blockH));
                    }
                }

                row = runEnd + 1;
            }
        }
    }

    /**
     * Finds multi-tile archway gate structures (wider than 16px tiles in "s-f"), renders their steps flat,
     * Y-sorts the archway roof/pillars so the player walks cleanly under the arch, and blocks only the
     * left/right stone pillars while leaving the center doorway walkable.
     */
    private void collectArchwayGates(TiledMapTileLayer layer, boolean visible, PixmapScanner scanner, boolean[][] handled) {
        int cols = layer.getWidth();
        int rows = layer.getHeight();
        boolean[][] isWideGateSeed = new boolean[cols][rows];

        for (int c = 0; c < cols; c++) {
            for (int r = 0; r < rows; r++) {
                TiledMapTileLayer.Cell cell = layer.getCell(c, r);
                if (cell == null || cell.getTile() == null) continue;
                TileOpaqueBox box = scanner.scanCell(cell);
                if (!box.empty && box.width() > 16f) {
                    isWideGateSeed[c][r] = true;
                }
            }
        }

        // Flood-fill each connected archway gate component (including narrow corner tips attached to wide gate tiles).
        for (int startC = 0; startC < cols; startC++) {
            for (int startR = 0; startR < rows; startR++) {
                if (!isWideGateSeed[startC][startR] || handled[startC][startR]) continue;

                Array<int[]> component = new Array<>();
                Array<int[]> queue = new Array<>();
                queue.add(new int[]{startC, startR});
                handled[startC][startR] = true;

                int minC = startC, maxC = startC, minR = startR, maxR = startR;
                while (queue.size > 0) {
                    int[] cur = queue.pop();
                    component.add(cur);
                    int cc = cur[0], cr = cur[1];
                    if (cc < minC) minC = cc;
                    if (cc > maxC) maxC = cc;
                    if (cr < minR) minR = cr;
                    if (cr > maxR) maxR = cr;

                    int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                    for (int[] d : dirs) {
                        int nc = cc + d[0], nr = cr + d[1];
                        if (nc < 0 || nc >= cols || nr < 0 || nr >= rows || handled[nc][nr]) continue;
                        TiledMapTileLayer.Cell nCell = layer.getCell(nc, nr);
                        if (nCell == null || nCell.getTile() == null) continue;
                        TileOpaqueBox nBox = scanner.scanCell(nCell);
                        if (nBox.empty) continue;
                        // Attach wide gate tiles and directly adjacent cap/step tiles (avoid absorbing long vertical walls).
                        if (nBox.width() > 16f || nr == maxR + 1 || nr == minR - 1 || (nc >= minC && nc <= maxC)) {
                            handled[nc][nr] = true;
                            queue.add(new int[]{nc, nr});
                        }
                    }
                }

                float gateLeftX = minC * tileWidth;
                float gateRightX = (maxC + 1) * tileWidth;
                int doorwayRow = Math.min(maxR, minR + 2);
                float doorwayCenterX = findGateDoorwayCenterX(layer, minC, maxC, doorwayRow, scanner);
                float sortY = (minR + 1) * tileHeight + 10f;

                Array<CellDrawEntry> flatSteps = new Array<>();
                Array<CellDrawEntry> archCells = new Array<>();
                for (int i = 0; i < component.size; i++) {
                    int[] pt = component.get(i);
                    int c = pt[0], r = pt[1];
                    TiledMapTileLayer.Cell cell = layer.getCell(c, r);
                    if (!visible || cell == null || cell.getTile() == null) continue;
                    CellDrawEntry entry = createCellDrawEntry(cell, c * tileWidth, r * tileHeight);
                    // Bottom step row and central threshold step render flat under the player's feet.
                    boolean isCenterStep = (r == minR + 1)
                            && (c * tileWidth < doorwayCenterX + GATE_DOORWAY_HALF_WIDTH)
                            && ((c + 1) * tileWidth > doorwayCenterX - GATE_DOORWAY_HALF_WIDTH)
                            && (c > minC && c < maxC);
                    if (r == minR || isCenterStep) {
                        flatSteps.add(entry);
                    } else {
                        archCells.add(entry);
                    }
                }

                if (visible && flatSteps.size > 0) {
                    backgroundDraws.add(() -> drawEntries(flatSteps));
                }
                if (visible && archCells.size > 0) {
                    standingProps.add(createStripDrawable(archCells, sortY));
                }

                // Block left and right stone gate pillars, leaving the center doorway smoothly walkable.
                float pillarBottomY = (minR + 1) * tileHeight + 10f;
                float pillarTopY = Math.min(maxR + 1, minR + 3) * tileHeight;
                float pillarH = Math.max(16f, pillarTopY - pillarBottomY);
                float leftPillarRight = doorwayCenterX - GATE_DOORWAY_HALF_WIDTH;
                float rightPillarLeft = doorwayCenterX + GATE_DOORWAY_HALF_WIDTH;
                if (leftPillarRight > gateLeftX + 2f) {
                    blockers.add(new Rectangle(gateLeftX, pillarBottomY, leftPillarRight - gateLeftX, pillarH));
                }
                if (gateRightX > rightPillarLeft + 2f) {
                    blockers.add(new Rectangle(rightPillarLeft, pillarBottomY, gateRightX - rightPillarLeft, pillarH));
                }
            }
        }
    }

    /** Finds the X center of the open doorway in the middle row of an archway gate. */
    private float findGateDoorwayCenterX(TiledMapTileLayer layer, int minC, int maxC, int row, PixmapScanner scanner) {
        int totalPx = (maxC - minC + 1) * tileWidth;
        int bestStart = -1, bestLen = 0;
        int curStart = -1;
        // Probe near the lower part of the doorway row (below the arch lintel, inside the open doorway).
        int probeYFromBottom = Math.min(6, tileHeight - 1);

        for (int px = 0; px < totalPx; px++) {
            int col = minC + px / tileWidth;
            int localX = px % tileWidth;
            TiledMapTileLayer.Cell cell = layer.getCell(col, row);
            boolean open = cell == null || cell.getTile() == null
                    || scanner.isCellPixelTransparent(cell, localX, probeYFromBottom);
            if (open) {
                if (curStart < 0) curStart = px;
                int len = px - curStart + 1;
                if (len > bestLen) {
                    bestLen = len;
                    bestStart = curStart;
                }
            } else {
                curStart = -1;
            }
        }

        if (bestLen >= 8 && bestStart >= 0) {
            return minC * tileWidth + bestStart + bestLen * 0.5f;
        }
        return (minC + (maxC - minC + 1) * 0.5f) * tileWidth;
    }

    private CellDrawEntry createCellDrawEntry(TiledMapTileLayer.Cell cell, float x, float y) {
        TextureRegion base = cell.getTile().getTextureRegion();
        TextureRegion region = new TextureRegion(base);
        region.flip(cell.getFlipHorizontally(), cell.getFlipVertically());
        float rotationDeg = cell.getRotation() * 90f;
        return new CellDrawEntry(region, x, y, rotationDeg);
    }

    private SortedDrawable createSingleCellDrawable(TiledMapTileLayer.Cell cell, float x, float y, float sortY) {
        CellDrawEntry entry = createCellDrawEntry(cell, x, y);
        return new SortedDrawable() {
            @Override
            public float getSortY() {
                return sortY;
            }

            @Override
            public void draw(Batch b) {
                entry.draw(b);
            }
        };
    }

    private SortedDrawable createStripDrawable(Array<CellDrawEntry> entries, float sortY) {
        return new SortedDrawable() {
            @Override
            public float getSortY() {
                return sortY;
            }

            @Override
            public void draw(Batch b) {
                drawEntries(entries);
            }
        };
    }

    private void drawEntries(Array<CellDrawEntry> entries) {
        for (int i = 0; i < entries.size; i++) {
            entries.get(i).draw(batch);
        }
    }

    private static boolean contains(String[] names, String name) {
        if (name == null) return false;
        for (String n : names) if (n.equals(name)) return true;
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

    /** True if the rectangle touches unbridged water, a fence/wall, a tree trunk, a building, or leaves the map. */
    public boolean isBlocked(float x, float y, float w, float h) {
        if (x < 0f || y < 0f || x + w > widthPx || y + h > heightPx) return true;

        int firstCol = MathUtils.clamp((int) (x / tileWidth), 0, mapTilesWidth - 1);
        int lastCol = MathUtils.clamp((int) ((x + w - 0.01f) / tileWidth), 0, mapTilesWidth - 1);
        int firstRow = MathUtils.clamp((int) (y / tileHeight), 0, mapTilesHeight - 1);
        int lastRow = MathUtils.clamp((int) ((y + h - 0.01f) / tileHeight), 0, mapTilesHeight - 1);

        // 1) Simple blocking tile layers (Map 1 fences)
        for (int i = 0; i < blockingLayers.size; i++) {
            TiledMapTileLayer layer = blockingLayers.get(i);
            for (int row = firstRow; row <= lastRow; row++) {
                for (int col = firstCol; col <= lastCol; col++) {
                    if (layer.getCell(col, row) != null) return true;
                }
            }
        }

        // 2) Water tile layers: each overlapping water patch is blocked unless covered by a bridge deck.
        for (int i = 0; i < waterLayers.size; i++) {
            TiledMapTileLayer layer = waterLayers.get(i);
            for (int row = firstRow; row <= lastRow; row++) {
                for (int col = firstCol; col <= lastCol; col++) {
                    if (layer.getCell(col, row) == null) continue;
                    float ix0 = Math.max(x, col * tileWidth);
                    float iy0 = Math.max(y, row * tileHeight);
                    float ix1 = Math.min(x + w, (col + 1) * tileWidth);
                    float iy1 = Math.min(y + h, (row + 1) * tileHeight);
                    if (ix1 <= ix0 || iy1 <= iy0) continue;
                    if (!isCoveredByBridgeDeck(ix0, iy0, ix1, iy1)) return true;
                }
            }
        }

        // 3) Bridge side railings (prevent walking sideways off bridges into water or through balustrades)
        for (int i = 0; i < bridges.size; i++) {
            if (bridges.get(i).hitsRailing(x, y, w, h)) return true;
        }

        // 4) Solid object & fence collision rectangles (trees, houses, palace, fences, stone walls, gate pillars)
        tmpRect.set(x, y, w, h);
        for (int i = 0; i < blockers.size; i++) {
            if (blockers.get(i).overlaps(tmpRect)) return true;
        }
        return false;
    }

    private boolean isCoveredByBridgeDeck(float x0, float y0, float x1, float y1) {
        for (int i = 0; i < bridges.size; i++) {
            if (bridges.get(i).coversDeck(x0, y0, x1, y1)) return true;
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

    // ---------------------------------------------------------------- helper types

    private static final class CellDrawEntry {
        final TextureRegion region;
        final float x, y;
        final float rotationDeg;

        CellDrawEntry(TextureRegion region, float x, float y, float rotationDeg) {
            this.region = region;
            this.x = x;
            this.y = y;
            this.rotationDeg = rotationDeg;
        }

        void draw(Batch b) {
            if (rotationDeg == 0f) {
                b.draw(region, x, y);
            } else {
                float w = region.getRegionWidth();
                float h = region.getRegionHeight();
                b.draw(region, x, y, w / 2f, h / 2f, w, h, 1f, 1f, rotationDeg);
            }
        }
    }

    /**
     * Represents a bridge's walkable deck (overriding water tiles) and side railings.
     * Supports both angled vertical stone bridges (bridge.png) and horizontal bridges (bridge2.png).
     */
    private static final class BridgeRegion {
        final float x, y, w, h;
        final boolean vertical;

        BridgeRegion(float x, float y, float w, float h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.vertical = h > w;
        }

        boolean coversDeck(float rx0, float ry0, float rx1, float ry1) {
            if (vertical) {
                float deckMinY = y + h * 0.04f;
                float deckMaxY = y + h * 0.94f;
                if (ry0 < deckMinY || ry1 > deckMaxY) return false;
                return rx0 >= verticalDeckLeft(ry0) && rx1 <= verticalDeckRight(ry0)
                        && rx0 >= verticalDeckLeft(ry1) && rx1 <= verticalDeckRight(ry1);
            } else {
                float deckMinX = x + w * 0.02f;
                float deckMaxX = x + w * 0.98f;
                float deckMinY = y + h * 0.40f;
                float deckMaxY = y + h * 0.72f;
                return rx0 >= deckMinX && rx1 <= deckMaxX && ry0 >= deckMinY && ry1 <= deckMaxY;
            }
        }

        boolean hitsRailing(float rx, float ry, float rw, float rh) {
            float rx1 = rx + rw;
            float ry1 = ry + rh;
            if (vertical) {
                // Only block side railings along the bridge body; keep bottom/top stair entrances open.
                float railMinY = y + h * 0.14f;
                float railMaxY = y + h * 0.86f;
                if (ry1 <= railMinY || ry >= railMaxY) return false;
                float midY = MathUtils.clamp((ry + ry1) * 0.5f, railMinY, railMaxY);
                float leftDeck = verticalDeckLeft(midY);
                float rightDeck = verticalDeckRight(midY);
                float railThickness = Math.max(12f, w * 0.11f);
                boolean hitLeft = rx < leftDeck && rx1 > leftDeck - railThickness;
                boolean hitRight = rx1 > rightDeck && rx < rightDeck + railThickness;
                return hitLeft || hitRight;
            } else {
                // Only block top/bottom railings along the bridge span; keep left/right entrances open.
                float railMinX = x + w * 0.08f;
                float railMaxX = x + w * 0.92f;
                if (rx1 <= railMinX || rx >= railMaxX) return false;
                float deckMinY = y + h * 0.40f;
                float deckMaxY = y + h * 0.72f;
                boolean hitBottom = ry < deckMinY && ry1 > y + h * 0.24f;
                boolean hitTop = ry1 > deckMaxY && ry < y + h * 0.80f;
                return hitBottom || hitTop;
            }
        }

        private float verticalDeckLeft(float worldY) {
            float t = MathUtils.clamp((worldY - y) / h, 0f, 1f);
            return x + w * MathUtils.lerp(0.42f, 0.28f, t);
        }

        private float verticalDeckRight(float worldY) {
            float t = MathUtils.clamp((worldY - y) / h, 0f, 1f);
            return x + w * MathUtils.lerp(0.84f, 0.67f, t);
        }
    }

    private static final class SpriteBounds {
        final float bottomPad;
        final float baseMinX;
        final float baseMaxX;
        final float trunkCenterX;

        SpriteBounds(float bottomPad, float baseMinX, float baseMaxX, float trunkCenterX) {
            this.bottomPad = bottomPad;
            this.baseMinX = baseMinX;
            this.baseMaxX = baseMaxX;
            this.trunkCenterX = trunkCenterX;
        }
    }

    private static final class TileOpaqueBox {
        static final TileOpaqueBox EMPTY = new TileOpaqueBox(true, 0, 0, 0, 0);
        final boolean empty;
        final float minX, maxX, minY, maxY;

        TileOpaqueBox(boolean empty, float minX, float maxX, float minY, float maxY) {
            this.empty = empty;
            this.minX = minX;
            this.maxX = maxX;
            this.minY = minY;
            this.maxY = maxY;
        }

        float width() { return empty ? 0f : (maxX - minX); }
        float height() { return empty ? 0f : (maxY - minY); }
    }

    /** Temporary load-time pixel inspector that caches Pixmaps per Texture and disposes them cleanly. */
    private static final class PixmapScanner implements Disposable {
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

        SpriteBounds scanBuilding(TextureRegion region) {
            Texture tex = region.getTexture();
            SpriteBounds base = buildingCache.get(tex);
            if (base == null) {
                Pixmap pm = getPixmap(tex);
                int w = pm.getWidth(), h = pm.getHeight();
                int step = Math.max(1, w / 120);
                int minY = h, maxY = -1;
                for (int py = 0; py < h; py += step) {
                    for (int px = 0; px < w; px += step) {
                        if ((pm.getPixel(px, py) & 0xFF) > 40) {
                            if (py < minY) minY = py;
                            if (py > maxY) maxY = py;
                        }
                    }
                }
                if (maxY < minY) {
                    base = new SpriteBounds(0.08f, 0.1f, 0.9f, 0.5f);
                } else {
                    int baseTopY = maxY - Math.round((maxY - minY) * 0.28f);
                    int bMinX = w, bMaxX = -1;
                    for (int py = baseTopY; py <= maxY; py += step) {
                        for (int px = 0; px < w; px += step) {
                            if ((pm.getPixel(px, py) & 0xFF) > 120) {
                                if (px < bMinX) bMinX = px;
                                if (px > bMaxX) bMaxX = px;
                            }
                        }
                    }
                    float botPad = (h - 1 - maxY) / (float) h;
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

        SpriteBounds scanTree(TextureRegion region) {
            Texture tex = region.getTexture();
            SpriteBounds base = treeCache.get(tex);
            if (base == null) {
                Pixmap pm = getPixmap(tex);
                int w = pm.getWidth(), h = pm.getHeight();
                int step = Math.max(1, w / 120);
                int minY = h, maxY = -1;
                for (int py = 0; py < h; py += step) {
                    for (int px = 0; px < w; px += step) {
                        if ((pm.getPixel(px, py) & 0xFF) > 40) {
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
                            if ((pm.getPixel(px, py) & 0xFF) > 120) {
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

        TileOpaqueBox scanCell(TiledMapTileLayer.Cell cell) {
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

        boolean isCellPixelTransparent(TiledMapTileLayer.Cell cell, int localX, int yFromBottom) {
            TextureRegion region = cell.getTile().getTextureRegion();
            int rw = region.getRegionWidth();
            int rh = region.getRegionHeight();
            int x = cell.getFlipHorizontally() ? (rw - 1 - localX) : localX;
            int yTop = cell.getFlipVertically() ? yFromBottom : (rh - 1 - yFromBottom);
            x = MathUtils.clamp(x, 0, rw - 1);
            yTop = MathUtils.clamp(yTop, 0, rh - 1);
            Pixmap pm = getPixmap(region.getTexture());
            int alpha = pm.getPixel(region.getRegionX() + x, region.getRegionY() + yTop) & 0xFF;
            return alpha <= 40;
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
}
