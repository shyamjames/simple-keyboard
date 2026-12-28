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
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;

import com.projectstrings.inputmethod.R;

/**
 * Looks like a text field, but the text comes straight from the keyboard. A real text field would
 * take the focus away from the app.
 */
final class EmojiSearchField extends View {
    interface OnFieldTouchListener {
        /** Called for the field, or the arrow in it while a search is active. */
        void onFieldClick();
        void onClearClick();
    }

    private static final long CARET_BLINK_MILLIS = 530;
    private static final int HINT_ALPHA = 170;

    private final OnFieldTouchListener mListener;
    private final boolean mIsActive;
    private final float mDensity;
    private final TextPaint mTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBackgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final String mHint;
    private String mText = "";
    private boolean mIsCaretVisible = true;

    private final Runnable mCaretBlinker = new Runnable() {
        @Override
        public void run() {
            mIsCaretVisible = !mIsCaretVisible;
            invalidate();
            postDelayed(this, CARET_BLINK_MILLIS);
        }
    };

    /** @param isActive whether this field shows what is typed, or only starts the search. */
    EmojiSearchField(final Context context, final boolean isActive, final int textColor,
            final int fieldColor, final OnFieldTouchListener listener) {
        super(context);
        mListener = listener;
        mIsActive = isActive;
        mDensity = getResources().getDisplayMetrics().density;
        mTextPaint.setColor(textColor);
        mTextPaint.setTextSize(16 * mDensity);
        mLinePaint.setColor(textColor);
        mLinePaint.setStyle(Paint.Style.STROKE);
        mLinePaint.setStrokeCap(Paint.Cap.ROUND);
        mLinePaint.setStrokeJoin(Paint.Join.ROUND);
        mLinePaint.setStrokeWidth(2 * mDensity);
        mBackgroundPaint.setColor(fieldColor);
        mHint = getResources().getString(R.string.emoji_search_hint);
        setContentDescription(mHint);
    }

    void setText(final String text) {
        mText = text;
        if (mIsActive) {
            setContentDescription(text.isEmpty() ? mHint : text);
        }
        restartCaret();
        invalidate();
    }

    private void restartCaret() {
        removeCallbacks(mCaretBlinker);
        mIsCaretVisible = true;
        if (mIsActive && isShown()) {
            postDelayed(mCaretBlinker, CARET_BLINK_MILLIS);
        }
    }

    @Override
    protected void onVisibilityChanged(final View changedView, final int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        restartCaret();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(mCaretBlinker);
    }

    @Override
    protected void onDraw(final Canvas canvas) {
        final float height = getHeight();
        final float centerY = height / 2;
        canvas.drawRoundRect(0, 0, getWidth(), height, centerY, centerY, mBackgroundPaint);

        // The icon: an arrow back to the emojis, or a magnifier.
        final float unit = mDensity;
        final float iconX = 22 * unit;
        mPath.reset();
        if (mIsActive) {
            mPath.moveTo(iconX + 7 * unit, centerY);
            mPath.lineTo(iconX - 7 * unit, centerY);
            mPath.moveTo(iconX - 1.5f * unit, centerY - 5.5f * unit);
            mPath.lineTo(iconX - 7 * unit, centerY);
            mPath.lineTo(iconX - 1.5f * unit, centerY + 5.5f * unit);
        } else {
            mPath.addCircle(iconX - 1.5f * unit, centerY - 1.5f * unit, 5 * unit,
                    Path.Direction.CW);
            mPath.moveTo(iconX + 2.2f * unit, centerY + 2.2f * unit);
            mPath.lineTo(iconX + 7 * unit, centerY + 7 * unit);
        }
        canvas.drawPath(mPath, mLinePaint);

        final float textX = 42 * unit;
        final float textEnd = getWidth() - (mText.isEmpty() ? 16 : 44) * unit;
        final float baseline = centerY - (mTextPaint.ascent() + mTextPaint.descent()) / 2;
        float caretX = textX;
        if (mText.isEmpty()) {
            final int color = mTextPaint.getColor();
            mTextPaint.setAlpha(Color.alpha(color) * HINT_ALPHA / 255);
            canvas.drawText(TextUtils.ellipsize(mHint, mTextPaint, textEnd - textX,
                    TextUtils.TruncateAt.END).toString(),
                    textX + (mIsActive ? 4 * unit : 0), baseline, mTextPaint);
            mTextPaint.setColor(color);
        } else {
            // The end of the text is where the user types.
            final String text = TextUtils.ellipsize(mText, mTextPaint, textEnd - textX,
                    TextUtils.TruncateAt.START).toString();
            canvas.drawText(text, textX, baseline, mTextPaint);
            caretX += mTextPaint.measureText(text) + unit;
            final float clearX = getWidth() - 22 * unit;
            final float half = 4.5f * unit;
            canvas.drawLine(clearX - half, centerY - half, clearX + half, centerY + half,
                    mLinePaint);
            canvas.drawLine(clearX - half, centerY + half, clearX + half, centerY - half,
                    mLinePaint);
        }
        if (mIsActive && mIsCaretVisible) {
            canvas.drawLine(caretX, centerY - 9 * unit, caretX, centerY + 9 * unit, mLinePaint);
        }
    }

    @Override
    public boolean onTouchEvent(final MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_UP && event.getX() >= 0
                && event.getX() < getWidth() && event.getY() >= 0 && event.getY() < getHeight()) {
            if (!mText.isEmpty() && event.getX() > getWidth() - 44 * mDensity) {
                mListener.onClearClick();
            } else if (!mIsActive || event.getX() < 44 * mDensity) {
                performClick();
            }
        }
        return true;
    }

    @Override
    public boolean performClick() {
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED);
        mListener.onFieldClick();
        return true;
    }
}
