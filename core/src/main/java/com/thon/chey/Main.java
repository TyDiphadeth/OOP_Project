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
    }

    @Override
    public void dispose() {
        Screen current = getScreen();
        super.dispose();
        if (current != null) current.dispose();
        batch.dispose();
    }
}
