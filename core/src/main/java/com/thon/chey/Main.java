// package com.thon.chey;

// import com.badlogic.gdx.ApplicationAdapter;
// import com.badlogic.gdx.graphics.Texture;
// import com.badlogic.gdx.graphics.g2d.SpriteBatch;
// import com.badlogic.gdx.utils.ScreenUtils;

// /** {@link com.badlogic.gdx.ApplicationListener} implementation shared by all platforms. */
// public class Main extends ApplicationAdapter {
//     private SpriteBatch batch;
//     private Texture image;

//     @Override
//     public void create() {      // create screen
//         setScreen(new firstScreen());
//     }

//     public void resize(int width, int height) {
//         // Handle screen resizing if necessary
//     }

//     @Override
//     public void render() {      // render screen
//         ScreenUtils.clear(0.15f, 0.15f, 0.2f, 1f);
//         batch.begin();
//         batch.draw(image, 140, 210);
//         batch.end();
//     }

//     public void pause() {
//         // Handle pause if necessary
//     }

//     public void resume() {
//         // Handle resume if necessary
//     }

//     @Override
//     public void dispose() {    // dispose or free of resources when not needed
//         batch.dispose();
//         image.dispose();
//     }
// }

package com.thon.chey;

<<<<<<< HEAD
import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.maps.ImageResolver;
import com.badlogic.gdx.maps.MapGroupLayer;
import com.badlogic.gdx.maps.MapLayer;
import com.badlogic.gdx.maps.MapObject;
import com.badlogic.gdx.maps.MapProperties;
import com.badlogic.gdx.maps.tiled.TiledMap;
import com.badlogic.gdx.maps.tiled.TiledMapTile;
import com.badlogic.gdx.maps.tiled.TiledMapTileLayer;
import com.badlogic.gdx.maps.tiled.TiledMapTileSet;
import com.badlogic.gdx.maps.tiled.TmxMapLoader;
import com.badlogic.gdx.maps.tiled.objects.TiledMapTileMapObject;
import com.badlogic.gdx.maps.tiled.renderers.OrthogonalTiledMapRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.IntArray;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.XmlReader;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;

/** {@link com.badlogic.gdx.ApplicationListener} implementation shared by all platforms. */
public class Main extends ApplicationAdapter {

    private static final String MAP_PATH = "tilemaps/maps/mlu-sla.tmx";
    private static final float VIEWPORT_WIDTH = 480f;
    private static final float VIEWPORT_HEIGHT = 360f;

    private TiledMap map;
    private OrthogonalTiledMapRenderer mapRenderer;
    private OrthographicCamera camera;
    private Viewport viewport;

    private Player player;
    private final Array<TiledMapTileLayer> fenceLayers = new Array<>();
    private final Array<TiledMapTileMapObject> groundTreeDecals = new Array<>();
    private final Array<TreeObject> solidTrees = new Array<>();
    private int[] backgroundLayerIndices = new int[0];

    private static final class TreeObject {
        final TiledMapTileMapObject tileObject;
        final Rectangle trunkBounds;

        TreeObject(TiledMapTileMapObject tileObject, Rectangle trunkBounds) {
            this.tileObject = tileObject;
            this.trunkBounds = trunkBounds;
        }
    }

    private float mapPixelWidth;
    private float mapPixelHeight;
    private float tileWidth;
    private float tileHeight;

    @Override
    public void create() {
        map = loadMapWithExternalImageCollectionFix(MAP_PATH);

        MapProperties props = map.getProperties();
        int mapTilesX = props.get("width", Integer.class);
        int mapTilesY = props.get("height", Integer.class);
        tileWidth = props.get("tilewidth", Integer.class);
        tileHeight = props.get("tileheight", Integer.class);
        mapPixelWidth = mapTilesX * tileWidth;
        mapPixelHeight = mapTilesY * tileHeight;

        collectFenceLayers();
        collectTreeObjects();
        collectRenderLayerGroups();

        mapRenderer = new OrthogonalTiledMapRenderer(map) {
            @Override
            public void renderObject(MapObject object) {
                if (object instanceof TiledMapTileMapObject) {
                    TiledMapTileMapObject tileObj = (TiledMapTileMapObject) object;
                    if (!tileObj.isVisible()) {
                        return;
                    }
                    drawTileObject(getBatch(), tileObj);
                }
            }
        };

        camera = new OrthographicCamera();
        viewport = new FitViewport(VIEWPORT_WIDTH, VIEWPORT_HEIGHT, camera);
        viewport.apply(true);

        player = new Player(mapPixelWidth / 2f, mapPixelHeight / 2f);
        ensureSafeSpawn(player.getBounds());
    }

    /**
     * Workaround for libGDX 1.14.2 TmxMapLoader resolving collection-of-images tileset paths
     * relative to the .tmx file instead of the external .tsx file.
     */
    private TiledMap loadMapWithExternalImageCollectionFix(String mapPath) {
        return new TmxMapLoader() {
            @Override
            protected void addStaticTiles(
                FileHandle tmxFile,
                ImageResolver imageResolver,
                TiledMapTileSet tileSet,
                XmlReader.Element element,
                Array<XmlReader.Element> tileElements,
                String name,
                int firstgid,
                int tilewidth,
                int tileheight,
                int spacing,
                int margin,
                int offsetX,
                int offsetY,
                String imageSource,
                int imageWidth,
                int imageHeight,
                FileHandle image
            ) {
                String tsxSource = element.getAttribute("source", null);
                FileHandle baseFile = tsxSource != null ? getRelativeFileHandle(tmxFile, tsxSource) : tmxFile;
                super.addStaticTiles(
                    baseFile,
                    imageResolver,
                    tileSet,
                    element,
                    tileElements,
                    name,
                    firstgid,
                    tilewidth,
                    tileheight,
                    spacing,
                    margin,
                    offsetX,
                    offsetY,
                    imageSource,
                    imageWidth,
                    imageHeight,
                    image
                );
            }
        }.load(mapPath);
    }

    private void collectFenceLayers() {
        MapLayer fenceLayer = map.getLayers().get("fence");
        if (fenceLayer != null) {
            collectTileLayers(fenceLayer, fenceLayers);
        }
    }

    private void collectTreeObjects() {
        TiledMapTileSet treeSet = map.getTileSets().getTileSet("tree");
        Integer treeFirstGid = treeSet != null
            ? treeSet.getProperties().get("firstgid", Integer.class)
            : null;

        Array<MapLayer> treeLayers = new Array<>();
        collectLayersByName(map.getLayers(), "tree-obj", treeLayers);
        if (treeLayers.isEmpty()) {
            collectLayersByName(map.getLayers(), "tree", treeLayers);
        }

        for (MapLayer layer : treeLayers) {
            collectTileObjects(layer, treeFirstGid);
        }

        // Draw trees from back (higher Y) to front (lower Y) for natural depth ordering.
        solidTrees.sort((a, b) -> Float.compare(b.trunkBounds.y, a.trunkBounds.y));
    }

    private void collectLayersByName(Iterable<MapLayer> layers, String targetName, Array<MapLayer> out) {
        for (MapLayer layer : layers) {
            if (targetName.equals(layer.getName())) {
                out.add(layer);
            } else if (layer instanceof MapGroupLayer) {
                collectLayersByName(((MapGroupLayer) layer).getLayers(), targetName, out);
            }
        }
    }

    private void collectTileObjects(MapLayer layer, Integer treeFirstGid) {
        if (layer instanceof MapGroupLayer) {
            for (MapLayer child : ((MapGroupLayer) layer).getLayers()) {
                collectTileObjects(child, treeFirstGid);
            }
            return;
        }

        for (MapObject object : layer.getObjects()) {
            if (!(object instanceof TiledMapTileMapObject)) {
                continue;
            }
            TiledMapTileMapObject tileObj = (TiledMapTileMapObject) object;
            if (!tileObj.isVisible()) {
                continue;
            }
            if (isSolidTreeTile(tileObj.getTile(), treeFirstGid)) {
                solidTrees.add(new TreeObject(tileObj, createTrunkBounds(tileObj)));
            } else {
                groundTreeDecals.add(tileObj);
            }
        }
    }

    private boolean isSolidTreeTile(TiledMapTile tile, Integer treeFirstGid) {
        if (tile == null || treeFirstGid == null) {
            return false;
        }
        int localId = tile.getId() - treeFirstGid;
        // tree.tsx: 0=banana, 2=coco-st, 4=curve-coco, 7=palm (1), 8=palm
        return localId == 0 || localId == 2 || localId == 4 || localId == 7 || localId == 8;
    }

    private Rectangle createTrunkBounds(TiledMapTileMapObject tileObj) {
        TextureRegion region = tileObj.getTile().getTextureRegion();
        float objWidth = region.getRegionWidth() * tileObj.getScaleX();
        float objHeight = region.getRegionHeight() * tileObj.getScaleY();
        float trunkWidth = Math.min(26f, objWidth * 0.20f);
        float trunkHeight = Math.min(20f, objHeight * 0.12f);
        float trunkX = tileObj.getX() + (objWidth - trunkWidth) / 2f;
        float trunkY = tileObj.getY() + objHeight * 0.03f;
        return new Rectangle(trunkX, trunkY, trunkWidth, trunkHeight);
    }

    private void collectRenderLayerGroups() {
        IntArray background = new IntArray();
        for (int i = 0; i < map.getLayers().size(); i++) {
            String name = map.getLayers().get(i).getName();
            if (!"tree-obj".equals(name) && !"tree".equals(name)) {
                background.add(i);
            }
        }
        backgroundLayerIndices = background.toArray();
    }

    private void collectTileLayers(MapLayer layer, Array<TiledMapTileLayer> out) {
        if (layer instanceof TiledMapTileLayer) {
            out.add((TiledMapTileLayer) layer);
        } else if (layer instanceof MapGroupLayer) {
            for (MapLayer child : ((MapGroupLayer) layer).getLayers()) {
                collectTileLayers(child, out);
            }
        }
    }

    private void drawTileObject(Batch batch, TiledMapTileMapObject tileObj) {
        TextureRegion region = tileObj.getTile().getTextureRegion();
        batch.draw(
            region,
            tileObj.getX(),
            tileObj.getY(),
            tileObj.getOriginX(),
            tileObj.getOriginY(),
            region.getRegionWidth(),
            region.getRegionHeight(),
            tileObj.getScaleX(),
            tileObj.getScaleY(),
            -tileObj.getRotation()
        );
    }

    private void ensureSafeSpawn(Rectangle bounds) {
        if (!isBlocked(bounds)) {
            return;
        }

        float startX = bounds.x;
        float startY = bounds.y;
        int maxRadius = (int) Math.max(mapPixelWidth / tileWidth, mapPixelHeight / tileHeight);

        for (int r = 1; r <= maxRadius; r++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    if (Math.abs(dx) != r && Math.abs(dy) != r) {
                        continue;
                    }
                    float candidateX = MathUtils.clamp(
                        startX + dx * tileWidth,
                        0f,
                        mapPixelWidth - bounds.width
                    );
                    float candidateY = MathUtils.clamp(
                        startY + dy * tileHeight,
                        0f,
                        mapPixelHeight - bounds.height
                    );
                    bounds.setPosition(candidateX, candidateY);
                    if (!isBlocked(bounds)) {
                        return;
                    }
                }
            }
        }
        bounds.setPosition(startX, startY);
    }

    private boolean isBlocked(Rectangle bounds) {
        return isFenceBlocked(bounds) || isTreeTrunkBlocked(bounds);
    }

    private boolean isTreeTrunkBlocked(Rectangle bounds) {
        for (TreeObject tree : solidTrees) {
            if (bounds.overlaps(tree.trunkBounds)) {
                return true;
            }
        }
        return false;
    }

    private boolean isFenceBlocked(Rectangle bounds) {
        if (fenceLayers.isEmpty()) {
            return false;
        }

        int minTileX = Math.max(0, (int) Math.floor(bounds.x / tileWidth));
        int maxTileX = Math.max(0, (int) Math.floor((bounds.x + bounds.width - 0.001f) / tileWidth));
        int minTileY = Math.max(0, (int) Math.floor(bounds.y / tileHeight));
        int maxTileY = Math.max(0, (int) Math.floor((bounds.y + bounds.height - 0.001f) / tileHeight));

        for (TiledMapTileLayer layer : fenceLayers) {
            for (int ty = minTileY; ty <= maxTileY; ty++) {
                for (int tx = minTileX; tx <= maxTileX; tx++) {
                    TiledMapTileLayer.Cell cell = layer.getCell(tx, ty);
                    if (cell != null && cell.getTile() != null) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public void render() {
        float delta = Math.min(Gdx.graphics.getDeltaTime(), 1f / 20f);
        player.update(delta, mapPixelWidth, mapPixelHeight, this::isBlocked);

        updateCamera();

        ScreenUtils.clear(0.12f, 0.14f, 0.12f, 1f);
        mapRenderer.setView(camera);
        if (backgroundLayerIndices.length > 0) {
            mapRenderer.render(backgroundLayerIndices);
        }

        Batch batch = mapRenderer.getBatch();
        batch.setProjectionMatrix(camera.combined);
        batch.begin();

        for (TiledMapTileMapObject decal : groundTreeDecals) {
            drawTileObject(batch, decal);
        }

        float playerFeetY = player.getBounds().y;
        int i = 0;
        while (i < solidTrees.size && solidTrees.get(i).trunkBounds.y > playerFeetY) {
            drawTileObject(batch, solidTrees.get(i).tileObject);
            i++;
        }

        player.render(batch);

        while (i < solidTrees.size) {
            drawTileObject(batch, solidTrees.get(i).tileObject);
            i++;
        }

        batch.end();
=======
import com.badlogic.gdx.Game;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

/**
 * The "boss" of the game. It starts the first screen and lets screens switch to each other.
 *
 * We extend Game (not ApplicationAdapter) because Game knows how to run a Screen:
 * it calls render()/resize() of whatever screen is active.
 */
public class Main extends Game {

    /** One SpriteBatch shared by every screen (a batch is what draws images on the screen). */
    public SpriteBatch batch;

    @Override
    public void create() {
        batch = new SpriteBatch();
        setScreen(new MainMenuScreen(this));   // the game starts on the menu
    }

    /** Go to another screen and free the memory used by the old one. */
    public void switchScreen(Screen next) {
        Screen old = getScreen();
        setScreen(next);
        if (old != null) old.dispose();
>>>>>>> 716259c84842da554d055a966731ef76cfab2ca9
    }

    private void updateCamera() {
        float halfW = camera.viewportWidth / 2f;
        float halfH = camera.viewportHeight / 2f;

        camera.position.x = mapPixelWidth <= camera.viewportWidth
            ? mapPixelWidth / 2f
            : MathUtils.clamp(player.getCenterX(), halfW, mapPixelWidth - halfW);

        camera.position.y = mapPixelHeight <= camera.viewportHeight
            ? mapPixelHeight / 2f
            : MathUtils.clamp(player.getCenterY(), halfH, mapPixelHeight - halfH);

        camera.update();
    }

    @Override
    public void resize(int width, int height) {
        viewport.update(width, height);
    }

    @Override
    public void dispose() {
<<<<<<< HEAD
        player.dispose();
        mapRenderer.dispose();
        map.dispose();
=======
        Screen current = getScreen();
        super.dispose();
        if (current != null) current.dispose();
        batch.dispose();
>>>>>>> 716259c84842da554d055a966731ef76cfab2ca9
    }
}
