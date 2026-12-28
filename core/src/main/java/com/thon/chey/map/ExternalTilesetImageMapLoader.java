package com.thon.chey.map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.maps.ImageResolver;
import com.badlogic.gdx.maps.MapObjects;
import com.badlogic.gdx.maps.tiled.TiledMap;
import com.badlogic.gdx.maps.tiled.TiledMapTileSet;
import com.badlogic.gdx.maps.tiled.TmxMapLoader;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.XmlReader.Element;

final class ExternalTilesetImageMapLoader extends TmxMapLoader {

    private static final int TILE_ID_MASK = 0x1FFFFFFF;

    @Override
    protected void addStaticTiles(FileHandle tmxFile, ImageResolver imageResolver, TiledMapTileSet tileSet,
                                  Element element, Array<Element> tileElements, String name, int firstgid,
                                  int tilewidth, int tileheight, int spacing, int margin, int offsetX, int offsetY,
                                  String imageSource, int imageWidth, int imageHeight, FileHandle image) {
        String tilesetSource = element.getAttribute("source", null);
        if (image != null || tilesetSource == null) {
            super.addStaticTiles(tmxFile, imageResolver, tileSet, element, tileElements, name, firstgid, tilewidth,
                    tileheight, spacing, margin, offsetX, offsetY, imageSource, imageWidth, imageHeight, image);
            return;
        }

        FileHandle tilesetFile = getRelativeFileHandle(tmxFile, tilesetSource);
        for (Element tileElement : tileElements) {
            Element imageElement = tileElement.getChildByName("image");
            if (imageElement == null) continue;

            FileHandle tileImage = getRelativeFileHandle(tilesetFile, imageElement.getAttribute("source"));
            int tileId = firstgid + tileElement.getIntAttribute("id");
            addStaticTiledMapTile(tileSet, imageResolver.getImage(tileImage.path()), tileId, offsetX, offsetY);
        }
    }

    @Override
    protected void loadObject(TiledMap map, MapObjects objects, Element element, float heightInPixels) {
        if ("object".equals(element.getName()) && element.hasAttribute("gid")) {
            int gid = (int) Long.parseLong(element.getAttribute("gid"));
            int tileId = gid & TILE_ID_MASK;
            if (map.getTileSets().getTile(tileId) == null) {
                Gdx.app.log("MapLoader", "Skipping object with missing tile gid=" + tileId);
                return;
            }
        }
        super.loadObject(map, objects, element, heightInPixels);
    }
}
