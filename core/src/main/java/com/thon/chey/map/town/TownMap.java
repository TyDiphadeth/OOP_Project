package com.thon.chey.map.town;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.maps.objects.TextureMapObject;
import com.badlogic.gdx.maps.tiled.TiledMapTile;
import com.badlogic.gdx.maps.tiled.TiledMapTileLayer;
import com.badlogic.gdx.maps.tiled.TiledMapTileSet;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectMap;
import com.thon.chey.map.GameMap;
import com.thon.chey.map.MapPixmapScanner;
import com.thon.chey.map.SortedDrawable;

/**
 * Specialized map for Map 2 (khmer-ancient-town.tmx): adds walkable bridges with side railings,
 * Khmer stilt houses and the royal palace footprint, pixel-scanned town trees, and Y-sorted
 * bamboo fences, stone walls, and walkable stone archway gates.
 */
public class TownMap extends GameMap {

    /** Standing fence/wall tile layers that are BOTH Y-sorted with the player AND blocking. */
    private static final String[] SORTED_WALL_TILE_LAYERS = {"bamboo fence", "bamboo2", "stone-fence", "s-f"};
    /** Ground tilesets that should render flat without blocking even if painted onto a wall layer. */
    private static final String[] GROUND_TILESET_NAMES = {"Grass and Path", "land", "base", "tiles"};
    /** Object layers containing bridges (drawn flat over water, walkable over water, railings block sides). */
    private static final String[] BRIDGE_OBJECT_LAYERS = {"bridge"};
    /** Object layers containing buildings (houses and palace). */
    private static final String[] BUILDING_OBJECT_LAYERS = {"house"};
    /** Object layers where every valid non-rotated object is a standing tree. */
    private static final String[] TREE_OBJECT_LAYERS = {"tree1", "tree2"};

    /** Animated water foam layers drawn above water that should NOT count as dry land cover. */
    private static final String[] WATER_EFFECT_TILE_LAYERS = {"wave", "wave1", "wave2"};

    private static final float PALACE_MIN_WIDTH = 700f;
    private static final float BRIDGE_MIN_SIZE = 50f;
    private static final float GATE_DOORWAY_HALF_WIDTH = 18f;

    private final Array<BridgeRegion> bridges = new Array<>();
    private final Array<TiledMapTileLayer> orderedTileLayers = new Array<>();
    private final ObjectMap<TiledMapTileLayer, MapPixmapScanner.TileOpaqueBox[][]> waterBoundsByLayer = new ObjectMap<>();

    public TownMap(String tmxPath, Batch batch) {
        super(tmxPath, batch, false);
        buildLayers();
    }

    @Override
    protected boolean handleTileLayer(TiledMapTileLayer tileLayer, String name, boolean visible, MapPixmapScanner scanner) {
        if (containsIgnoreCase(SORTED_WALL_TILE_LAYERS, name)) {
            collectSortedWallLayer(tileLayer, visible, scanner);
            return true;
        }
        if (visible && !containsIgnoreCase(WATER_EFFECT_TILE_LAYERS, name)) {
            orderedTileLayers.add(tileLayer);
        }
        return false;
    }

    @Override
    protected void onLayersBuilt(MapPixmapScanner scanner) {
        Array<TiledMapTileLayer.Cell> coveringCells = new Array<>();
        for (int wi = 0; wi < waterLayers.size; wi++) {
            TiledMapTileLayer waterLayer = waterLayers.get(wi);
            int layerIdx = orderedTileLayers.indexOf(waterLayer, true);
            Array<TiledMapTileLayer> landLayersAbove = new Array<>();
            if (layerIdx >= 0) {
                for (int li = layerIdx + 1; li < orderedTileLayers.size; li++) {
                    TiledMapTileLayer above = orderedTileLayers.get(li);
                    if (!waterLayers.contains(above, true)) {
                        landLayersAbove.add(above);
                    }
                }
            }

            int cols = waterLayer.getWidth();
            int rows = waterLayer.getHeight();
            MapPixmapScanner.TileOpaqueBox[][] grid = new MapPixmapScanner.TileOpaqueBox[rows][cols];
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    TiledMapTileLayer.Cell waterCell = waterLayer.getCell(c, r);
                    if (waterCell == null || waterCell.getTile() == null) continue;
                    coveringCells.clear();
                    for (int li = 0; li < landLayersAbove.size; li++) {
                        TiledMapTileLayer.Cell cover = landLayersAbove.get(li).getCell(c, r);
                        if (cover != null && cover.getTile() != null) {
                            coveringCells.add(cover);
                        }
                    }
                    grid[r][c] = scanner.scanVisibleWaterCell(waterCell, coveringCells);
                }
            }
            waterBoundsByLayer.put(waterLayer, grid);
        }
        orderedTileLayers.clear();
    }

    @Override
    protected Rectangle getWaterCellBounds(TiledMapTileLayer layer, int col, int row, Rectangle out) {
        MapPixmapScanner.TileOpaqueBox[][] grid = waterBoundsByLayer.get(layer);
        if (grid == null) {
            return super.getWaterCellBounds(layer, col, row, out);
        }
        MapPixmapScanner.TileOpaqueBox box = grid[row][col];
        if (box == null || box.empty) return null;
        return out.set(col * tileWidth + box.minX, row * tileHeight + box.minY, box.width(), box.height());
    }

    @Override
    protected boolean handleTextureObject(String layerName, TextureMapObject object,
                                          Array<SortedDrawable> layerFlatProps, MapPixmapScanner scanner) {
        if (containsIgnoreCase(BRIDGE_OBJECT_LAYERS, layerName)) {
            addBridgeOrDecor(object, layerFlatProps);
            return true;
        }
        if (containsIgnoreCase(BUILDING_OBJECT_LAYERS, layerName)) {
            addBuilding(object, scanner);
            return true;
        }
        if (containsIgnoreCase(TREE_OBJECT_LAYERS, layerName)) {
            addTownTree(object, scanner);
            return true;
        }
        return false;
    }

    @Override
    protected boolean isWaterWalkable(float x0, float y0, float x1, float y1) {
        for (int i = 0; i < bridges.size; i++) {
            if (bridges.get(i).coversDeck(x0, y0, x1, y1)) return true;
        }
        return false;
    }

    @Override
    protected boolean isExtraBlocked(float x, float y, float w, float h) {
        for (int i = 0; i < bridges.size; i++) {
            if (bridges.get(i).hitsRailing(x, y, w, h)) return true;
        }
        return false;
    }

    // DEBUG HITBOXES: draws bridge decks (green) and railings (yellow) when F3 is toggled
    @Override
    protected void renderExtraDebug(ShapeRenderer shapes) {
        for (int i = 0; i < bridges.size; i++) {
            bridges.get(i).renderDebug(shapes);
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
            bridges.add(new BridgeRegion(x, y, width, height, rotation));
            // For vertical stone bridges (bridge.png), Y-sort only the top Naga (dragon) heads strip
            // (where the center roadway is 100% transparent) so Thon Chey walks behind them without floor overlap.
            if (height > width) {
                addVerticalBridgeStatueOverlay(region, x, y, scaleX, scaleY, rotation,
                        0f, 0.81f, 1f, 1f, 0.35f, 0.82f);
            }
        }
    }

    /**
     * Crops a sub-region of a rotated vertical bridge (such as the Naga dragon heads) and registers it
     * as a Y-sorted standing prop at the exact matching rotated world position.
     */
    private void addVerticalBridgeStatueOverlay(
            TextureRegion baseRegion, float x, float y, float scaleX, float scaleY, float rotation,
            float minXFrac, float minYFracFromBottom, float maxXFrac, float maxYFracFromBottom,
            float sortXFrac, float sortYFracFromBottom) {
        int rw = baseRegion.getRegionWidth();
        int rh = baseRegion.getRegionHeight();
        int srcX = MathUtils.clamp(Math.round(rw * minXFrac), 0, rw - 1);
        int srcRight = MathUtils.clamp(Math.round(rw * maxXFrac), srcX + 1, rw);
        int srcTop = MathUtils.clamp(Math.round(rh * (1f - maxYFracFromBottom)), 0, rh - 1);
        int srcBottom = MathUtils.clamp(Math.round(rh * (1f - minYFracFromBottom)), srcTop + 1, rh);
        int srcW = srcRight - srcX;
        int srcH = srcBottom - srcTop;
        if (srcW <= 0 || srcH <= 0) return;

        TextureRegion sub = new TextureRegion(
                baseRegion.getTexture(),
                baseRegion.getRegionX() + srcX,
                baseRegion.getRegionY() + srcTop,
                srcW,
                srcH);

        float localX = srcX * scaleX;
        float localY = (rh - srcBottom) * scaleY;
        float rad = -rotation * MathUtils.degreesToRadians;
        float cos = MathUtils.cos(rad);
        float sin = MathUtils.sin(rad);
        float subWorldX = x + localX * cos - localY * sin;
        float subWorldY = y + localX * sin + localY * cos;

        float sortLocalX = rw * scaleX * sortXFrac;
        float sortLocalY = rh * scaleY * sortYFracFromBottom;
        float sortY = y + sortLocalX * sin + sortLocalY * cos;

        standingProps.add(createTextureDrawable(sub, subWorldX, subWorldY, scaleX, scaleY, rotation, sortY));
    }

    // ---------------------------------------------------------------- buildings (houses & palace)

    private void addBuilding(TextureMapObject object, MapPixmapScanner scanner) {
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
                    height * 0.77f));
            return;
        }

        // Traditional Khmer stilt house: align baseline to the stilts/foundation (leaving open yard
        // beside protruding front stairs walkable) and block the lower house body.
        MapPixmapScanner.SpriteBounds bounds = scanner.scanBuilding(region);
        float groundY = y + height * bounds.bottomPad;
        float sortY = groundY + 4f;
        standingProps.add(createTextureDrawable(region, x, y, scaleX, scaleY, rotation, sortY));

        float baseLeft = x + width * bounds.baseMinX;
        float baseRight = x + width * bounds.baseMaxX;
        float insetX = Math.min(18f, (baseRight - baseLeft) * 0.06f);
        float blockX = baseLeft + insetX;
        float blockW = Math.max(24f, (baseRight - baseLeft) - insetX * 2f);
        float blockY = groundY + 6f;
        float blockH = Math.max(24f, height * 0.24f);
        blockers.add(new Rectangle(blockX, blockY, blockW, blockH));
    }

    // ---------------------------------------------------------------- town trees

    private void addTownTree(TextureMapObject object, MapPixmapScanner scanner) {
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

        MapPixmapScanner.SpriteBounds bounds = scanner.scanTree(region);
        float groundY = y + height * bounds.bottomPad;
        standingProps.add(createTextureDrawable(region, x, y, scaleX, scaleY, rotation, groundY));

        if (TREES_BLOCK_PLAYER && rotation == 0f) {
            float trunkCenterX = x + width * bounds.trunkCenterX;
            float trunkW = MathUtils.clamp(width * 0.14f, 16f, 26f);
            blockers.add(new Rectangle(trunkCenterX - trunkW / 2f, groundY, trunkW, TRUNK_H));
        }
    }

    // ---------------------------------------------------------------- Y-sorted fence & wall tile layers

    /**
     * Converts a fence/wall tile layer into Y-sorted drawables and tight opaque collision boxes.
     * Supports horizontal bamboo fences, vertical bamboo posts, horizontal stone walls,
     * vertical stone walls, and walkable stone archway gates (such as the palace gate).
     */
    private void collectSortedWallLayer(TiledMapTileLayer layer, boolean visible, MapPixmapScanner scanner) {
        int cols = layer.getWidth();
        int rows = layer.getHeight();
        boolean isGateCapableLayer = "s-f".equalsIgnoreCase(layer.getName());
        boolean isStoneWallLayer = "stone-fence".equalsIgnoreCase(layer.getName());

        boolean[][] handled = new boolean[cols][rows];

        // 0) Any flat ground/grass tiles accidentally painted on a wall layer render flat with no collision.
        Array<CellDrawEntry> flatGroundTiles = new Array<>();
        for (int c = 0; c < cols; c++) {
            for (int r = 0; r < rows; r++) {
                TiledMapTileLayer.Cell cell = layer.getCell(c, r);
                if (cell == null || cell.getTile() == null) continue;
                if (isGroundTilesetTile(cell.getTile())) {
                    handled[c][r] = true;
                    if (visible) {
                        flatGroundTiles.add(createCellDrawEntry(cell, c * tileWidth, r * tileHeight));
                    }
                }
            }
        }
        if (visible && flatGroundTiles.size > 0) {
            backgroundDraws.add(() -> drawEntries(flatGroundTiles));
        }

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

                MapPixmapScanner.TileOpaqueBox box = scanner.scanCell(cell);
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
                    MapPixmapScanner.TileOpaqueBox nextBox = scanner.scanCell(next);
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
                        float blockH = Math.min(40f, blockTop - blockBottom);
                        blockers.add(new Rectangle(baseWorldX + box.minX, blockBottom, box.width(), blockH));
                    }
                } else {
                    // Horizontal bamboo fence: ignore standalone 4px tip cells; block thin post base (10px).
                    if (box.height() > 8f) {
                        float blockH = Math.min(10f, box.height());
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
    private void collectArchwayGates(TiledMapTileLayer layer, boolean visible, MapPixmapScanner scanner, boolean[][] handled) {
        int cols = layer.getWidth();
        int rows = layer.getHeight();
        boolean[][] isWideGateSeed = new boolean[cols][rows];

        for (int c = 0; c < cols; c++) {
            for (int r = 0; r < rows; r++) {
                if (handled[c][r]) continue;
                TiledMapTileLayer.Cell cell = layer.getCell(c, r);
                if (cell == null || cell.getTile() == null) continue;
                MapPixmapScanner.TileOpaqueBox box = scanner.scanCell(cell);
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
                        MapPixmapScanner.TileOpaqueBox nBox = scanner.scanCell(nCell);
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

                // Block left and right stone gate pillars flush with the adjacent stone wall height,
                // leaving the center doorway generously walkable.
                float pillarBottomY = (minR + 1) * tileHeight;
                float pillarH = 40f;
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
    private float findGateDoorwayCenterX(TiledMapTileLayer layer, int minC, int maxC, int row, MapPixmapScanner scanner) {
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

    private boolean isGroundTilesetTile(TiledMapTile tile) {
        int id = tile.getId();
        for (String tsName : GROUND_TILESET_NAMES) {
            TiledMapTileSet tileSet = map.getTileSets().getTileSet(tsName);
            if (tileSet != null && tileSet.getTile(id) == tile) {
                return true;
            }
        }
        return false;
    }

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
}
