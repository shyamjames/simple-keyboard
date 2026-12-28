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

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.util.LruCache;
import android.util.SparseArray;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.keyboard.Key;
import com.projectstrings.inputmethod.keyboard.Keyboard;
import com.projectstrings.inputmethod.keyboard.KeyboardId;
import com.projectstrings.inputmethod.latin.common.Constants;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;

/**
 * Draws the keyboard as a mechanical typewriter: round metal-rimmed key caps on levers, in front
 * of a row of typebars. Everything is generated from the key geometry, so that it fits any layout,
 * keyboard height and screen density.
 */
public final class TypewriterSkin extends KeyboardSkin {
    private static final int TYPEBAR_COUNT = 17;
    private static final float TYPEBARS_LEFT = 0.20f;
    private static final float TYPEBARS_RIGHT = 0.79f;

    private static final float PRESS_DURATION_MS = 50.0f;
    private static final float RELEASE_DURATION_MS = 110.0f;
    /** How far a key sinks, in proportion to the cap size. */
    private static final float KEY_TRAVEL = 0.13f;
    /** Room around a cap bitmap for its shadow, in proportion to the cap size. */
    private static final float CAP_MARGIN = 0.4f;

    // Insets of the key cap rings from the outer edge to the face, in proportion to the cap size.
    private static final float[] RING_INSETS = { 0.0f, 0.014f, 0.048f, 0.078f, 0.108f };

    private static final class Palette {
        int mPlate;
        // Top and bottom color of each ring in RING_INSETS.
        int[][] mRings;
        int[][] mRingsPressed;
        int[] mDeleteFace;
        int[] mDeleteFacePressed;
        int[] mBar;
        int mBarHighlight;
        int[] mLever;
        int mSlot;
        int mCapShadow;
        /** Shadow of all the keys on the plate. */
        int mKeysShadow;
        /** Inside of the machine, behind the typebars. */
        int mInside;
        int mBarShadow;
        int mLeverShadow;
        int mPartShadow;
    }

    /** Light enamel with white keys. */
    private static final Palette LIGHT = new Palette();
    /** Black enamel with black glass keys and ivory letters, in the same nickel rims. */
    private static final Palette DARK = new Palette();
    static {
        LIGHT.mPlate = 0xFFD8D9E2;
        LIGHT.mRings = new int[][] {
            { 0xFF6E7476, 0xFF4C5153 },
            { 0xFFC3C9CC, 0xFF8D9396 },
            { 0xFF555B5D, 0xFF747A7D },
            { 0xFFA9AFB4, 0xFFF1F4F8 },
            { 0xFFD5D9E0, 0xFFDEE0E9 },
        };
        LIGHT.mRingsPressed = new int[][] {
            { 0xFF3A3C41, 0xFF2E3034 },
            { 0xFF74767D, 0xFF53555C },
            { 0xFF3B3D42, 0xFF4B4D54 },
            { 0xFF83858D, 0xFFBFC0C9 },
            { 0xFFABACB5, 0xFFB6B7C0 },
        };
        LIGHT.mDeleteFace = new int[] { 0xFFC92A32, 0xFFD5353C };
        LIGHT.mDeleteFacePressed = new int[] { 0xFF93191F, 0xFFA3222A };
        LIGHT.mBar = new int[] { 0xFF4A5052, 0xFF9AA0A2, 0xFF767C7E, 0xFF2F3435 };
        LIGHT.mBarHighlight = 0xFFB9BFC1;
        LIGHT.mLever = new int[] { 0xFF262A2B, 0xFF62686A, 0xFF1E2223 };
        LIGHT.mSlot = 0xFF0B1011;
        LIGHT.mCapShadow = 0x8C24292B;
        LIGHT.mKeysShadow = 0xB3858B8D;
        LIGHT.mInside = 0xCC565B5C;
        LIGHT.mBarShadow = 0x993C4243;
        LIGHT.mLeverShadow = 0x80343A3B;
        LIGHT.mPartShadow = 0x66343A3B;

        DARK.mPlate = 0xFF232528;
        DARK.mRings = new int[][] {
            { 0xFF5A6062, 0xFF24282A },
            { 0xFFCDD3D6, 0xFF7C8285 },
            { 0xFF3E4345, 0xFF6A7073 },
            { 0xFF0B0C0D, 0xFF4A4E53 },
            { 0xFF1B1D20, 0xFF2B2E32 },
        };
        DARK.mRingsPressed = new int[][] {
            { 0xFF25282A, 0xFF111314 },
            { 0xFF7B8184, 0xFF43484A },
            { 0xFF232628, 0xFF35393B },
            { 0xFF050506, 0xFF26292C },
            { 0xFF0C0D0F, 0xFF151719 },
        };
        DARK.mDeleteFace = new int[] { 0xFFA31F27, 0xFFBC2C34 };
        DARK.mDeleteFacePressed = new int[] { 0xFF640F14, 0xFF77161C };
        DARK.mBar = new int[] { 0xFF2C3032, 0xFF8D9396, 0xFF5D6366, 0xFF17191B };
        DARK.mBarHighlight = 0xFFC4CACC;
        DARK.mLever = new int[] { 0xFF1A1D1E, 0xFF5E6467, 0xFF101213 };
        DARK.mSlot = 0xFF000000;
        DARK.mCapShadow = 0xB3000000;
        DARK.mKeysShadow = 0x99080909;
        DARK.mInside = 0xB3050606;
        DARK.mBarShadow = 0xB3000000;
        DARK.mLeverShadow = 0x99000000;
        DARK.mPartShadow = 0x99000000;
    }

    /** Press animation state of the key at one position. */
    private static final class Motion {
        float mDepth;
        /** Set until the key reached the bottom, so that even the quickest tap is visible. */
        boolean mStriking;
    }

    private final Palette mPalette;
    private final Drawable mSoundOnIcon;
    private final Drawable mSoundOffIcon;
    private final SparseArray<Motion> mMotions = new SparseArray<>();
    private final LruCache<Integer, Bitmap> mCaps = new LruCache<>(32);
    /** Alphabet and symbols keyboards usually have different geometries. */
    private final LruCache<Integer, Bitmap> mPlates = new LruCache<>(2);
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint mBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLeverPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final HashMap<String, String> mCapitalLabels = new HashMap<>();
    private final float[] mBarDepths = new float[TYPEBAR_COUNT];

    private Keyboard mKeyboard;
    private long mLastFrameTime;
    private boolean mAnimating;

    // Geometry of the current keyboard.
    private float mCapSize;
    private float mPitch;
    private int mFirstRowY;
    private int mLastRowY;
    private int mLastRowBottom;
    private float mBarWidth;
    private float mBarTop;
    private float mLeverWidth;

    // Button to mute the typewriter, in the free space on the right of the typebars.
    private final RectF mSoundButton = new RectF();
    private final RectF mSoundButtonTouchArea = new RectF();
    private final Motion mSoundButtonMotion = new Motion();
    private boolean mIsSoundOn = true;
    private boolean mIsSoundButtonPressed;

    public TypewriterSkin(final Context context, final boolean isDark) {
        mPalette = isDark ? DARK : LIGHT;
        mSoundOnIcon = context.getDrawable(R.drawable.sym_typewriter_sound_on);
        mSoundOffIcon = context.getDrawable(R.drawable.sym_typewriter_sound_off);
    }

    public void setSoundButtonState(final boolean isSoundOn, final boolean isPressed) {
        mIsSoundOn = isSoundOn;
        mIsSoundButtonPressed = isPressed;
    }

    public boolean isInSoundButton(final float x, final float y) {
        return mSoundButtonTouchArea.contains(x, y);
    }

    @Override
    public void setKeyboard(final Keyboard keyboard) {
        mKeyboard = keyboard;
        mCapitalLabels.clear();
        mFirstRowY = Integer.MAX_VALUE;
        mLastRowY = 0;
        mLastRowBottom = 0;
        for (final Key key : keyboard.getSortedKeys()) {
            if (key.isSpacer()) {
                continue;
            }
            mFirstRowY = Math.min(mFirstRowY, key.getY());
            mLastRowY = Math.max(mLastRowY, key.getY());
            mLastRowBottom = Math.max(mLastRowBottom, key.getY() + key.getHeight());
        }
        if (mLastRowBottom == 0) {
            mFirstRowY = 0;
        }
        mCapSize = Math.max(1, Math.min(keyboard.mMostCommonKeyWidth,
                keyboard.mMostCommonKeyHeight));
        mPitch = mCapSize * 1.15f;
        mBarWidth = Math.max(2.0f, mPitch * 0.105f);
        mBarTop = mFirstRowY * 0.14f;
        mLeverWidth = Math.max(2.0f, mPitch * 0.10f);
        final float buttonSize = Math.min(mFirstRowY * 0.68f, mCapSize * 0.8f);
        final float buttonX = (getBarX(TYPEBAR_COUNT - 1) + keyboard.mOccupiedWidth) * 0.5f;
        final float buttonY = mFirstRowY * 0.44f;
        mSoundButton.set(buttonX - buttonSize * 0.5f, buttonY - buttonSize * 0.5f,
                buttonX + buttonSize * 0.5f, buttonY + buttonSize * 0.5f);
        mSoundButtonTouchArea.set(buttonX - mCapSize * 0.65f, 0,
                buttonX + mCapSize * 0.65f, mFirstRowY * 0.9f);
        mBarPaint.setShader(new LinearGradient(0, 0, mBarWidth, 0,
                mPalette.mBar,
                new float[] { 0.0f, 0.3f, 0.6f, 1.0f }, Shader.TileMode.CLAMP));
        mLeverPaint.setShader(new LinearGradient(0, 0, mLeverWidth, 0,
                mPalette.mLever,
                null, Shader.TileMode.CLAMP));
    }

    @Override
    public void onKeyPressed(final Key key) {
        getMotion(key, true /* create */).mStriking = true;
    }

    /** Frees the cached bitmaps. They are generated again when needed. */
    @Override
    public void deallocateMemory() {
        mCaps.evictAll();
        mPlates.evictAll();
    }

    // Keys are identified by position, because a key is a different object after each shift change.
    private Motion getMotion(final Key key, final boolean create) {
        final int position = (key.getY() << 16) | (key.getX() & 0xFFFF);
        Motion motion = mMotions.get(position);
        if (motion == null && create) {
            motion = new Motion();
            mMotions.put(position, motion);
        }
        return motion;
    }

    private boolean isHeldDown(final Key key) {
        return key.isPressed() || (key.getCode() == Constants.CODE_SHIFT
                && mKeyboard.mId.mElementId == KeyboardId.ELEMENT_ALPHABET_SHIFT_LOCKED);
    }

    private static boolean areAnimationsEnabled() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
    }

    /** Advances the key movements. Has to be called once at the start of each frame. */
    @Override
    public void beginFrame() {
        final long now = SystemClock.uptimeMillis();
        // After an idle time, start with the length of a regular frame.
        final float elapsed = mAnimating ? Math.min(now - mLastFrameTime, 34) : 16.0f;
        mLastFrameTime = now;
        mAnimating = false;
        final boolean animate = areAnimationsEnabled();
        for (final Key key : mKeyboard.getSortedKeys()) {
            final boolean heldDown = isHeldDown(key);
            final Motion motion = getMotion(key, heldDown);
            if (motion != null) {
                move(motion, heldDown, elapsed, animate);
            }
        }
        // The button stays down while the typewriter is muted.
        move(mSoundButtonMotion, mIsSoundButtonPressed || !mIsSoundOn, elapsed, animate);
    }

    private void move(final Motion motion, final boolean heldDown, final float elapsed,
            final boolean animate) {
        if (!animate) {
            motion.mStriking = false;
            motion.mDepth = heldDown ? 1.0f : 0.0f;
            return;
        }
        if (heldDown || motion.mStriking) {
            motion.mDepth = Math.min(1.0f, motion.mDepth + elapsed / PRESS_DURATION_MS);
            if (motion.mDepth == 1.0f) {
                motion.mStriking = false;
            }
        } else {
            motion.mDepth = Math.max(0.0f, motion.mDepth - elapsed / RELEASE_DURATION_MS);
        }
        mAnimating |= motion.mStriking || motion.mDepth != (heldDown ? 1.0f : 0.0f);
    }

    /** Returns true if another frame is needed to complete the key movements. */
    @Override
    public boolean isAnimating() {
        return mAnimating;
    }

    private float getDepth(final Key key) {
        final Motion motion = getMotion(key, false /* create */);
        return motion == null ? 0.0f : motion.mDepth;
    }

    /** Returns how many pixels the key is currently pushed down. */
    @Override
    public float getKeyOffset(final Key key) {
        return getDepth(key) * mCapSize * KEY_TRAVEL;
    }

    /** Typewriters only have capital letters on their keys. */
    @Override
    public String getLabel(final Key key, final String label) {
        if (label == null || !mKeyboard.mId.isAlphabetKeyboard()
                || label.codePointCount(0, label.length()) != 1) {
            return label;
        }
        String capitalLabel = mCapitalLabels.get(label);
        if (capitalLabel == null) {
            final Locale locale = mKeyboard.mId.getLocale();
            final String upperCase = label.toUpperCase(locale);
            // Some letters have no single capital letter, for example the German sharp s.
            capitalLabel = upperCase.codePointCount(0, upperCase.length()) == 1
                    ? upperCase : label;
            mCapitalLabels.put(label, capitalLabel);
        }
        return capitalLabel;
    }

    private float getBarX(final int index) {
        final float left = mKeyboard.mOccupiedWidth * TYPEBARS_LEFT;
        final float right = mKeyboard.mOccupiedWidth * TYPEBARS_RIGHT;
        return left + (right - left) * index / (TYPEBAR_COUNT - 1);
    }

    /** Draws everything that is behind the key caps. */
    @Override
    public void drawBackground(final Canvas canvas) {
        if (mLastRowBottom == 0) {
            return;
        }
        canvas.drawBitmap(getPlate(), 0, 0, null);

        // Each key pulls the typebar that is the closest to it.
        Arrays.fill(mBarDepths, 0.0f);
        for (final Key key : mKeyboard.getSortedKeys()) {
            final float depth = getDepth(key);
            if (depth == 0.0f || key.getY() == mLastRowY) {
                continue;
            }
            final float position = (key.getX() + key.getWidth() * 0.5f)
                    / mKeyboard.mOccupiedWidth;
            final int bar = Math.max(0, Math.min(TYPEBAR_COUNT - 1,
                    Math.round(position * (TYPEBAR_COUNT - 1))));
            mBarDepths[bar] = Math.max(mBarDepths[bar], depth);
        }
        final float bottom = (mLastRowY + mLastRowBottom) * 0.5f;
        for (int i = 0; i < TYPEBAR_COUNT; i++) {
            final float x = getBarX(i) - mBarWidth * 0.5f;
            final float top = mBarTop + mBarWidth * 0.5f + mBarDepths[i] * mPitch * 0.16f;
            canvas.translate(x, top);
            mRect.set(0, 0, mBarWidth, bottom - top);
            canvas.drawRoundRect(mRect, mBarWidth * 0.5f, mBarWidth * 0.5f, mBarPaint);
            // The hook at the top catches the light.
            mPaint.setColor(mPalette.mBarHighlight);
            mRect.set(mBarWidth * 0.2f, mBarWidth * 0.25f, mBarWidth * 0.62f, mBarWidth * 2.6f);
            canvas.drawRoundRect(mRect, mBarWidth * 0.2f, mBarWidth * 0.2f, mPaint);
            canvas.translate(-x, -top);
        }

        for (final Key key : mKeyboard.getSortedKeys()) {
            if (key.isSpacer() || key.getY() == mLastRowY) {
                continue;
            }
            final float x = key.getX() + (key.getWidth() - mLeverWidth) * 0.5f;
            final float y = key.getY() + key.getHeight() * 0.5f;
            canvas.translate(x, y);
            mRect.set(0, 0, mLeverWidth, bottom - y);
            canvas.drawRoundRect(mRect, mLeverWidth * 0.5f, mLeverWidth * 0.5f, mLeverPaint);
            canvas.translate(-x, -y);
        }
        mPaint.setColor(0xFF000000);
        drawSoundButton(canvas);
    }

    /** Draws a key cap. The canvas has to be at the top left corner of the key. */
    @Override
    public void drawKeyCap(final Key key, final Canvas canvas) {
        final float depth = getDepth(key);
        final int height = Math.round(Math.min(mCapSize, key.getHeight()));
        final boolean isRound = key.getWidth() <= height * 1.2f
                || (key.getWidth() <= mKeyboard.mMostCommonKeyWidth + 2
                        && key.getWidth() <= height * 1.6f);
        final int width = isRound ? Math.min(height, key.getWidth()) : key.getWidth();
        final boolean isDelete = key.getCode() == Constants.CODE_DELETE;
        drawCap(canvas, (key.getWidth() - width) * 0.5f,
                (key.getHeight() - height) * 0.5f + getKeyOffset(key),
                width, height, isDelete, depth);
    }

    private void drawSoundButton(final Canvas canvas) {
        final int size = Math.round(mSoundButton.height());
        if (size <= 0) {
            return;
        }
        final float depth = mSoundButtonMotion.mDepth;
        final float x = mSoundButton.left;
        final float y = mSoundButton.top + depth * size * KEY_TRAVEL * 0.6f;
        drawCap(canvas, x, y, size, size, false /* isDelete */, depth);
        final Drawable icon = mIsSoundOn ? mSoundOnIcon : mSoundOffIcon;
        final int iconSize = Math.round(size * 0.54f);
        final float inset = (size - iconSize) * 0.5f;
        icon.setBounds(0, 0, iconSize, iconSize);
        canvas.translate(x + inset, y + inset);
        icon.draw(canvas);
        canvas.translate(-x - inset, -y - inset);
    }

    private void drawCap(final Canvas canvas, final float left, final float top, final int width,
            final int height, final boolean isDelete, final float depth) {
        final float margin = getCapMargin(height);
        final float x = left - margin;
        final float y = top - margin;
        mPaint.setAlpha(Constants.Color.ALPHA_OPAQUE);
        if (depth < 1.0f) {
            canvas.drawBitmap(getCap(width, height, isDelete, false), x, y, mPaint);
        }
        if (depth > 0.0f) {
            mPaint.setAlpha(Math.round(Constants.Color.ALPHA_OPAQUE * depth));
            canvas.drawBitmap(getCap(width, height, isDelete, true), x, y, mPaint);
            mPaint.setAlpha(Constants.Color.ALPHA_OPAQUE);
        }
    }

    private static float getCapMargin(final int height) {
        return (float)Math.ceil(height * CAP_MARGIN);
    }

    private Bitmap getCap(final int width, final int height, final boolean isDelete,
            final boolean pressed) {
        final int cacheKey = (width << 16) | (height << 2) | (isDelete ? 2 : 0) | (pressed ? 1 : 0);
        final Bitmap cached = mCaps.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        final float margin = getCapMargin(height);
        final Bitmap bitmap = Bitmap.createBitmap(Math.max(1, Math.round(width + margin * 2)),
                Math.max(1, Math.round(height + margin * 2)), Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF cap = new RectF(margin, margin, margin + width, margin + height);

        // The light comes from the top left. The shadow gets tighter when the key goes down.
        final float lift = pressed ? 0.4f : 1.0f;
        final RectF shadow = new RectF(cap);
        shadow.offset(height * 0.05f * lift, height * 0.12f * lift);
        paint.setColor(mPalette.mCapShadow);
        paint.setMaskFilter(new BlurMaskFilter(Math.max(1.0f, height * 0.11f * lift),
                BlurMaskFilter.Blur.NORMAL));
        canvas.drawRoundRect(shadow, height * 0.5f, height * 0.5f, paint);
        paint.setMaskFilter(null);

        final int[][] rings = pressed ? mPalette.mRingsPressed : mPalette.mRings;
        for (int i = 0; i < rings.length; i++) {
            final boolean isFace = i == rings.length - 1;
            final int[] colors = (isFace && isDelete)
                    ? (pressed ? mPalette.mDeleteFacePressed : mPalette.mDeleteFace) : rings[i];
            final float inset = height * RING_INSETS[i];
            final RectF ring = new RectF(cap);
            ring.inset(inset, inset);
            paint.setColor(0xFF000000);
            paint.setShader(new LinearGradient(ring.left, ring.top,
                    ring.left + height * 0.35f, ring.bottom,
                    colors[0], colors[1], Shader.TileMode.CLAMP));
            canvas.drawRoundRect(ring, ring.height() * 0.5f, ring.height() * 0.5f, paint);
        }
        paint.setShader(null);
        mCaps.put(cacheKey, bitmap);
        return bitmap;
    }

    private Bitmap getPlate() {
        int geometry = mKeyboard.mOccupiedWidth * 31 + mKeyboard.mOccupiedHeight;
        Key space = null;
        for (final Key key : mKeyboard.getSortedKeys()) {
            if (key.isSpacer()) {
                continue;
            }
            geometry = ((geometry * 31 + key.getX()) * 31 + key.getY()) * 31 + key.getWidth();
            if (key.getCode() == Constants.CODE_SPACE) {
                space = key;
            }
        }
        final Bitmap cached = mPlates.get(geometry);
        if (cached != null) {
            return cached;
        }
        final Bitmap plate = createPlate(space);
        mPlates.put(geometry, plate);
        return plate;
    }

    private Bitmap createPlate(final Key space) {
        final int width = mKeyboard.mOccupiedWidth;
        final Bitmap bitmap = Bitmap.createBitmap(
                width, mKeyboard.mOccupiedHeight, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(mPalette.mPlate);
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float bottom = (mLastRowY + mLastRowBottom) * 0.5f;
        final float barsLeft = getBarX(0);
        final float barsRight = getBarX(TYPEBAR_COUNT - 1);

        // Shadow of all the keys, and the darker inside of the machine behind the typebars.
        drawShadow(canvas, paint, mPalette.mKeysShadow, mPitch * 0.3f,
                mPitch * 0.35f, mFirstRowY + mPitch * 0.55f,
                width - mPitch * 0.25f, mLastRowBottom + mPitch * 0.1f);
        drawShadow(canvas, paint, mPalette.mInside, mPitch * 0.22f,
                barsLeft, mBarTop + mPitch * 0.75f, barsRight + mPitch * 0.15f, bottom);

        for (int i = 0; i < TYPEBAR_COUNT; i++) {
            final float x = getBarX(i);
            drawShadow(canvas, paint, mPalette.mBarShadow, mBarWidth * 0.7f,
                    x + mBarWidth * 0.3f, mBarTop + mPitch * 0.3f, x + mBarWidth * 1.3f, bottom);
            // Slot that the typebar goes through.
            paint.setColor(mPalette.mSlot);
            mRect.set(x - mBarWidth * 0.55f, mBarTop, x + mBarWidth * 1.15f,
                    mBarTop + mPitch * 0.5f);
            canvas.drawRoundRect(mRect, mBarWidth * 0.8f, mBarWidth * 0.8f, paint);
        }

        for (final Key key : mKeyboard.getSortedKeys()) {
            if (key.isSpacer() || key.getY() == mLastRowY) {
                continue;
            }
            final float x = key.getX() + key.getWidth() * 0.5f;
            drawShadow(canvas, paint, mPalette.mLeverShadow, mLeverWidth * 0.8f, x,
                    key.getY() + key.getHeight() * 0.5f, x + mLeverWidth * 1.4f, bottom);
        }

        drawSideRail(canvas, paint, mPitch * 0.36f, bottom);
        drawSideRail(canvas, paint, width - mPitch * 0.36f, bottom);
        if (space != null) {
            drawSpacebarBracket(canvas, paint, space.getX() + space.getWidth() * 0.18f);
            drawSpacebarBracket(canvas, paint, space.getX() + space.getWidth() * 0.80f);
        }
        return bitmap;
    }

    private void drawShadow(final Canvas canvas, final Paint paint, final int color,
            final float blur, final float left, final float top, final float right,
            final float bottom) {
        paint.setColor(color);
        paint.setMaskFilter(new BlurMaskFilter(Math.max(1.0f, blur), BlurMaskFilter.Blur.NORMAL));
        canvas.drawRect(left, top, right, bottom, paint);
        paint.setMaskFilter(null);
    }

    /** Draws a thin rail with pivots, next to the outer keys. */
    private void drawSideRail(final Canvas canvas, final Paint paint, final float x,
            final float bottom) {
        final float halfWidth = mLeverWidth * 0.4f;
        final float top = mFirstRowY + (mLastRowY - mFirstRowY) * 0.33f + mCapSize * 0.4f;
        drawShadow(canvas, paint, mPalette.mPartShadow, mLeverWidth * 0.6f,
                x, top, x + mLeverWidth, bottom);
        paint.setColor(0xFF7B8183);
        canvas.drawRect(x - halfWidth, top, x + halfWidth, bottom, paint);
        paint.setColor(0xFF4F5557);
        canvas.drawRect(x + halfWidth * 0.3f, top, x + halfWidth, bottom, paint);
        drawScrew(canvas, paint, x, top, mLeverWidth * 0.95f);
    }

    private void drawScrew(final Canvas canvas, final Paint paint, final float x, final float y,
            final float radius) {
        paint.setColor(0xFF4A5052);
        canvas.drawCircle(x, y, radius, paint);
        paint.setColor(0xFFAEB4B6);
        canvas.drawCircle(x - radius * 0.12f, y - radius * 0.12f, radius * 0.72f, paint);
        paint.setColor(0xFF6A7072);
        canvas.drawCircle(x, y, radius * 0.38f, paint);
    }

    /** Draws the spring bracket that is visible below the spacebar. */
    private void drawSpacebarBracket(final Canvas canvas, final Paint paint, final float x) {
        final float top = mLastRowBottom - mCapSize * 0.3f;
        final float bottom = mLastRowBottom + Math.min(mPitch * 0.6f,
                (mKeyboard.mOccupiedHeight - mLastRowBottom) * 0.75f);
        final float plateBottom = mLastRowBottom + (bottom - mLastRowBottom) * 0.45f;
        final float halfWidth = mPitch * 0.33f;
        drawShadow(canvas, paint, mPalette.mPartShadow, mPitch * 0.1f, x - halfWidth + mPitch * 0.08f, top,
                x + halfWidth + mPitch * 0.12f, plateBottom + mPitch * 0.08f);
        paint.setColor(0xFF7E8486);
        mRect.set(x - halfWidth, top, x + halfWidth, plateBottom);
        canvas.drawRoundRect(mRect, mPitch * 0.05f, mPitch * 0.05f, paint);
        final float screwY = (mLastRowBottom + plateBottom) * 0.5f;
        drawScrew(canvas, paint, x - halfWidth * 0.7f, screwY, mLeverWidth * 0.42f);
        drawScrew(canvas, paint, x + halfWidth * 0.7f, screwY, mLeverWidth * 0.42f);
        // Coil of the spring.
        for (int i = -1; i <= 1; i++) {
            final float coilX = x + i * mLeverWidth * 0.85f;
            paint.setColor(0xFF2F3435);
            mRect.set(coilX - mLeverWidth * 0.36f, top, coilX + mLeverWidth * 0.36f,
                    plateBottom + mLeverWidth * 0.2f);
            canvas.drawRoundRect(mRect, mLeverWidth * 0.36f, mLeverWidth * 0.36f, paint);
            paint.setColor(0xFFA6ACAE);
            mRect.inset(mLeverWidth * 0.2f, mLeverWidth * 0.2f);
            canvas.drawRoundRect(mRect, mLeverWidth * 0.16f, mLeverWidth * 0.16f, paint);
        }
        // Hooks on both sides.
        for (int side = -1; side <= 1; side += 2) {
            final float hookX = x + side * (halfWidth + mLeverWidth * 0.8f);
            drawShadow(canvas, paint, mPalette.mPartShadow, mLeverWidth * 0.6f, hookX, top,
                    hookX + mLeverWidth, bottom);
            paint.setColor(0xFF4A5052);
            mRect.set(hookX - mLeverWidth * 0.5f, top, hookX + mLeverWidth * 0.5f, bottom);
            canvas.drawRoundRect(mRect, mLeverWidth * 0.5f, mLeverWidth * 0.5f, paint);
            paint.setColor(0xFF989EA0);
            mRect.set(hookX - mLeverWidth * 0.25f, top, hookX + mLeverWidth * 0.05f,
                    bottom - mLeverWidth * 0.4f);
            canvas.drawRoundRect(mRect, mLeverWidth * 0.15f, mLeverWidth * 0.15f, paint);
        }
    }
}
