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
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import java.util.Collections;
import java.util.List;

/** One row of emojis. */
final class EmojiRowView extends View {
    interface OnEmojiClickListener {
        void onEmojiClick(String emoji);
    }

    private static final int NO_CELL = -1;
    private static final float TEXT_RATIO = 0.62f;
    private static final float HIGHLIGHT_RADIUS_RATIO = 0.18f;

    private final OnEmojiClickListener mListener;
    private final int mColumns;
    private final int mRowHeight;
    private final Paint mTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private List<String> mEmojis = Collections.emptyList();
    private int mPressedCell = NO_CELL;

    EmojiRowView(final Context context, final int columns, final int rowHeight,
            final int highlightColor, final OnEmojiClickListener listener) {
        super(context);
        mColumns = columns;
        mRowHeight = rowHeight;
        mListener = listener;
        mTextPaint.setTextAlign(Paint.Align.CENTER);
        mTextPaint.setTextSize(rowHeight * TEXT_RATIO);
        mHighlightPaint.setColor(highlightColor);
    }

    void setEmojis(final List<String> emojis) {
        mEmojis = emojis;
        mPressedCell = NO_CELL;
        invalidate();
    }

    @Override
    protected void onMeasure(final int widthMeasureSpec, final int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), mRowHeight);
    }

    @Override
    protected void onDraw(final Canvas canvas) {
        final float cellWidth = (float)getWidth() / mColumns;
        if (mPressedCell != NO_CELL) {
            final float radius = mRowHeight * HIGHLIGHT_RADIUS_RATIO;
            canvas.drawRoundRect(mPressedCell * cellWidth, 0, (mPressedCell + 1) * cellWidth,
                    mRowHeight, radius, radius, mHighlightPaint);
        }
        final float baseline = (mRowHeight - mTextPaint.ascent() - mTextPaint.descent()) / 2;
        for (int i = 0; i < mEmojis.size(); i++) {
            canvas.drawText(mEmojis.get(i), (i + 0.5f) * cellWidth, baseline, mTextPaint);
        }
    }

    private int getCell(final MotionEvent event) {
        final int cell = (int)(event.getX() * mColumns / getWidth());
        return event.getX() >= 0 && event.getY() >= 0 && event.getY() < getHeight()
                && cell < mEmojis.size() ? cell : NO_CELL;
    }

    private void setPressedCell(final int cell) {
        if (cell != mPressedCell) {
            mPressedCell = cell;
            invalidate();
        }
    }

    @Override
    public boolean onTouchEvent(final MotionEvent event) {
        switch (event.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
            setPressedCell(getCell(event));
            return mPressedCell != NO_CELL;
        case MotionEvent.ACTION_MOVE:
            if (getCell(event) != mPressedCell) {
                setPressedCell(NO_CELL);
            }
            return true;
        case MotionEvent.ACTION_UP:
            final int cell = mPressedCell;
            setPressedCell(NO_CELL);
            if (cell != NO_CELL && cell == getCell(event)) {
                mListener.onEmojiClick(mEmojis.get(cell));
            }
            return true;
        case MotionEvent.ACTION_CANCEL:
            // The finger scrolls the list.
            setPressedCell(NO_CELL);
            return true;
        }
        return false;
    }
}
