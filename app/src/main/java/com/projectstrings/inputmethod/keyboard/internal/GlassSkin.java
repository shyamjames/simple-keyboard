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
 *
 * The shape and the light of the glass (getDistance, getBevel, and the profiles in getColor)
 * are based on rust-glass, https://github.com/MasterKPG/rust-glass
 * Copyright (c) 2026 Mohammad Amara, MIT License, see licenses/RUST-GLASS-MIT.txt
 */

package com.projectstrings.inputmethod.keyboard.internal;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.util.LruCache;
import android.util.SparseArray;

import com.projectstrings.inputmethod.keyboard.Key;
import com.projectstrings.inputmethod.keyboard.Keyboard;
import com.projectstrings.inputmethod.keyboard.KeyboardId;
import com.projectstrings.inputmethod.latin.common.Constants;

/**
 * Keys like drops of clear glass that lie on a matt surface. The light comes from the top left:
 * it shines on that side, goes through the body and collects at the bottom right.
 */
public final class GlassSkin extends KeyboardSkin {
    /** Regular keys, keys like shift and delete, and the enter key. */
    private static final int STYLE_CLEAR = 0;
    private static final int STYLE_SMOKED = 1;
    private static final int STYLE_WARM = 2;

    /** Room around a key for its shadow, in proportion to the key height. */
    private static final float MARGIN = 0.36f;
    /** Corner radius in proportion to the shorter side. */
    private static final float CORNER = 0.44f;
    /** Exponent of the corner curve. 2 is a circle. */
    private static final float CORNER_POWER = 2.3f;
    /** Width of the curved part of the glass, in proportion to the key height. */
    private static final float BEVEL = 0.095f;

    // Unit vector that points towards the light.
    private static final float LIGHT_X = -0.62f;
    private static final float LIGHT_Y = -0.785f;

    // A pressed drop swells and swings back like a spring.
    private static final float SWELL = 0.07f;
    private static final float STIFFNESS = 900.0f;
    private static final float DAMPING = 27.0f;
    private static final float MAX_STEP_SECONDS = 0.004f;
    private static final float REST = 0.004f;

    private static final class Palette {
        int mSurface;
        /** Soft light in the middle of the surface. */
        int mSurfaceLight;
        // Color, and opacity at the top and at the bottom, for every style.
        int[] mFaces;
        float[] mFaceTop;
        float[] mFaceBottom;
        int mShade;
        float mShadow;
        float mDarkEdge;
        float mRim;
        float mHighlight;
        int mWarm;
        float[] mWarmth;
        float mPressedFace;
    }

    private static final Palette LIGHT = new Palette();
    private static final Palette DARK = new Palette();
    static {
        LIGHT.mSurface = 0xFFE4E5E8;
        LIGHT.mSurfaceLight = 0x8CFFFFFF;
        LIGHT.mFaces = new int[] { 0xFFFFFFFF, 0xFFA9B4BA, 0xFFFFE3BF };
        LIGHT.mFaceTop = new float[] { 0.20f, 0.46f, 0.50f };
        LIGHT.mFaceBottom = new float[] { 0.34f, 0.24f, 0.40f };
        LIGHT.mShade = 0xFF4A545C;
        LIGHT.mShadow = 0.38f;
        LIGHT.mDarkEdge = 0.42f;
        LIGHT.mRim = 0.95f;
        LIGHT.mHighlight = 0.95f;
        LIGHT.mWarm = 0xFFFFC98C;
        LIGHT.mWarmth = new float[] { 0.42f, 0.16f, 0.95f };
        LIGHT.mPressedFace = 0.62f;

        DARK.mSurface = 0xFF1B1D21;
        DARK.mSurfaceLight = 0x33566070;
        DARK.mFaces = new int[] { 0xFFC9D6E4, 0xFF8D9BAA, 0xFFFFC98A };
        DARK.mFaceTop = new float[] { 0.20f, 0.10f, 0.34f };
        DARK.mFaceBottom = new float[] { 0.10f, 0.05f, 0.22f };
        DARK.mShade = 0xFF000000;
        DARK.mShadow = 0.62f;
        DARK.mDarkEdge = 0.55f;
        DARK.mRim = 0.62f;
        DARK.mHighlight = 0.60f;
        DARK.mWarm = 0xFFFFB86B;
        DARK.mWarmth = new float[] { 0.26f, 0.10f, 0.62f };
        DARK.mPressedFace = 0.34f;
    }

    /** The spring of the key at one position. */
    private static final class Motion {
        /** 0 for a key at rest and 1 for a pressed one. It swings beyond both. */
        float mPosition;
        float mSpeed;
        /** Set until the key was fully pressed, so that even the quickest tap is visible. */
        boolean mIsTapped;
    }

    private final Palette mPalette;
    private final SparseArray<Motion> mMotions = new SparseArray<>();
    private final LruCache<Long, Bitmap> mDrops = new LruCache<>(40);
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint mSurfacePaint = new Paint(Paint.DITHER_FLAG);
    private Keyboard mKeyboard;
    private long mLastFrameTime;
    private boolean mIsAnimating;

    public GlassSkin(final boolean isDark) {
        mPalette = isDark ? DARK : LIGHT;
    }

    @Override
    public void setKeyboard(final Keyboard keyboard) {
        mKeyboard = keyboard;
        // A circle that drawBackground stretches to the keyboard. It ends at the borders, because
        // the strips above and below the keyboard have the plain color.
        mSurfacePaint.setShader(new RadialGradient(0, 0, 1,
                mPalette.mSurfaceLight, mPalette.mSurfaceLight & 0xFFFFFF, Shader.TileMode.CLAMP));
    }

    @Override
    public void onKeyPressed(final Key key) {
        getMotion(key, true /* create */).mIsTapped = true;
    }

    @Override
    public void deallocateMemory() {
        mDrops.evictAll();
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

    @Override
    public void beginFrame() {
        final long now = SystemClock.uptimeMillis();
        // After an idle time, start with the length of a regular frame.
        final float elapsed = (mIsAnimating ? Math.min(now - mLastFrameTime, 34) : 16) / 1000.0f;
        mLastFrameTime = now;
        mIsAnimating = false;
        final boolean animate = Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                || ValueAnimator.areAnimatorsEnabled();
        for (final Key key : mKeyboard.getSortedKeys()) {
            final boolean isHeldDown = isHeldDown(key);
            final Motion motion = getMotion(key, isHeldDown);
            if (motion != null) {
                move(motion, isHeldDown, elapsed, animate);
            }
        }
    }

    private void move(final Motion motion, final boolean isHeldDown, final float elapsed,
            final boolean animate) {
        final float target = isHeldDown || motion.mIsTapped ? 1.0f : 0.0f;
        if (!animate) {
            motion.mIsTapped = false;
            motion.mPosition = isHeldDown ? 1.0f : 0.0f;
            motion.mSpeed = 0.0f;
            return;
        }
        // Small steps keep the spring stable when a frame takes long.
        final int steps = (int) Math.ceil(elapsed / MAX_STEP_SECONDS);
        final float step = elapsed / steps;
        for (int i = 0; i < steps; i++) {
            motion.mSpeed += ((target - motion.mPosition) * STIFFNESS
                    - motion.mSpeed * DAMPING) * step;
            motion.mPosition += motion.mSpeed * step;
        }
        if (motion.mPosition > 0.9f) {
            motion.mIsTapped = false;
        }
        if (Math.abs(target - motion.mPosition) < REST && Math.abs(motion.mSpeed) < REST * 20) {
            motion.mPosition = target;
            motion.mSpeed = 0.0f;
        } else {
            mIsAnimating = true;
        }
        mIsAnimating |= motion.mIsTapped;
    }

    @Override
    public boolean isAnimating() {
        return mIsAnimating;
    }

    private float getPosition(final Key key) {
        final Motion motion = getMotion(key, false /* create */);
        return motion == null ? 0.0f : motion.mPosition;
    }

    @Override
    public float getKeyScale(final Key key) {
        // Wide keys grow by as many pixels as the others.
        final float size = Math.max(1.0f, (float) key.getWidth() / key.getHeight());
        return 1.0f + getPosition(key) * SWELL / size;
    }

    @Override
    public void drawBackground(final Canvas canvas) {
        final float width = mKeyboard.mOccupiedWidth;
        final float height = mKeyboard.mOccupiedHeight;
        canvas.save();
        canvas.translate(width / 2, height / 2);
        canvas.scale(width / 2, height / 2);
        canvas.drawRect(-1, -1, 1, 1, mSurfacePaint);
        canvas.restore();
    }

    @Override
    public void drawKeyCap(final Key key, final Canvas canvas) {
        final int width = key.getWidth();
        final int height = key.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        final int style = key.isActionKey() ? STYLE_WARM
                : key.isFunctionalKey() || isModifier(key.getCode()) ? STYLE_SMOKED : STYLE_CLEAR;
        final float position = Math.max(0.0f, Math.min(1.0f, getPosition(key)));
        final int margin = getMargin(height);
        mPaint.setAlpha(Constants.Color.ALPHA_OPAQUE);
        canvas.drawBitmap(getDrop(width, height, style, false), -margin, -margin, mPaint);
        if (position > 0.0f) {
            mPaint.setAlpha(Math.round(Constants.Color.ALPHA_OPAQUE * position));
            canvas.drawBitmap(getDrop(width, height, style, true), -margin, -margin, mPaint);
        }
    }

    private static boolean isModifier(final int code) {
        return code == Constants.CODE_SHIFT || code == Constants.CODE_DELETE
                || code == Constants.CODE_SWITCH_ALPHA_SYMBOL || code == Constants.CODE_ENTER;
    }

    private static int getMargin(final int height) {
        return (int) Math.ceil(height * MARGIN);
    }

    private Bitmap getDrop(final int width, final int height, final int style,
            final boolean isPressed) {
        final long cacheKey = ((long) width << 32) | ((long) height << 8) | (style << 1)
                | (isPressed ? 1 : 0);
        final Bitmap cached = mDrops.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        final int margin = getMargin(height);
        final Bitmap bitmap = Bitmap.createBitmap(width + 2 * margin, height + 2 * margin,
                Bitmap.Config.ARGB_8888);
        bitmap.setPixels(createPixels(width, height, margin, style, isPressed), 0,
                bitmap.getWidth(), 0, 0, bitmap.getWidth(), bitmap.getHeight());
        mDrops.put(cacheKey, bitmap);
        return bitmap;
    }

    private int[] createPixels(final int width, final int height, final int margin,
            final int style, final boolean isPressed) {
        final int fullWidth = width + 2 * margin;
        final int fullHeight = height + 2 * margin;
        final int[] pixels = new int[fullWidth * fullHeight];
        final Drop drop = new Drop(mPalette, width, height, style, isPressed);
        // Between the ends of a wide key, all the columns look the same.
        final int end = Math.min((fullWidth + 1) / 2, margin + height);
        for (int y = 0; y < fullHeight; y++) {
            final float centerY = y + 0.5f - margin - height * 0.5f;
            final int row = y * fullWidth;
            for (int x = 0; x < end; x++) {
                final float centerX = x + 0.5f - margin - width * 0.5f;
                pixels[row + x] = drop.getColor(centerX, centerY);
                pixels[row + fullWidth - 1 - x] = drop.getColor(-centerX, centerY);
            }
            for (int x = end; x < fullWidth - end; x++) {
                pixels[row + x] = pixels[row + end - 1];
            }
        }
        drop.addWarmLight(pixels, fullWidth, fullHeight);
        return pixels;
    }

    /** Calculates the pixels of one drop. The coordinates start in its center. */
    private static final class Drop {
        private final Palette mPalette;
        private final int mStyle;
        private final boolean mIsPressed;
        private final float mHalfWidth;
        private final float mHalfHeight;
        private final float mRadius;
        private final float mBevel;
        /** The size of a point of rust-glass, whose buttons are 44 points high. */
        private final float mUnit;

        // Results of getDistance.
        private float mNormalX;
        private float mNormalY;

        // The color that was mixed so far, not premultiplied.
        private float mRed;
        private float mGreen;
        private float mBlue;
        private float mAlpha;

        Drop(final Palette palette, final int width, final int height, final int style,
                final boolean isPressed) {
            mPalette = palette;
            mStyle = style;
            mIsPressed = isPressed;
            mHalfWidth = width * 0.5f;
            mHalfHeight = height * 0.5f;
            mRadius = Math.min(width, height) * CORNER;
            mBevel = height * BEVEL;
            mUnit = height / 44.0f;
        }

        /**
         * Signed distance to the outline, a rectangle with continuous corners. Sets the normal,
         * which points outwards.
         */
        private float getDistance(final float x, final float y) {
            final float signX = x < 0 ? -1 : 1;
            final float signY = y < 0 ? -1 : 1;
            final float cornerX = Math.abs(x) - (mHalfWidth - mRadius);
            final float cornerY = Math.abs(y) - (mHalfHeight - mRadius);
            if (cornerX > 0 && cornerY > 0) {
                final double u = cornerX / mRadius;
                final double v = cornerY / mRadius;
                final double length = Math.pow(Math.pow(u, CORNER_POWER)
                        + Math.pow(v, CORNER_POWER), 1.0 / CORNER_POWER);
                final double k = Math.pow(length, 1.0 - CORNER_POWER) / mRadius;
                final double gradientX = Math.pow(u, CORNER_POWER - 1.0) * k;
                final double gradientY = Math.pow(v, CORNER_POWER - 1.0) * k;
                final double gradient = Math.max(Math.hypot(gradientX, gradientY), 1e-5);
                mNormalX = (float) (signX * gradientX / gradient);
                mNormalY = (float) (signY * gradientY / gradient);
                return (float) ((length - 1.0) / gradient);
            }
            if (cornerX > cornerY) {
                mNormalX = signX;
                mNormalY = 0;
                return cornerX - mRadius;
            }
            mNormalX = 0;
            mNormalY = signY;
            return cornerY - mRadius;
        }

        /** Profile of a quarter circle: 1 at the outline, and 0 where the glass is flat. */
        private static float getBevel(final float t) {
            final float u = 1.0f - Math.max(0.0f, Math.min(1.0f, t));
            return 1.0f - (float) Math.sqrt(Math.max(1.0f - u * u, 0.0f));
        }

        private static float gauss(final float x) {
            return (float) Math.exp(-x * x);
        }

        private static float smoothStep(final float from, final float to, final float x) {
            final float t = Math.max(0.0f, Math.min(1.0f, (x - from) / (to - from)));
            return t * t * (3.0f - 2.0f * t);
        }

        /** Lays a color over the mixed one. */
        private void add(final int color, final float opacity) {
            final float alpha = Math.max(0.0f, Math.min(1.0f, opacity));
            final float sum = alpha + mAlpha * (1.0f - alpha);
            if (sum <= 0.0f) {
                return;
            }
            final float share = alpha / sum;
            mRed += (Color.red(color) - mRed) * share;
            mGreen += (Color.green(color) - mGreen) * share;
            mBlue += (Color.blue(color) - mBlue) * share;
            mAlpha = sum;
        }

        int getColor(final float x, final float y) {
            mRed = mGreen = mBlue = mAlpha = 0;

            // The shadow falls to the bottom right. It is closer when the drop is pressed.
            final float lift = mIsPressed ? 0.55f : 1.0f;
            final float shadowDistance =
                    getDistance(x - 2.6f * mUnit * lift, y - 3.4f * mUnit * lift);
            final float distance = getDistance(x, y);
            final float normalX = mNormalX;
            final float normalY = mNormalY;
            final float coverage = smoothStep(0.72f, -0.72f, distance);
            if (coverage < 1.0f) {
                final float soft = 1.0f / (1.0f
                        + (float) Math.exp(shadowDistance / (4.6f * mUnit * lift * 0.62f)));
                final float contact = 0.22f * (float) Math.exp(
                        -Math.max(distance, 0.0f) / (0.9f * mUnit));
                add(mPalette.mShade, mPalette.mShadow * (soft + contact));
            }
            if (coverage <= 0.0f) {
                return toColor(1.0f);
            }
            final float outsideRed = mRed;
            final float outsideGreen = mGreen;
            final float outsideBlue = mBlue;
            final float outsideAlpha = mAlpha;
            mRed = mGreen = mBlue = mAlpha = 0;

            final float depth = Math.max(-distance, 0.0f);
            final float facing = normalX * LIGHT_X + normalY * LIGHT_Y;
            final float near = Math.max(facing, 0.0f);
            final float far = Math.max(-facing, 0.0f);

            // The body lets most of the surface through.
            final float down = (y + mHalfHeight) / (2 * mHalfHeight);
            add(mPalette.mFaces[mStyle], mPalette.mFaceTop[mStyle]
                    + (mPalette.mFaceBottom[mStyle] - mPalette.mFaceTop[mStyle]) * down);
            if (mIsPressed) {
                add(0xFFFFFFFF, mPalette.mPressedFace);
            }

            // The curved part bends the light: it shows what is on the other side of the drop.
            final float bevel = getBevel(depth / mBevel);
            add(mPalette.mShade, bevel * near * 0.42f);
            add(0xFFFFFFFF, bevel * far * 0.75f * mPalette.mRim);
            // Where the curve begins, the glass has a second, faint outline.
            final float inner = gauss((depth - mBevel) / (0.75f * mUnit));
            add(0xFFFFFFFF, inner * (0.16f + 0.34f * near) * mPalette.mRim);
            add(mPalette.mShade, gauss((depth - mBevel * 1.22f) / (1.1f * mUnit))
                    * (0.05f + 0.07f * far));

            // Light that went through the whole body.
            final float edge = 1.0f - smoothStep(0.0f, mHalfHeight * 0.9f, depth);
            add(0xFFFFFFFF, 0.30f * edge * edge * far * mPalette.mRim);

            // The thin dark line of the outline, and the shining rim next to it.
            final float line = gauss(Math.max(depth - 0.18f * mUnit, 0.0f)
                    / Math.max(0.42f * mUnit, 0.7f));
            add(mPalette.mShade, mPalette.mDarkEdge * line * (1.0f - 0.7f * far));
            final float rimWidth = Math.max(0.95f * mUnit, 1.0f);
            final float rim = 0.60f * gauss((depth - rimWidth * 1.15f) / (rimWidth * 0.68f))
                    + 0.40f * (float) Math.exp(-depth / (rimWidth * 3.2f))
                            * smoothStep(0.0f, rimWidth, depth);
            final float direction = 0.34f + 0.66f * Math.min(1.0f,
                    (float) (Math.pow(near, 1.6) + Math.pow(far, 1.2)));
            add(0xFFFFFFFF, mPalette.mRim * rim * direction);

            // The reflection of the lamp follows the corner, and the opposite one answers.
            add(0xFFFFFFFF, mPalette.mHighlight * smoothStep(0.90f, 0.985f, near)
                    * smoothStep(mBevel * 0.85f, mBevel * 1.15f, depth)
                    * smoothStep(mBevel * 2.35f, mBevel * 1.75f, depth));
            add(0xFFFFFFFF, 0.45f * mPalette.mHighlight * smoothStep(0.90f, 0.99f, far)
                    * gauss((depth - mBevel * 1.1f) / (mBevel * 0.35f)));

            // Put the drop over its shadow.
            final float bodyAlpha = mAlpha * coverage;
            final float red = mRed;
            final float green = mGreen;
            final float blue = mBlue;
            mAlpha = bodyAlpha + outsideAlpha * (1.0f - coverage) * (1.0f - bodyAlpha);
            if (mAlpha > 0.0f) {
                final float share = bodyAlpha / mAlpha;
                mRed = outsideRed + (red - outsideRed) * share;
                mGreen = outsideGreen + (green - outsideGreen) * share;
                mBlue = outsideBlue + (blue - outsideBlue) * share;
            }
            return toColor(1.0f);
        }

        private int toColor(final float opacity) {
            return Color.argb(Math.round(255 * Math.min(1.0f, mAlpha * opacity)),
                    Math.round(mRed), Math.round(mGreen), Math.round(mBlue));
        }

        /** The body collects the light at the bottom right, also a little on the surface there. */
        void addWarmLight(final int[] pixels, final int width, final int height) {
            final float warmth = mPalette.mWarmth[mStyle] * (mIsPressed ? 1.3f : 1.0f);
            final float size = Math.min(mHalfWidth, mHalfHeight);
            final float centerX = width * 0.5f + mHalfWidth - size * 0.24f;
            final float centerY = height * 0.5f + mHalfHeight - size * 0.20f;
            final float radiusX = size * 0.74f;
            final float radiusY = size * 0.60f;
            final int from = Math.max(0, (int) (centerX - radiusX * 2.2f));
            for (int y = Math.max(0, (int) (centerY - radiusY * 2.2f)); y < height; y++) {
                for (int x = from; x < width; x++) {
                    final float dx = (x + 0.5f - centerX) / radiusX;
                    final float dy = (y + 0.5f - centerY) / radiusY;
                    final float light = warmth * (float) Math.exp(-(dx * dx + dy * dy));
                    if (light < 0.004f) {
                        continue;
                    }
                    final float distance = getDistance(x + 0.5f - width * 0.5f,
                            y + 0.5f - height * 0.5f);
                    final int color = pixels[y * width + x];
                    mAlpha = Color.alpha(color) / 255.0f;
                    mRed = Color.red(color);
                    mGreen = Color.green(color);
                    mBlue = Color.blue(color);
                    add(mPalette.mWarm, light * (distance < 0 ? 1.0f
                            : 0.75f * (float) Math.exp(-distance / (3.0f * mUnit))));
                    pixels[y * width + x] = toColor(1.0f);
                }
            }
        }
    }
}
