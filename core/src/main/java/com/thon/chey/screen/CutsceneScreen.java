package com.thon.chey.screen;

import com.badlogic.gdx.Gdx;
import com.thon.chey.ui.Fonts;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ScreenUtils;

/**
 * Visual-novel style cutscene.
 *  - Click / ENTER / SPACE = next slide (image changes)
 *  - Text types out letter by letter on every slide
 *  - Clicking while text is typing completes it instantly first
 *  - After the last slide, onFinish runs (on the next frame, like your menu does)
 */
public class CutsceneScreen implements Screen {

    private static class Slide {
        final String imagePath, text;
        Texture texture;
        Slide(String imagePath, String text) { this.imagePath = imagePath; this.text = text; }
    }

    // ======================= Speed =======================
    private static final float SECONDS_PER_CHAR = 0.035f;   // typing speed (lower = faster)
    private static final String FONT_FILE = "fonts/button.ttf";
    private static final int FONT_SIZE = 26;
    // =====================================================================

    private final Runnable onFinish;
    private final Array<Slide> slides = new Array<>();

    private SpriteBatch batch;
    private ShapeRenderer shapes;
    private BitmapFont font;

    private int index = 0;
    private int charCount = 0;
    private float charTimer = 0f;
    private float fade = 0f;
    private float blink = 0f;
    private boolean finished = false;   // raised by a click, handled in render()

    public CutsceneScreen(Runnable onFinish) {
        this.onFinish = onFinish;
    }

    /** Image path is relative to the assets folder, e.g. "cutscene/1.jpg". */
    public CutsceneScreen addSlide(String imagePath, String text) {
        slides.add(new Slide(imagePath, text));
        return this;
    }

    @Override
    public void show() {
        batch = new SpriteBatch();
        shapes = new ShapeRenderer();
        font = Fonts.load(FONT_FILE, FONT_SIZE);

        for (Slide s : slides) {
            if (Gdx.files.internal(s.imagePath).exists()) s.texture = new Texture(Gdx.files.internal(s.imagePath));
            else Gdx.app.log("Cutscene", "Missing image: " + s.imagePath);
        }

        Gdx.input.setInputProcessor(new InputAdapter() {
            @Override public boolean touchDown(int x, int y, int pointer, int button) { advance(); return true; }
            @Override public boolean keyDown(int keycode) {
                if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) { advance(); return true; }
                return false;
            }
        });

        resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
    }

    private boolean textDone() { return charCount >= slides.get(index).text.length(); }

    private void advance() {
        if (slides.size == 0) return;
        if (!textDone()) {                          // 1st click: finish the text
            charCount = slides.get(index).text.length();
        } else if (index < slides.size - 1) {       // 2nd click: next slide
            index++;
            charCount = 0; charTimer = 0f; fade = 0f;
        } else {                                    // last slide: leave the cutscene
            finished = true;
        }
    }

    @Override
    public void render(float delta) {
        if (finished) {                             // switch screens safely, outside the click handler
            finished = false;
            if (onFinish != null) onFinish.run();
            return;
        }
        if (slides.size == 0) return;

        // ---- update ----
        delta = Math.min(delta, 1 / 30f);
        fade = Math.min(1f, fade + delta * 2.5f);
        blink += delta;
        if (!textDone()) {
            charTimer += delta;
            while (charTimer >= SECONDS_PER_CHAR && !textDone()) {
                charCount++;
                charTimer -= SECONDS_PER_CHAR;
            }
        }

        // ---- draw ----
        ScreenUtils.clear(0, 0, 0, 1);
        float w = Gdx.graphics.getWidth(), h = Gdx.graphics.getHeight();
        Slide slide = slides.get(index);

        batch.begin();
        if (slide.texture != null) {
            batch.setColor(1, 1, 1, fade);
            batch.draw(slide.texture, 0, 0, w, h);
            batch.setColor(1, 1, 1, 1);
        }
        batch.end();

        float margin = 30, boxH = h * 0.20f;
        Gdx.gl.glEnable(GL20.GL_BLEND);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0, 0, 0, 0.75f);
        shapes.rect(margin, margin, w - margin * 2, boxH);
        shapes.end();
        shapes.begin(ShapeRenderer.ShapeType.Line);
        shapes.setColor(0.9f, 0.78f, 0.47f, 1f);
        shapes.rect(margin, margin, w - margin * 2, boxH);
        shapes.end();

        batch.begin();
        font.draw(batch, slide.text.substring(0, charCount),
                margin + 20, margin + boxH - 20, w - margin * 2 - 40, Align.left, true);
        if (textDone() && ((int) (blink * 2)) % 2 == 0) {
            font.draw(batch, "v", w - margin - 35, margin + 30);   // "click to continue" marker
        }
        batch.end();
    }

    @Override
    public void resize(int width, int height) {
        if (batch == null) return;
        batch.getProjectionMatrix().setToOrtho2D(0, 0, width, height);
        shapes.getProjectionMatrix().setToOrtho2D(0, 0, width, height);
    }

    @Override public void pause() {}
    @Override public void resume() {}
    @Override public void hide() { dispose(); }

    @Override
    public void dispose() {
        if (batch != null)  { batch.dispose();  batch = null; }
        if (shapes != null) { shapes.dispose(); shapes = null; }
        if (font != null)   { font.dispose();   font = null; }
        for (Slide s : slides) if (s.texture != null) { s.texture.dispose(); s.texture = null; }
    }
}
