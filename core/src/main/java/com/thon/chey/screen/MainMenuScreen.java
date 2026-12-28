package com.thon.chey.screen;

import com.badlogic.gdx.Gdx;
import com.thon.chey.Main;
import com.thon.chey.map.mlusla.MluSlaScreen;
import com.thon.chey.ui.Fonts;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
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
import com.badlogic.gdx.utils.viewport.ExtendViewport;

/**
 * The main menu: full-screen painting, title at the top left, plain text menu below it.
 *
 * Menu elements are placed on a virtual canvas of 960 x 640 units. (0,0) is the BOTTOM-LEFT corner.
 * If the window is resized, the canvas expands to fill it while the menu stays anchored to the left.
 */
public class MainMenuScreen implements Screen {

    // ======================= THINGS YOU CAN CHANGE =======================
    // Canvas size
    private static final float WORLD_W = 960f;
    private static final float WORLD_H = 640f;

    // Dark shade on the left side, so the text is easy to read
    private static final float SHADE_W = 600f;
    private static final float SHADE_ALPHA = 0.75f;

    // Menu items
    private static final float ITEM_X = 96f;
    private static final float ITEM_W = 240f;
    private static final float ITEM_H = 40f;
    private static final int BUTTON_FONT_SIZE = 24;
    private static final Color ITEM_COLOR = new Color(0xA6A69EFF);
    private static final Color ITEM_HOVER_COLOR = new Color(0xF2CC7AFF);   // warm gold
    private static final float HOVER_SHIFT = 10f;
    // Vertical centre of each item, measured from the BOTTOM: NEW GAME, PUZZLE, SETTING, EXIT
    private static final float[] BUTTON_CENTER_Y = {460f, 418f, 376f, 312f};

    // Title
    private static final String TITLE_TEXT = "THON CHEY";
    private static final int TITLE_FONT_SIZE = 52;
    private static final float TITLE_LEFT_X = 48f;
    private static final float TITLE_CENTER_FROM_TOP = 80f;
    private static final Color TITLE_COLOR = new Color(0xE4E4DCFF);

    // Files (inside the "assets" folder)
    private static final String BACKGROUND_FILE = "menu/b0.png";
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
    private Texture backgroundTexture;
    private TextureRegion backgroundRegion;
    private Image paintingImage;
    private Image shadeImage;

    public MainMenuScreen(Main game) {
        this.game = game;
        this.stage = new Stage(new ExtendViewport(WORLD_W, WORLD_H), game.batch);

        buildBackground();
        buildTitle();
        buildButtons();

        // the whole menu fades in when it opens
        stage.getRoot().getColor().a = 0f;
        stage.addAction(Actions.fadeIn(0.8f));
    }

    private void buildBackground() {
        // 1) the painting fills the whole screen. Extra edges are cut off equally, so nothing is stretched.
        backgroundTexture = track(new Texture(Gdx.files.internal(BACKGROUND_FILE)));
        backgroundTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        backgroundRegion = new TextureRegion(backgroundTexture);
        paintingImage = new Image(backgroundRegion);
        // very slow zoom in and out, so the picture feels alive
        paintingImage.setOrigin(Align.center);
        paintingImage.addAction(Actions.forever(Actions.sequence(
                Actions.scaleTo(1.05f, 1.05f, 14f), Actions.scaleTo(1f, 1f, 14f))));
        stage.addActor(paintingImage);

        // 2) a soft shade that fades from dark (left) to clear (right)
        shadeImage = new Image(makeSideShade());
        stage.addActor(shadeImage);
        resizeBackground();
    }

    private void resizeBackground() {
        float worldWidth = stage.getViewport().getWorldWidth();
        float worldHeight = stage.getViewport().getWorldHeight();
        float textureAspect = backgroundTexture.getWidth() / (float) backgroundTexture.getHeight();
        float worldAspect = worldWidth / worldHeight;
        int regionWidth = backgroundTexture.getWidth();
        int regionHeight = backgroundTexture.getHeight();
        int regionX = 0;
        int regionY = 0;

        if (textureAspect > worldAspect) {
            regionWidth = Math.round(backgroundTexture.getHeight() * worldAspect);
            regionX = (backgroundTexture.getWidth() - regionWidth) / 2;
        } else {
            regionHeight = Math.round(backgroundTexture.getWidth() / worldAspect);
            regionY = (backgroundTexture.getHeight() - regionHeight) / 2;
        }

        backgroundRegion.setRegion(regionX, regionY, regionWidth, regionHeight);
        paintingImage.setBounds(0, 0, worldWidth, worldHeight);
        shadeImage.setBounds(0, 0, SHADE_W, worldHeight);
    }

    private void buildTitle() {
        titleFont = Fonts.load(TITLE_FONT_FILE, TITLE_FONT_SIZE);
        Label title = new Label(TITLE_TEXT, new Label.LabelStyle(titleFont, TITLE_COLOR));
        float w = 640f, h = 80f;
        title.setAlignment(Align.left);
        title.setBounds(TITLE_LEFT_X, WORLD_H - TITLE_CENTER_FROM_TOP - h / 2f, w, h);
        stage.addActor(title);

        // short gold line under the title
        Image line = new Image(makePixel());
        line.setColor(ITEM_HOVER_COLOR);
        line.setBounds(TITLE_LEFT_X + 2f, 516f, 64f, 2f);
        stage.addActor(line);
    }

    private void buildButtons() {
        buttonFont = Fonts.load(BUTTON_FONT_FILE, BUTTON_FONT_SIZE);

        // Plain text items with no box. The text turns white under the mouse.
        TextButton.TextButtonStyle style = new TextButton.TextButtonStyle();
        style.font = buttonFont;
        style.fontColor = ITEM_COLOR;
        style.overFontColor = ITEM_HOVER_COLOR;
        style.downFontColor = Color.GRAY;

        // NEW GAME: don't switch screens right here (we are in the middle of handling a click).
        // Just raise a flag; render() will do the switch safely on the next frame.
        addButton("NEW GAME", style, BUTTON_CENTER_Y[0], () -> startRequested = true);
        addButton("PUZZLE", style, BUTTON_CENTER_Y[1], () -> {
            optionToast.setText("Puzzle coming soon!");
            showOptionToast();
        });
        addButton("SETTING", style, BUTTON_CENTER_Y[2], () -> {
            optionToast.setText("Settings coming soon!");
            showOptionToast();
        });
        addButton("EXIT", style, BUTTON_CENTER_Y[3], () -> Gdx.app.exit());

        // A small message at the bottom left (used by PUZZLE and SETTING for now)
        optionToast = new Label("", new Label.LabelStyle(buttonFont, Color.WHITE));
        optionToast.setAlignment(Align.left);
        optionToast.setBounds(TITLE_LEFT_X, 24f, 400f, 36f);
        optionToast.getColor().a = 0f;     // invisible until needed
        stage.addActor(optionToast);
    }

    private void addButton(String text, TextButton.TextButtonStyle style, float centerY, Runnable onClick) {
        TextButton button = new TextButton(text, style);
        button.getLabel().setAlignment(Align.left);
        button.setSize(ITEM_W, ITEM_H);
        button.setPosition(ITEM_X, centerY - ITEM_H / 2f);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                onClick.run();
            }
        });
        stage.addActor(button);

        // small gold marker that appears beside the item under the mouse
        Image marker = new Image(makePixel());
        marker.setColor(ITEM_HOVER_COLOR);
        marker.setBounds(ITEM_X - 24f, centerY - 1f, 14f, 2f);
        marker.getColor().a = 0f;
        stage.addActor(marker);

        button.addListener(new InputListener() {
            @Override
            public void enter(InputEvent event, float x, float y, int pointer, Actor fromActor) {
                if (pointer != -1) return;      // -1 means the mouse is just moving over it
                marker.clearActions();
                marker.addAction(Actions.fadeIn(0.15f));
                button.getLabelCell().padLeft(HOVER_SHIFT);
                button.invalidate();
            }

            @Override
            public void exit(InputEvent event, float x, float y, int pointer, Actor toActor) {
                if (pointer != -1 || (toActor != null && toActor.isDescendantOf(button))) return;
                marker.clearActions();
                marker.addAction(Actions.fadeOut(0.2f));
                button.getLabelCell().padLeft(0f);
                button.invalidate();
            }
        });
    }

    private void showOptionToast() {
        optionToast.clearActions();
        optionToast.addAction(Actions.sequence(
                Actions.alpha(1f), Actions.delay(1.5f), Actions.fadeOut(0.5f)));
    }

    // ---------------------------------------------------------------- texture helpers

    /** A thin horizontal strip: black that fades to transparent from left to right. */
    private Texture makeSideShade() {
        int w = 256;
        Pixmap pm = new Pixmap(w, 1, Pixmap.Format.RGBA8888);
        pm.setBlending(Pixmap.Blending.None);
        for (int px = 0; px < w; px++) {
            float t = px / (float) (w - 1);
            pm.setColor(0f, 0f, 0f, SHADE_ALPHA * MathUtils.clamp(1f - t, 0f, 1f));
            pm.drawPixel(px, 0);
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
            new CutsceneScreen(() -> game.switchScreen(new MluSlaScreen(game)))
                .addSlide("cutscene/blackscreen.png",
                 "Once upon a time, there lived a couple. ...")
                .addSlide("cutscene/2.jpg", "One night the wife dreamt that she could pick the whole bunch of coconuts...")
                .addSlide("cutscene/1.jpg", "and saw a full moon.")
                .addSlide("cutscene/blackscreen.png",
                 "When she got up in the morning, she walked toward a fortune-teller's house, but he was not at home; so the woman told the fortune-teller's wife about her dream. ...")
                .addSlide("cutscene/3.jpg", "The fortune-teller’s wife thought that the woman would have a baby boy, and the child would become a dignitary...")
                .addSlide("cutscene/4.jpg", "Instead of telling the woman the truth, she told her that the baby boy would become a servant.")
                .addSlide("cutscene/blackscreen.png", "One day, while the official's wife was weaving in the house, a shuttle dropped on the ground, and she called to THUN CHEY,")
                .addSlide("cutscene/kid.jpg", "'HEY! Pick the shuttle for me.'")
                .addSlide("cutscene/kidchey.jpg", "'If I pick it for you, what will you give me?'")
                .addSlide("cutscene/dem.jpg", "'I will give you pounded rice,'")
                .addSlide("cutscene/demo.jpg", "THUN CHEY picked the shuttle for her, and he waited for pounded rice from the official's wife")
                .addSlide("cutscene/rice.jpg", "The official poured pounded rice into a flatten basket, spreading it as big as can be seen")
                .addSlide("cutscene/blackscreen.png", "When Thon Chey poured the pounded rice into his bag, he was upset that it was not in fact, a pound of rice. 'I am tricked by the official. I will outwit him to my heart's content.' Chey said to himself.")
        );
        return;
    }
        ScreenUtils.clear(0f, 0f, 0f, 1f);
        stage.act(Math.min(delta, 1 / 30f));
        stage.draw();
        game.batch.setColor(Color.WHITE);   // the batch is shared, so don't leave it see-through
    }

    @Override
    public void resize(int width, int height) {
        stage.getViewport().update(width, height, true);
        resizeBackground();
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