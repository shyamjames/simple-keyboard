/*
 * Copyright (C) 2026 Shyam James
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.projectstrings.inputmethod.keyboard.internal;

import android.graphics.Canvas;

import com.projectstrings.inputmethod.keyboard.Key;
import com.projectstrings.inputmethod.keyboard.Keyboard;

/** Draws the background and the keys of a keyboard, instead of the drawables of the theme. */
public abstract class KeyboardSkin {
    public abstract void setKeyboard(Keyboard keyboard);

    /** Sets the padding of the view, which the background has to cover as well. */
    public void setPadding(final int left, final int top, final int right, final int bottom) {}

    /** Makes the press of a key visible, even if it is very short. */
    public abstract void onKeyPressed(Key key);

    /** Advances the animations. Has to be called once at the start of each frame. */
    public abstract void beginFrame();

    /** @return true if another frame is needed to complete the animations. */
    public abstract boolean isAnimating();

    /** Draws everything that is behind the keys. */
    public abstract void drawBackground(Canvas canvas);

    /** Draws a key without its label. The canvas has to be at the top left corner of the key. */
    public abstract void drawKeyCap(Key key, Canvas canvas);

    /** @return how many pixels the label is currently pushed down. */
    public float getKeyOffset(final Key key) {
        return 0.0f;
    }

    /** @return the current size of the label in proportion to the regular one. */
    public float getKeyScale(final Key key) {
        return 1.0f;
    }

    /** @return the label to draw on the key. */
    public String getLabel(final Key key, final String label) {
        return label;
    }

    /** Frees the cached bitmaps. They are generated again when needed. */
    public abstract void deallocateMemory();
}
