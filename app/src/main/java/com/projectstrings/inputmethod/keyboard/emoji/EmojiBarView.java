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

package com.projectstrings.inputmethod.keyboard.emoji;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;

/** The bar below the emojis: back to the letters, the groups, and delete. */
final class EmojiBarView extends View {
    interface OnBarTouchListener {
        void onLettersClick();
        void onGroupClick(int group);
        void onDeletePressed();
        void onDeleteReleased();
    }

    // The width of the buttons at both ends in proportion to the width of a group.
    private static final float END_WEIGHT = 1.7f;
    private static final int LETTERS = -1;
    private static final int DELETE = -2;
    private static final int NONE = -3;
    private static final int INACTIVE_ALPHA = 150;

    private final String[] mGroupIcons;
    private final OnBarTouchListener mListener;
    private final Paint mActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mInactivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float mDensity;
    private final Drawable mButtonBackground;
    private Drawable mDeleteIcon;
    private String mLettersLabel = "";
    private int mActiveGroup;
    private int mPressedButton = NONE;

    EmojiBarView(final Context context, final String[] groupIcons, final int textColor,
            final int highlightColor, final Drawable buttonBackground,
            final OnBarTouchListener listener) {
        super(context);
        mGroupIcons = groupIcons;
        mListener = listener;
        mButtonBackground = buttonBackground;
        mDensity = getResources().getDisplayMetrics().density;
        mActivePaint.setTextAlign(Paint.Align.CENTER);
        mInactivePaint.setTextAlign(Paint.Align.CENTER);
        final ColorMatrix gray = new ColorMatrix();
        gray.setSaturation(0);
        mInactivePaint.setColorFilter(new ColorMatrixColorFilter(gray));
        mInactivePaint.setAlpha(INACTIVE_ALPHA);
        mLabelPaint.setTextAlign(Paint.Align.CENTER);
        mLabelPaint.setColor(textColor);
        mHighlightPaint.setColor(highlightColor);
    }

    void setButtons(final String lettersLabel, final Typeface typeface, final Drawable deleteIcon) {
        mLettersLabel = lettersLabel;
        mLabelPaint.setTypeface(typeface);
        mDeleteIcon = deleteIcon;
        invalidate();
    }

    void setActiveGroup(final int group) {
        if (group != mActiveGroup) {
            mActiveGroup = group;
            invalidate();
        }
    }

    private float getGroupWidth() {
        return getWidth() / (mGroupIcons.length + 2 * END_WEIGHT);
    }

    @Override
    protected void onDraw(final Canvas canvas) {
        final float groupWidth = getGroupWidth();
        final float endWidth = groupWidth * END_WEIGHT;
        final float centerY = getHeight() * 0.5f;

        drawButtonBackground(canvas, 0, endWidth, LETTERS);
        mLabelPaint.setTextSize(Math.min(getHeight() * 0.36f, 17 * mDensity));
        final float maxWidth = endWidth * 0.7f;
        final float labelWidth = mLabelPaint.measureText(mLettersLabel);
        if (labelWidth > maxWidth) {
            mLabelPaint.setTextSize(mLabelPaint.getTextSize() * maxWidth / labelWidth);
        }
        canvas.drawText(mLettersLabel, endWidth / 2, getBaseline(mLabelPaint, centerY), mLabelPaint);

        final float iconSize = Math.min(getHeight() * 0.44f, groupWidth * 0.66f);
        for (int i = 0; i < mGroupIcons.length; i++) {
            final float centerX = endWidth + (i + 0.5f) * groupWidth;
            if (i == mActiveGroup) {
                canvas.drawCircle(centerX, centerY,
                        Math.min(groupWidth * 0.5f, getHeight() * 0.42f), mHighlightPaint);
            }
            final Paint paint = i == mActiveGroup ? mActivePaint : mInactivePaint;
            paint.setTextSize(iconSize);
            canvas.drawText(mGroupIcons[i], centerX, getBaseline(paint, centerY), paint);
        }

        drawButtonBackground(canvas, getWidth() - endWidth, endWidth, DELETE);
        if (mDeleteIcon != null) {
            final float half = Math.min(getHeight() * 0.26f, endWidth * 0.3f);
            final float centerX = getWidth() - endWidth / 2;
            mDeleteIcon.setBounds(Math.round(centerX - half), Math.round(centerY - half),
                    Math.round(centerX + half), Math.round(centerY + half));
            mDeleteIcon.draw(canvas);
        }
    }

    private static float getBaseline(final Paint paint, final float centerY) {
        return centerY - (paint.ascent() + paint.descent()) / 2;
    }

    private void drawButtonBackground(final Canvas canvas, final float x, final float width,
            final int button) {
        final float margin = 4 * mDensity;
        final float height = Math.min(getHeight() - 2 * margin, 40 * mDensity);
        final float top = (getHeight() - height) / 2;
        if (mButtonBackground != null) {
            mButtonBackground.setState(mPressedButton == button
                    ? new int[] { android.R.attr.state_pressed } : new int[0]);
            mButtonBackground.setBounds(Math.round(x + margin), Math.round(top),
                    Math.round(x + width - margin), Math.round(top + height));
            mButtonBackground.draw(canvas);
        } else if (mPressedButton == button) {
            final float radius = 6 * mDensity;
            canvas.drawRoundRect(x + margin, top, x + width - margin, top + height,
                    radius, radius, mHighlightPaint);
        }
    }

    private int getButton(final float x) {
        final float groupWidth = getGroupWidth();
        final float groupX = x - groupWidth * END_WEIGHT;
        if (groupX < 0) {
            return LETTERS;
        }
        final int group = (int)(groupX / groupWidth);
        return group < mGroupIcons.length ? group : DELETE;
    }

    @Override
    public boolean onTouchEvent(final MotionEvent event) {
        switch (event.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
            mPressedButton = getButton(event.getX());
            if (mPressedButton == DELETE) {
                mListener.onDeletePressed();
            } else if (mPressedButton != LETTERS) {
                mListener.onGroupClick(mPressedButton);
            }
            break;
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
            final int button = mPressedButton;
            mPressedButton = NONE;
            if (button == DELETE) {
                mListener.onDeleteReleased();
            } else if (button == LETTERS && event.getActionMasked() == MotionEvent.ACTION_UP
                    && getButton(event.getX()) == LETTERS) {
                mListener.onLettersClick();
            }
            break;
        default:
            return true;
        }
        invalidate();
        return true;
    }
}
