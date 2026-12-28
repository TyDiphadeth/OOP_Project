package com.thon.chey.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;

/** Small helper that turns a .ttf file from assets/fonts into a BitmapFont libGDX can draw. */
public final class Fonts {

    private Fonts() { }

    /** A plain white font. */
    public static BitmapFont load(String path, int size) {
        return load(path, size, Color.WHITE, 0f, Color.BLACK);
    }

    /** A font with an outline (easier to read on top of grass). */
    public static BitmapFont load(String path, int size, Color color, float borderWidth, Color borderColor) {
        if (!Gdx.files.internal(path).exists()) {
            // Don't crash if the font file is missing: use libGDX's built-in font instead.
            Gdx.app.error("Fonts", "Missing font file " + path + " - using the default font");
            BitmapFont fallback = new BitmapFont();
            fallback.getData().setScale(size / 15f);
            fallback.setColor(color);
            return fallback;
        }
        FreeTypeFontGenerator generator = new FreeTypeFontGenerator(Gdx.files.internal(path));
        FreeTypeFontGenerator.FreeTypeFontParameter p = new FreeTypeFontGenerator.FreeTypeFontParameter();
        p.size = size;
        p.color = color;
        p.borderWidth = borderWidth;
        p.borderColor = borderColor;
        p.minFilter = Texture.TextureFilter.Linear;
        p.magFilter = Texture.TextureFilter.Linear;
        BitmapFont font = generator.generateFont(p);
        generator.dispose();
        return font;
    }
}
