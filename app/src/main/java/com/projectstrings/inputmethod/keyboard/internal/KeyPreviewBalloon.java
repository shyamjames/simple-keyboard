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
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/**
 * A key preview that looks as if the key itself grows: the head with the large letter is above the
 * key, and a curved neck connects it with the key, which is covered.
 */
final class KeyPreviewBalloon extends Drawable {
    private static final float HEAD_EXTRA_WIDTH_RATIO = 0.42f;
    private static final float HEAD_EXTRA_WIDTH_MAX_DP = 15;
    private static final float HEAD_HEIGHT_RATIO = 1.12f;
    private static final float NECK_HEIGHT_RATIO = 0.3f;
    private static final float HEAD_RADIUS_DP = 10;
    private static final float KEY_RADIUS_DP = 5;
    /** Room for the shadow. */
    private static final float MARGIN_DP = 8;

    private final float mDensity;
    private final int mMargin;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();

    private int mHeadX;
    private int mHeadWidth;
    private int mHeadHeight;
    private int mNeckHeight;
    private int mKeyX;
    private int mKeyWidth;
    private int mKeyHeight;

    KeyPreviewBalloon(final int color, final float density) {
        mDensity = density;
        mMargin = Math.round(MARGIN_DP * density);
        mPaint.setColor(color);
        mPaint.setShadowLayer(3 * density, 0, density, 0x60000000);
    }

    /**
     * @param keyX the position of the key in the parent. The head stays inside of the parent.
     */
    void setGeometry(final int keyX, final int keyWidth, final int keyHeight,
            final int parentWidth) {
        final int extraWidth = Math.round(Math.min(
                keyWidth * HEAD_EXTRA_WIDTH_RATIO, HEAD_EXTRA_WIDTH_MAX_DP * mDensity));
        mKeyWidth = keyWidth;
        mKeyHeight = keyHeight;
        mHeadWidth = keyWidth + 2 * extraWidth;
        mHeadHeight = Math.round(keyHeight * HEAD_HEIGHT_RATIO);
        mNeckHeight = Math.round(keyHeight * NECK_HEIGHT_RATIO);
        int headX = keyX - extraWidth;
        if (headX < 0) {
            // There is no room on this side, so the head only grows to the other one.
            headX = keyX;
        } else if (parentWidth > 0 && headX + mHeadWidth > parentWidth) {
            headX = keyX + keyWidth - mHeadWidth;
        }
        mHeadX = mMargin;
        mKeyX = mMargin + keyX - headX;
        updatePath();
        invalidateSelf();
    }

    private void updatePath() {
        final float left = mHeadX;
        final float right = left + mHeadWidth;
        final float top = mMargin;
        final float headBottom = top + mHeadHeight;
        final float keyLeft = mKeyX;
        final float keyRight = keyLeft + mKeyWidth;
        final float keyTop = headBottom + mNeckHeight;
        final float keyBottom = keyTop + mKeyHeight;
        final float headRadius = HEAD_RADIUS_DP * mDensity;
        final float keyRadius = KEY_RADIUS_DP * mDensity;
        final float neckStart = headBottom - headRadius * 0.6f;
        final float neckEnd = keyTop + keyRadius;
        final float neckMiddle = (neckStart + neckEnd) / 2;

        mPath.rewind();
        mPath.moveTo(left + headRadius, top);
        mPath.lineTo(right - headRadius, top);
        mPath.quadTo(right, top, right, top + headRadius);
        mPath.lineTo(right, neckStart);
        mPath.cubicTo(right, neckMiddle, keyRight, neckMiddle, keyRight, neckEnd);
        mPath.lineTo(keyRight, keyBottom - keyRadius);
        mPath.quadTo(keyRight, keyBottom, keyRight - keyRadius, keyBottom);
        mPath.lineTo(keyLeft + keyRadius, keyBottom);
        mPath.quadTo(keyLeft, keyBottom, keyLeft, keyBottom - keyRadius);
        mPath.lineTo(keyLeft, neckEnd);
        mPath.cubicTo(keyLeft, neckMiddle, left, neckMiddle, left, neckStart);
        mPath.lineTo(left, top + headRadius);
        mPath.quadTo(left, top, left + headRadius, top);
        mPath.close();
    }

    int getMargin() {
        return mMargin;
    }

    int getHeadX() {
        return mHeadX;
    }

    int getHeadWidth() {
        return mHeadWidth;
    }

    int getHeadHeight() {
        return mHeadHeight;
    }

    int getNeckHeight() {
        return mNeckHeight;
    }

    /** @return the position of the key in the balloon. */
    int getKeyX() {
        return mKeyX;
    }

    int getKeyY() {
        return mMargin + mHeadHeight + mNeckHeight;
    }

    int getWidth() {
        return mHeadWidth + 2 * mMargin;
    }

    int getHeight() {
        return getKeyY() + mKeyHeight + mMargin;
    }

    @Override
    public void draw(final Canvas canvas) {
        canvas.drawPath(mPath, mPaint);
    }

    /** The label is scaled down if it is wider than this. */
    @Override
    public int getIntrinsicWidth() {
        return mHeadWidth;
    }

    @Override
    public void setAlpha(final int alpha) {}

    @Override
    public void setColorFilter(final ColorFilter colorFilter) {}

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
