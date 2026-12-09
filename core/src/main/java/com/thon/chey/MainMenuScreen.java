package com.thon.chey;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;

/**
 * The main menu: painting on the left, green panel with 3 buttons on the right.
 *
 * Everything is placed on a virtual canvas of 960 x 640 units. (0,0) is the BOTTOM-LEFT corner.
 * If the window is resized, the whole canvas is scaled to fit, so the layout never breaks.
 */
public class MainMenuScreen implements Screen {

    // ======================= THINGS YOU CAN CHANGE =======================
    // Canvas size
    private static final float WORLD_W = 960f;
    private static final float WORLD_H = 640f;

    // The green panel starts at this x. Everything left of it is the painting.
    private static final float PANEL_X = 694f;
    private static final float PANEL_W = WORLD_W - PANEL_X;
    private static final Color PANEL_GREEN = new Color(0x93C252ff);

    // Buttons
    private static final float BUTTON_W = 220f;
    private static final float BUTTON_H = 90f;
    private static final int BUTTON_FONT_SIZE = 26;
    // Vertical centre of each button, measured from the BOTTOM of the window: NEW GAME, OPTION, EXIT
    private static final float[] BUTTON_CENTER_Y = {431f, 263f, 95f};

    // Title
    private static final String TITLE_TEXT = "THON CHEY";
    private static final int TITLE_FONT_SIZE = 72;
    private static final float TITLE_RIGHT_X = 930f;          // the right end of the title text
    private static final float TITLE_CENTER_FROM_TOP = 78f;   // how far the title is from the top

    // Files (inside the "assets" folder)
    private static final String BACKGROUND_FILE = "menu/background.png";
    private static final String TITLE_FONT_FILE = "fonts/title.ttf";
    private static final String BUTTON_FONT_FILE = "fonts/button.ttf";
    // =====================================================================

    private final Main game;
    private final Stage stage;                                  // the Stage holds and draws all menu pieces
    private final Array<Texture> textures = new Array<>();      // remembered so we can free them later
    private BitmapFont titleFont;
    private BitmapFont buttonFont;
    private Label optionToast;
    private boolean startRequested = false;

    public MainMenuScreen(Main game) {
        this.game = game;
        this.stage = new Stage(new FitViewport(WORLD_W, WORLD_H), game.batch);

        // Actors are drawn in the order they are added: first = at the back.
        buildBackground();
        buildTitle();
        buildButtons();
    }

    // ---------------------------------------------------------------- building the menu

    private void buildBackground() {
        // 1) the painting. We scale it to the full height and cut off whatever sticks out on the right.
        Texture painting = track(new Texture(Gdx.files.internal(BACKGROUND_FILE)));
        painting.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        int srcW = Math.min(painting.getWidth(), Math.round(painting.getHeight() * (PANEL_X / WORLD_H)));
        Image paintingImage = new Image(new TextureRegion(painting, 0, 0, srcW, painting.getHeight()));
        paintingImage.setBounds(0, 0, PANEL_X, WORLD_H);
        stage.addActor(paintingImage);

        // 2) the green panel (a 1x1 white pixel stretched and tinted green)
        Texture pixel = makePixel();
        Image panel = new Image(pixel);
        panel.setColor(PANEL_GREEN);
        panel.setBounds(PANEL_X, 0, PANEL_W, WORLD_H);
        stage.addActor(panel);

        // 3) the thin dark line between painting and panel
        Image divider = new Image(pixel);
        divider.setColor(new Color(0.25f, 0.28f, 0.2f, 1f));
        divider.setBounds(PANEL_X - 1f, 0, 2f, WORLD_H);
        stage.addActor(divider);
    }

    private void buildTitle() {
        titleFont = Fonts.load(TITLE_FONT_FILE, TITLE_FONT_SIZE);
        Label title = new Label(TITLE_TEXT, new Label.LabelStyle(titleFont, Color.BLACK));
        float w = 640f, h = 110f;
        title.setAlignment(Align.right);
        title.setBounds(TITLE_RIGHT_X - w, WORLD_H - TITLE_CENTER_FROM_TOP - h / 2f, w, h);
        stage.addActor(title);
    }

    private void buildButtons() {
        buttonFont = Fonts.load(BUTTON_FONT_FILE, BUTTON_FONT_SIZE);
        int radius = (int) (BUTTON_H * 0.32f);

        // Three looks for a button: normal, mouse over it, being pressed.
        TextButton.TextButtonStyle style = new TextButton.TextButtonStyle();
        style.font = buttonFont;
        style.fontColor = Color.WHITE;
        style.up = drawable(makeRoundedGradient((int) BUTTON_W, (int) BUTTON_H, radius,
                new Color(0.03f, 0.03f, 0.03f, 1f), new Color(0.40f, 0.40f, 0.40f, 1f)));
        style.over = drawable(makeRoundedGradient((int) BUTTON_W, (int) BUTTON_H, radius,
                new Color(0.12f, 0.12f, 0.12f, 1f), new Color(0.55f, 0.55f, 0.55f, 1f)));
        style.down = drawable(makeRoundedGradient((int) BUTTON_W, (int) BUTTON_H, radius,
                new Color(0.40f, 0.40f, 0.40f, 1f), new Color(0.03f, 0.03f, 0.03f, 1f)));

        // NEW GAME: don't switch screens right here (we are in the middle of handling a click).
        // Just raise a flag; render() will do the switch safely on the next frame.
        addButton("NEW GAME", style, BUTTON_CENTER_Y[0], () -> startRequested = true);
        addButton("OPTION", style, BUTTON_CENTER_Y[1], this::showOptionToast);
        addButton("EXIT", style, BUTTON_CENTER_Y[2], () -> Gdx.app.exit());

        // A small message at the bottom of the panel (used by OPTION for now)
        optionToast = new Label("Options coming soon!", new Label.LabelStyle(buttonFont, Color.BLACK));
        optionToast.setAlignment(Align.center);
        optionToast.setBounds(PANEL_X, 8f, PANEL_W, 36f);
        optionToast.getColor().a = 0f;     // invisible until needed
        stage.addActor(optionToast);
    }

    private void addButton(String text, TextButton.TextButtonStyle style, float centerY, Runnable onClick) {
        TextButton button = new TextButton(text, style);
        button.setSize(BUTTON_W, BUTTON_H);
        button.setPosition(PANEL_X + (PANEL_W - BUTTON_W) / 2f, centerY - BUTTON_H / 2f);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                onClick.run();
            }
        });
        stage.addActor(button);
    }

    private void showOptionToast() {
        optionToast.clearActions();
        optionToast.addAction(Actions.sequence(
                Actions.alpha(1f), Actions.delay(1.5f), Actions.fadeOut(0.5f)));
    }

    // ---------------------------------------------------------------- texture helpers

    /** Draws a rounded rectangle whose colour goes smoothly from `top` to `bottom`. */
    private Texture makeRoundedGradient(int w, int h, int radius, Color top, Color bottom) {
        Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        pm.setBlending(Pixmap.Blending.None);
        Color c = new Color();
        for (int py = 0; py < h; py++) {
            c.set(top).lerp(bottom, py / (float) (h - 1));
            for (int px = 0; px < w; px++) {
                // distance from the "inside" of the rectangle; > radius means we are outside the rounded corner
                float dx = Math.max(Math.max(radius - (px + 0.5f), (px + 0.5f) - (w - radius)), 0f);
                float dy = Math.max(Math.max(radius - (py + 0.5f), (py + 0.5f) - (h - radius)), 0f);
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                float alpha = MathUtils.clamp(radius - dist + 0.5f, 0f, 1f);
                pm.setColor(c.r, c.g, c.b, alpha);
                pm.drawPixel(px, py);
            }
        }
        Texture tex = new Texture(pm);
        tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        pm.dispose();
        return track(tex);
    }

    private Texture makePixel() {
        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pm.setColor(Color.WHITE);
        pm.fill();
        Texture tex = new Texture(pm);
        pm.dispose();
        return track(tex);
    }

    private TextureRegionDrawable drawable(Texture texture) {
        return new TextureRegionDrawable(new TextureRegion(texture));
    }

    private Texture track(Texture texture) {
        textures.add(texture);
        return texture;
    }

    // ---------------------------------------------------------------- Screen methods (called by libGDX)

    @Override
    public void show() {
        Gdx.input.setInputProcessor(stage);   // the stage now receives mouse clicks
    }

    @Override
    public void render(float delta) {
    if (startRequested) {
        game.switchScreen(
            new CutsceneScreen(() -> game.switchScreen(new GameScreen(game)))
                .addSlide("cutscene/blackscreen.jpg",
                 "Once upon a time, there lived a couple. ...")
                .addSlide("cutscene/2.jpg", "One night the wife dreamt that she could pick the whole bunch of coconuts...")
                .addSlide("cutscene/1.jpg", "and saw a full moon.")
                .addSlide("cutscene/blackscreen.jpg",
                 "When she got up in the morning, she walked toward a fortune-teller's house, but he was not at home; so the woman told the fortune-teller's wife about her dream. ...")
                .addSlide("cutscene/3.jpg", "The fortune-teller’s wife thought that the woman would have a baby boy, and the child would become a dignitary...")
                .addSlide("cutscene/4.jpg", "Instead of telling the woman the truth, she told her that the baby boy would become a servant.")
        );
        return;
    }
        ScreenUtils.clear(0f, 0f, 0f, 1f);
        stage.act(Math.min(delta, 1 / 30f));
        stage.draw();
    }

    @Override
    public void resize(int width, int height) {
        stage.getViewport().update(width, height, true);
    }

    @Override
    public void hide() {
        Gdx.input.setInputProcessor(null);
    }

    @Override public void pause() { }

    @Override public void resume() { }

    @Override
    public void dispose() {
    
        stage.dispose();
        for (Texture t : textures) t.dispose();
        if (titleFont != null) titleFont.dispose();
        if (buttonFont != null) buttonFont.dispose();
    }
}
