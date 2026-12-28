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
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.util.LruCache;
import android.util.SparseArray;

import com.projectstrings.inputmethod.compat.PreferenceManagerCompat;
import com.projectstrings.inputmethod.keyboard.Key;
import com.projectstrings.inputmethod.keyboard.Keyboard;
import com.projectstrings.inputmethod.keyboard.KeyboardId;
import com.projectstrings.inputmethod.latin.common.Constants;

import java.util.function.IntConsumer;
import java.util.stream.IntStream;

/**
 * Keys like thin, flat panes of clear glass. They lie on a picture, which they bend at their
 * edges, or on a matt surface. The light comes from the top left: it shines on the rim on that
 * side and, after it went through the glass, on the opposite one.
 */
public final class GlassSkin extends KeyboardSkin {
    /** Regular keys, keys like shift and delete, and the enter key. */
    private static final int STYLE_CLEAR = 0;
    private static final int STYLE_SMOKED = 1;
    private static final int STYLE_WARM = 2;

    /** Room around a key for its shadow, in proportion to the key height. */
    private static final float MARGIN = 0.16f;
    /** Corner radius in proportion to the shorter side. */
    private static final float CORNER = 0.44f;
    /** Exponent of the corner curve. 2 is a circle. */
    private static final float CORNER_POWER = 2.3f;
    /** Width of the curved part of the glass, in proportion to the key height. */
    private static final float BEVEL = 0.095f;

    // On a picture, the glass is curved further inwards, and it bends the light so far that the
    // edges show what lies nearer to the middle. All in proportion to the shorter side.
    private static final float LENS_WIDTH = 0.27f;
    private static final float LENS_SHIFT = 0.17f;
    /** Limits the shift at the outline, where the glass is as good as vertical. */
    private static final float LENS_FLATNESS = 0.16f;
    /** How much more blue light is bent than red light. */
    private static final float DISPERSION = 0.16f;

    // Unit vector that points towards the light.
    private static final float LIGHT_X = -0.62f;
    private static final float LIGHT_Y = -0.785f;

    // A pressed drop swells and swings back like a spring.
    private static final float SWELL = 0.04f;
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
        int mWarm;
        float[] mWarmth;
        float mPressedFace;
        // The same for the glass on a picture, which is clearer.
        int[] mLensFaces;
        float[] mLensFaceTop;
        float[] mLensFaceBottom;
        float[] mLensWarmth;
        float mLensPressedFace;
    }

    private static final Palette LIGHT = new Palette();
    private static final Palette DARK = new Palette();
    static {
        LIGHT.mSurface = 0xFFE4E5E8;
        LIGHT.mSurfaceLight = 0x8CFFFFFF;
        LIGHT.mFaces = new int[] { 0xFFFFFFFF, 0xFFA9B4BA, 0xFFFFE3BF };
        LIGHT.mFaceTop = new float[] { 0.52f, 0.34f, 0.62f };
        LIGHT.mFaceBottom = new float[] { 0.44f, 0.28f, 0.54f };
        LIGHT.mShade = 0xFF4A545C;
        LIGHT.mShadow = 0.26f;
        LIGHT.mDarkEdge = 0.16f;
        LIGHT.mRim = 0.95f;
        LIGHT.mWarm = 0xFFFFC98C;
        LIGHT.mWarmth = new float[] { 0.00f, 0.00f, 0.30f };
        LIGHT.mPressedFace = 0.62f;
        LIGHT.mLensFaces = new int[] { 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF };
        LIGHT.mLensFaceTop = new float[] { 0.14f, 0.04f, 0.46f };
        LIGHT.mLensFaceBottom = new float[] { 0.10f, 0.02f, 0.42f };
        LIGHT.mLensWarmth = new float[] { 0.00f, 0.00f, 0.00f };
        LIGHT.mLensPressedFace = 0.45f;

        DARK.mSurface = 0xFF1B1D21;
        DARK.mSurfaceLight = 0x33566070;
        DARK.mFaces = new int[] { 0xFFC9D6E4, 0xFF8D9BAA, 0xFFFFC98A };
        DARK.mFaceTop = new float[] { 0.20f, 0.10f, 0.34f };
        DARK.mFaceBottom = new float[] { 0.10f, 0.05f, 0.22f };
        DARK.mShade = 0xFF000000;
        DARK.mShadow = 0.40f;
        DARK.mDarkEdge = 0.30f;
        DARK.mRim = 0.62f;
        DARK.mWarm = 0xFFFFB86B;
        DARK.mWarmth = new float[] { 0.00f, 0.00f, 0.25f };
        DARK.mPressedFace = 0.34f;
        DARK.mLensFaces = new int[] { 0xFFFFFFFF, 0xFF000000, 0xFFFFFFFF };
        DARK.mLensFaceTop = new float[] { 0.08f, 0.10f, 0.20f };
        DARK.mLensFaceBottom = new float[] { 0.05f, 0.12f, 0.16f };
        DARK.mLensWarmth = new float[] { 0.00f, 0.00f, 0.00f };
        DARK.mLensPressedFace = 0.26f;
    }

    /** The spring of the key at one position. */
    private static final class Motion {
        /** 0 for a key at rest and 1 for a pressed one. It swings beyond both. */
        float mPosition;
        float mSpeed;
        /** Set until the key was fully pressed, so that even the quickest tap is visible. */
        boolean mIsTapped;
    }

    /** The shape of the glass for one size of keys. */
    private static final class Lens {
        final int mWidth;
        final int mHeight;
        /** How far every pixel is shifted. */
        final float[] mShiftX;
        final float[] mShiftY;
        final int[] mAlpha;

        Lens(final int width, final int height) {
            mWidth = width;
            mHeight = height;
            mShiftX = new float[width * height];
            mShiftY = new float[width * height];
            mAlpha = new int[width * height];
        }
    }

    private final Context mContext;
    private final boolean mIsDark;
    /** Whether this is the keyboard for typing and not a picture of it. */
    private final boolean mIsInUse;
    private final Palette mPalette;
    // The picture behind the keys, see GlassBackdrop.
    private String mBackground = GlassBackdrop.PLAIN;
    private GlassBackdrop mBackdrop;
    private int[] mBackdropPixels;
    private final SparseArray<Lens> mLenses = new SparseArray<>();
    /** What is visible through the keys, by position and size. */
    private final LruCache<String, Bitmap> mViews = new LruCache<>(120);
    private final Paint mTintPaint = new Paint();
    private int mPaddingLeft;
    private int mPaddingTop;
    private int mPaddingRight;
    private int mPaddingBottom;
    private final SparseArray<Motion> mMotions = new SparseArray<>();
    private final LruCache<Long, Bitmap> mDrops = new LruCache<>(40);
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint mSurfacePaint = new Paint(Paint.DITHER_FLAG);
    private Keyboard mKeyboard;
    private long mLastFrameTime;
    private boolean mIsAnimating;

    public GlassSkin(final Context context, final boolean isDark, final boolean isInUse) {
        mContext = context;
        mIsDark = isDark;
        mIsInUse = isInUse;
        mPalette = isDark ? DARK : LIGHT;
    }

    @Override
    public void setKeyboard(final Keyboard keyboard) {
        mKeyboard = keyboard;
        // A circle that drawBackground stretches to the keyboard. It ends at the borders, because
        // the strips above and below the keyboard have the plain color.
        mSurfacePaint.setShader(new RadialGradient(0, 0, 1,
                mPalette.mSurfaceLight, mPalette.mSurfaceLight & 0xFFFFFF, Shader.TileMode.CLAMP));
        setBackground(GlassBackdrop.read(
                PreferenceManagerCompat.getDeviceSharedPreferences(mContext)));
    }

    /** @param background the description of the picture, see {@link GlassBackdrop}. */
    public void setBackground(final String background) {
        if (!background.equals(mBackground)) {
            mBackground = background;
            mDrops.evictAll();
            releaseBackdrop();
        }
    }

    private void releaseBackdrop() {
        mBackdrop = null;
        mBackdropPixels = null;
        mViews.evictAll();
    }

    @Override
    public void setPadding(final int left, final int top, final int right, final int bottom) {
        mPaddingLeft = left;
        mPaddingTop = top;
        mPaddingRight = right;
        mPaddingBottom = bottom;
    }

    private void updateBackdrop() {
        if (mBackground.equals(GlassBackdrop.PLAIN)) {
            return;
        }
        final int width = mPaddingLeft + mKeyboard.mOccupiedWidth + mPaddingRight;
        final int height = mPaddingTop + mKeyboard.mOccupiedHeight + mPaddingBottom;
        if (mBackdrop == null || mBackdrop.mBitmap.getWidth() != width
                || mBackdrop.mBitmap.getHeight() != height + mBackdrop.mHeadroom) {
            releaseBackdrop();
            mBackdrop = GlassBackdrop.create(mContext, mBackground, mIsDark, width, height);
            if (mIsInUse) {
                GlassBackdrop.setCurrent(mBackdrop);
                // Previews read the photo again and again, but the keyboard doesn't.
                GlassBackdrop.releasePhoto();
            }
        }
    }

    @Override
    public void onKeyPressed(final Key key) {
        getMotion(key, true /* create */).mIsTapped = true;
    }

    @Override
    public void deallocateMemory() {
        mDrops.evictAll();
        mViews.evictAll();
        mLenses.clear();
        mBackdropPixels = null;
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
        updateBackdrop();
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
        if (mBackdrop != null) {
            drawBackdrop(canvas);
            return;
        }
        final float width = mKeyboard.mOccupiedWidth;
        final float height = mKeyboard.mOccupiedHeight;
        canvas.save();
        canvas.translate(width / 2, height / 2);
        canvas.scale(width / 2, height / 2);
        canvas.drawRect(-1, -1, 1, 1, mSurfacePaint);
        canvas.restore();
    }

    private void drawBackdrop(final Canvas canvas) {
        final int right = mKeyboard.mOccupiedWidth + mPaddingRight;
        final int bottom = mKeyboard.mOccupiedHeight + mPaddingBottom;
        canvas.save();
        canvas.clipRect(-mPaddingLeft, -mPaddingTop, right, bottom);
        canvas.drawBitmap(mBackdrop.mBitmap, -mPaddingLeft,
                -mPaddingTop - mBackdrop.mHeadroom, null);
        if (mPaddingBottom > 0) {
            // The buttons of the navigation bar have to be readable too.
            final int tint = mBackdrop.mTint;
            mTintPaint.setShader(new LinearGradient(0, mKeyboard.mOccupiedHeight,
                    0, mKeyboard.mOccupiedHeight + mPaddingBottom * 0.4f,
                    tint & 0xFFFFFF, tint, Shader.TileMode.CLAMP));
            canvas.drawRect(-mPaddingLeft, mKeyboard.mOccupiedHeight, right, bottom, mTintPaint);
        }
        canvas.restore();
    }

    /** @return the part of the picture behind the key, as it looks through the glass. */
    private Bitmap getView(final Key key, final int width, final int height) {
        final String cacheKey = key.getX() + "," + key.getY() + "," + width + "," + height;
        final Bitmap cached = mViews.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        final Bitmap picture = mBackdrop.mBitmap;
        final int pictureWidth = picture.getWidth();
        final int pictureHeight = picture.getHeight();
        if (mBackdropPixels == null) {
            mBackdropPixels = new int[pictureWidth * pictureHeight];
            picture.getPixels(mBackdropPixels, 0, pictureWidth, 0, 0, pictureWidth, pictureHeight);
        }
        final Lens lens = getLens(width, height);
        final int left = mPaddingLeft + key.getX();
        final int top = mPaddingTop + mBackdrop.mHeadroom + key.getY();
        final int tintAlpha = Color.alpha(mBackdrop.mTint);
        final int tintRed = Color.red(mBackdrop.mTint) * tintAlpha;
        final int tintGreen = Color.green(mBackdrop.mTint) * tintAlpha;
        final int tintBlue = Color.blue(mBackdrop.mTint) * tintAlpha;
        final int[] pixels = new int[width * height];
        final int[] source = mBackdropPixels;
        forEachRow(height, y -> {
            for (int x = 0; x < width; x++) {
                final int i = y * width + x;
                final int alpha = lens.mAlpha[i];
                if (alpha == 0) {
                    continue;
                }
                final float shiftX = lens.mShiftX[i];
                final float shiftY = lens.mShiftY[i];
                final int color;
                if (shiftX == 0 && shiftY == 0) {
                    color = source[clamp(top + y, pictureHeight) * pictureWidth
                            + clamp(left + x, pictureWidth)];
                } else {
                    final float red = 1.0f - DISPERSION * 0.5f;
                    final float blue = 1.0f + DISPERSION * 0.5f;
                    color = (sample(left + x + shiftX * red, top + y + shiftY * red, 16) << 16)
                            | (sample(left + x + shiftX, top + y + shiftY, 8) << 8)
                            | sample(left + x + shiftX * blue, top + y + shiftY * blue, 0);
                }
                pixels[i] = (alpha << 24)
                        | ((((color >> 16) & 0xFF) * (255 - tintAlpha) + tintRed) / 255 << 16)
                        | ((((color >> 8) & 0xFF) * (255 - tintAlpha) + tintGreen) / 255 << 8)
                        | (((color & 0xFF) * (255 - tintAlpha) + tintBlue) / 255);
            }
        });
        final Bitmap bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
        mViews.put(cacheKey, bitmap);
        return bitmap;
    }

    /** Uses all processor cores, because the keyboard waits for the pictures of its keys. */
    private static void forEachRow(final int count, final IntConsumer action) {
        IntStream.range(0, count).parallel().forEach(action);
    }

    private static int clamp(final int value, final int size) {
        return Math.max(0, Math.min(size - 1, value));
    }

    /** @return one color channel of the picture between four pixels. */
    private int sample(final float x, final float y, final int shift) {
        final int width = mBackdrop.mBitmap.getWidth();
        final int height = mBackdrop.mBitmap.getHeight();
        final int floorX = (int) Math.floor(x);
        final int floorY = (int) Math.floor(y);
        final float shareX = x - floorX;
        final float shareY = y - floorY;
        final int x0 = clamp(floorX, width);
        final int x1 = clamp(floorX + 1, width);
        final int row0 = clamp(floorY, height) * width;
        final int row1 = clamp(floorY + 1, height) * width;
        final int[] pixels = mBackdropPixels;
        final float upper = ((pixels[row0 + x0] >> shift) & 0xFF) * (1 - shareX)
                + ((pixels[row0 + x1] >> shift) & 0xFF) * shareX;
        final float lower = ((pixels[row1 + x0] >> shift) & 0xFF) * (1 - shareX)
                + ((pixels[row1 + x1] >> shift) & 0xFF) * shareX;
        return Math.round(upper * (1 - shareY) + lower * shareY);
    }

    private Lens getLens(final int width, final int height) {
        final int cacheKey = (width << 16) | height;
        final Lens cached = mLenses.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        final Lens lens = new Lens(width, height);
        final float size = Math.min(width, height);
        forEachRow(height, y -> {
            final Drop drop = new Drop(mPalette, width, height, STYLE_CLEAR, false, true);
            for (int x = 0; x < width; x++) {
                final int i = y * width + x;
                final float distance = drop.getDistance(
                        x + 0.5f - width * 0.5f, y + 0.5f - height * 0.5f);
                lens.mAlpha[i] = Math.round(255 * Drop.smoothStep(0.72f, -0.72f, distance));
                final float curve = 1.0f - Math.max(-distance, 0.0f) / (LENS_WIDTH * size);
                if (curve > 0.0f) {
                    // The slope of a quarter circle.
                    final float shift = LENS_SHIFT * size * Math.min(curve, 1.0f) / (float)
                            Math.sqrt(Math.max(1.0f - curve * curve, 0.0f) + LENS_FLATNESS);
                    lens.mShiftX[i] = -drop.mNormalX * shift;
                    lens.mShiftY[i] = -drop.mNormalY * shift;
                }
            }
        });
        mLenses.put(cacheKey, lens);
        return lens;
    }

    @Override
    public void drawKeyCap(final Key key, final Canvas canvas) {
        // The keys of a row differ by a pixel. With even sizes, they share their pictures.
        final int width = key.getWidth() & ~1;
        final int height = key.getHeight() & ~1;
        if (width <= 0 || height <= 0) {
            return;
        }
        final int style = key.isActionKey() ? STYLE_WARM
                : key.isFunctionalKey() || isModifier(key.getCode()) ? STYLE_SMOKED : STYLE_CLEAR;
        final float position = Math.max(0.0f, Math.min(1.0f, getPosition(key)));
        final int margin = getMargin(height);
        mPaint.setAlpha(Constants.Color.ALPHA_OPAQUE);
        if (mBackdrop != null) {
            canvas.drawBitmap(getView(key, width, height), 0, 0, mPaint);
        }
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
        final boolean isLens = mBackdrop != null;
        // Between the ends of a wide key, all the columns look the same.
        final int end = Math.min((fullWidth + 1) / 2, margin + height);
        forEachRow(fullHeight, y -> {
            // Drops keep the color that they mix, so every row needs its own.
            final Drop drop = new Drop(mPalette, width, height, style, isPressed, isLens);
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
            drop.addWarmLight(pixels, y, fullWidth, fullHeight);
        });
        return pixels;
    }

    /** Calculates the pixels of one drop. The coordinates start in its center. */
    private static final class Drop {
        private final Palette mPalette;
        private final int mStyle;
        private final boolean mIsPressed;
        /** Whether the glass lies on a picture. */
        private final boolean mIsLens;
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
                final boolean isPressed, final boolean isLens) {
            mIsLens = isLens;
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
                final double powerU = Math.pow(u, CORNER_POWER - 1.0);
                final double powerV = Math.pow(v, CORNER_POWER - 1.0);
                final double sum = u * powerU + v * powerV;
                final double length = Math.pow(sum, 1.0 / CORNER_POWER);
                // The same as length to the power of (1 - CORNER_POWER).
                final double k = length / sum / mRadius;
                final double gradientX = powerU * k;
                final double gradientY = powerV * k;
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
            return x * x > 16.0f ? 0.0f : (float) Math.exp(-x * x);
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
                    getDistance(x - 0.3f * mUnit * lift, y - 0.9f * mUnit * lift);
            final float distance = getDistance(x, y);
            final float normalX = mNormalX;
            final float normalY = mNormalY;
            final float coverage = smoothStep(0.72f, -0.72f, distance);
            if (coverage < 1.0f) {
                final float soft = 1.0f / (1.0f
                        + (float) Math.exp(shadowDistance / (1.3f * mUnit * lift)));
                final float contact = 0.12f * (float) Math.exp(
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
            final float top = (mIsLens ? mPalette.mLensFaceTop : mPalette.mFaceTop)[mStyle];
            final float bottom =
                    (mIsLens ? mPalette.mLensFaceBottom : mPalette.mFaceBottom)[mStyle];
            add((mIsLens ? mPalette.mLensFaces : mPalette.mFaces)[mStyle],
                    top + (bottom - top) * down);
            if (mIsPressed) {
                add(0xFFFFFFFF, mIsLens ? mPalette.mLensPressedFace : mPalette.mPressedFace);
            }

            // Only the outermost part is curved, so there is little shade.
            final float bevel = getBevel(depth / mBevel);
            add(mPalette.mShade, bevel * near * 0.10f);
            add(0xFFFFFFFF, bevel * far * 0.22f * mPalette.mRim);

            // The thin dark line of the outline, and the shining rim next to it.
            final float line = gauss(Math.max(depth - 0.18f * mUnit, 0.0f)
                    / Math.max(0.42f * mUnit, 0.7f));
            add(mPalette.mShade, mPalette.mDarkEdge * line * (1.0f - 0.7f * far));
            final float rimWidth = Math.max(0.95f * mUnit, 1.0f);
            final float rim = 0.60f * gauss((depth - rimWidth * 1.15f) / (rimWidth * 0.68f))
                    + 0.40f * (float) Math.exp(-depth / (rimWidth * 3.2f))
                            * smoothStep(0.0f, rimWidth, depth);
            final float direction = 0.34f + 0.66f * Math.min(1.0f,
                    (float) (near > 0 ? Math.pow(near, 1.6) : Math.pow(far, 1.2)));
            add(0xFFFFFFFF, mPalette.mRim * rim * direction);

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
        void addWarmLight(final int[] pixels, final int y, final int width, final int height) {
            final float warmth = (mIsLens ? mPalette.mLensWarmth : mPalette.mWarmth)[mStyle]
                    * (mIsPressed ? 1.3f : 1.0f);
            final float size = Math.min(mHalfWidth, mHalfHeight);
            final float centerX = width * 0.5f + mHalfWidth - size * 0.24f;
            final float centerY = height * 0.5f + mHalfHeight - size * 0.20f;
            final float radiusX = size * 0.74f;
            final float radiusY = size * 0.60f;
            final int from = Math.max(0, (int) (centerX - radiusX * 2.2f));
            if (warmth <= 0.0f || y < centerY - radiusY * 2.2f) {
                return;
            }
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
