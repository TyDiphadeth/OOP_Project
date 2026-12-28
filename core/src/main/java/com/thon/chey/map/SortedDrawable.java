package com.thon.chey.map;

import com.badlogic.gdx.graphics.g2d.Batch;

/**
 * Anything that can stand "in" the world: the player, trees...
 * The map draws them from the top of the screen to the bottom (sorted by getSortY),
 * so the player walks IN FRONT of a tree when he is below it, and BEHIND it when he is above it.
 */
public interface SortedDrawable {
    /** The y position of the object's feet/base. A smaller y means "closer to the camera". */
    float getSortY();

    void draw(Batch batch);
}
