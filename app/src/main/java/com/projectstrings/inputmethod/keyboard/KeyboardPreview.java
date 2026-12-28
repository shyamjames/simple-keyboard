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

package com.projectstrings.inputmethod.keyboard;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.ContextThemeWrapper;
import android.view.View;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.keyboard.internal.GlassSkin;
import com.projectstrings.inputmethod.keyboard.internal.KeyDrawParams;
import com.projectstrings.inputmethod.latin.Subtype;
import com.projectstrings.inputmethod.latin.common.Constants;

/**
 * Draws a picture of the keyboard for the settings, with the same code as the keyboard itself.
 * Nothing here touches the caches or the state of the keyboard that is in use.
 */
public final class KeyboardPreview {
    private KeyboardPreview() {
        // This utility class is not publicly instantiable.
    }

    /** What the picture shows. */
    public static final class Params implements Cloneable {
        public int mThemeId;
        /** Background color, only used by the themes that support it. */
        public int mColor;
        /** See GlassBackdrop, only used by the glass themes. */
        public String mGlassBackground;
        public Subtype mSubtype;
        /** Text on the spacebar if there is more than one language, or null. */
        public String mLanguageName;
        public int mWidth;
        public int mHeight;
        public int mBottomOffset;
        public boolean mShowNumberRow;
        public boolean mShowSpecialChars;
        public boolean mShowLanguageSwitchKey;

        public Params copy() {
            try {
                return (Params) clone();
            } catch (final CloneNotSupportedException e) {
                throw new AssertionError(e);
            }
        }
    }

    /**
     * Draws the keyboard. Can be called from any thread.
     * @param context a context without a theme of its own.
     */
    public static Bitmap draw(final Context context, final Params params, final int outputWidth) {
        final KeyboardTheme theme = KeyboardTheme.searchKeyboardThemeById(params.mThemeId);
        final Context themeContext = new ContextThemeWrapper(context, theme.mStyleId);
        final Keyboard keyboard = new KeyboardLayoutSet.Builder(themeContext, null)
                .setKeyboardTheme(theme.mThemeId)
                .setKeyboardGeometry(params.mWidth, params.mHeight, params.mBottomOffset)
                .setSubtype(params.mSubtype)
                .setLanguageSwitchKeyEnabled(params.mShowLanguageSwitchKey)
                .setShowSpecialChars(params.mShowSpecialChars)
                .setShowNumberRow(params.mShowNumberRow)
                .build()
                .createUncachedKeyboard(KeyboardId.ELEMENT_ALPHABET);
        final PreviewView view = new PreviewView(themeContext, theme, params);
        view.setKeyboard(keyboard);
        view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());

        final Bitmap full = Bitmap.createBitmap(
                view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(full));
        view.deallocateMemory();
        final int outputHeight = Math.max(1,
                Math.round((float) outputWidth * full.getHeight() / full.getWidth()));
        // Mipmaps keep the thin lines and letters smooth when the picture gets much smaller.
        full.setHasMipMap(true);
        final Bitmap scaled = Bitmap.createScaledBitmap(full, outputWidth, outputHeight, true);
        if (scaled != full) {
            full.recycle();
        }
        return scaled;
    }

    private static final class PreviewView extends KeyboardView {
        private final KeyboardTheme mPreviewTheme;
        private final Params mParams;
        private final String mSpacebarText;
        private final int mSpacebarTextColor;
        private final int mSpacebarTextAlpha;
        private final float mSpacebarTextRatio;

        PreviewView(final Context context, final KeyboardTheme theme, final Params params) {
            super(context, null, R.attr.mainKeyboardViewStyle);
            mPreviewTheme = theme;
            mParams = params;
            final TypedArray a = context.obtainStyledAttributes(null, R.styleable.MainKeyboardView,
                    R.attr.mainKeyboardViewStyle, R.style.MainKeyboardView);
            mSpacebarText = params.mLanguageName != null ? params.mLanguageName
                    : a.getString(R.styleable.MainKeyboardView_spacebarLabel);
            mSpacebarTextColor = a.getColor(
                    R.styleable.MainKeyboardView_languageOnSpacebarTextColor, 0);
            mSpacebarTextAlpha = a.getInt(
                    R.styleable.MainKeyboardView_languageOnSpacebarFinalAlpha,
                    Constants.Color.ALPHA_OPAQUE);
            mSpacebarTextRatio = a.getFraction(
                    R.styleable.MainKeyboardView_languageOnSpacebarTextRatio, 1, 1, 1.0f);
            a.recycle();
        }

        @Override
        public void setKeyboard(final Keyboard keyboard) {
            super.setKeyboard(keyboard);
            // The regular view uses the theme and the color that are in use.
            mTheme = mPreviewTheme;
            mCustomColor = mParams.mColor;
            if (mSkin instanceof GlassSkin) {
                ((GlassSkin) mSkin).setBackground(mParams.mGlassBackground);
            }
        }

        @Override
        protected void onDrawKeyTopVisuals(final Key key, final Canvas canvas, final Paint paint,
                final KeyDrawParams params) {
            super.onDrawKeyTopVisuals(key, canvas, paint, params);
            if (key.getCode() != Constants.CODE_SPACE || mSpacebarText == null) {
                return;
            }
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(getSpacebarTypeface());
            paint.setTextSize(getKeyboard().mMostCommonKeyHeight * mSpacebarTextRatio);
            paint.setColor(mSpacebarTextColor);
            paint.setAlpha(mSpacebarTextAlpha);
            final float baseline = (key.getHeight() - paint.ascent() - paint.descent()) / 2;
            canvas.drawText(mSpacebarText, key.getWidth() / 2f, baseline, paint);
        }
    }
}
