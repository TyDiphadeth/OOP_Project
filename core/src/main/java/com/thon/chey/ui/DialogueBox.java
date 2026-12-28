package com.thon.chey.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;

/** Reusable bottom-of-screen dialogue box that any map screen can trigger. */
public class DialogueBox implements Disposable {

    private final BitmapFont font;
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final Matrix4 uiProjection = new Matrix4();

    private String[] lines;
    private int index;
    private boolean active;

    public DialogueBox() {
        this.font = Fonts.load("fonts/button.ttf", 22, Color.WHITE, 1.5f, Color.BLACK);
    }

    public void start(String... dialogueLines) {
        if (dialogueLines == null || dialogueLines.length == 0) {
            active = false;
            lines = null;
            index = 0;
            return;
        }
        this.lines = dialogueLines;
        this.index = 0;
        this.active = true;
    }

    public boolean isActive() {
        return active;
    }

    /**
     * Advances the dialogue on ENTER, SPACE, or left click.
     *
     * @return true if this dialogue box consumed an advance input on the current frame.
     */
    public boolean handleInput() {
        if (!active) return false;
        if (Gdx.input.isKeyJustPressed(Input.Keys.ENTER)
                || Gdx.input.isKeyJustPressed(Input.Keys.SPACE)
                || Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            index++;
            if (index >= lines.length) {
                active = false;
            }
            return true;
        }
        return false;
    }

    public void draw(Batch batch) {
        if (!active) return;

        float screenWidth = Gdx.graphics.getWidth();
        float screenHeight = Gdx.graphics.getHeight();
        float margin = Math.max(20f, screenWidth * 0.03f);
        float boxHeight = screenHeight * 0.20f;
        float boxY = margin;

        uiProjection.setToOrtho2D(0f, 0f, screenWidth, screenHeight);
        shapes.setProjectionMatrix(uiProjection);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0f, 0f, 0f, 0.82f);
        shapes.rect(margin, boxY, screenWidth - margin * 2f, boxHeight);
        shapes.end();
        shapes.begin(ShapeRenderer.ShapeType.Line);
        shapes.setColor(0.9f, 0.78f, 0.47f, 1f);
        shapes.rect(margin, boxY, screenWidth - margin * 2f, boxHeight);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.setProjectionMatrix(uiProjection);
        batch.begin();
        font.draw(batch, lines[index],
                margin + 18f, boxY + boxHeight - 18f,
                screenWidth - margin * 2f - 36f, Align.left, true);
        font.draw(batch, "Click or press ENTER to continue",
                margin + 18f, boxY + 22f);
        batch.end();
    }

    @Override
    public void dispose() {
        font.dispose();
        shapes.dispose();
    }
}
