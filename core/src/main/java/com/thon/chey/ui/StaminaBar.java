package com.thon.chey.ui;

import com.badlogic.gdx.Gdx;
import com.thon.chey.entity.Player;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;

/** Reusable top-left stamina bar HUD for any map screen that enables sprinting. */
public class StaminaBar implements Disposable {

    private final BitmapFont labelFont;
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final Matrix4 uiProjection = new Matrix4();

    public StaminaBar(BitmapFont labelFont) {
        this.labelFont = labelFont;
    }

    public void draw(Batch batch, Player player) {
        float screenWidth = Gdx.graphics.getWidth();
        float screenHeight = Gdx.graphics.getHeight();
        float x = 24f;
        float y = screenHeight - 40f;
        float width = Math.max(1f, Math.min(220f, screenWidth - x * 2f));
        float height = 14f;
        float staminaRatio = player.getStamina() / player.getMaxStamina();

        uiProjection.setToOrtho2D(0f, 0f, screenWidth, screenHeight);
        shapes.setProjectionMatrix(uiProjection);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0f, 0f, 0f, 0.75f);
        shapes.rect(x, y, width, height);
        if (staminaRatio < 0.25f) {
            shapes.setColor(0.9f, 0.2f, 0.15f, 1f);
        } else if (staminaRatio < 0.55f) {
            shapes.setColor(0.95f, 0.7f, 0.15f, 1f);
        } else {
            shapes.setColor(0.25f, 0.8f, 0.3f, 1f);
        }
        shapes.rect(x, y, width * staminaRatio, height);
        shapes.end();
        shapes.begin(ShapeRenderer.ShapeType.Line);
        shapes.setColor(Color.WHITE);
        shapes.rect(x, y, width, height);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.setProjectionMatrix(uiProjection);
        batch.begin();
        labelFont.draw(batch, "Stamina", x, y + height + 17f);
        batch.end();
    }

    @Override
    public void dispose() {
        shapes.dispose();
    }
}
