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
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.keyboard.internal.GlassBackdrop;

import java.util.List;

/** The strip above the letters while an emoji is searched: the results and the search text. */
public final class EmojiSearchView extends LinearLayout
        implements EmojiSearchField.OnFieldTouchListener {
    public interface OnSearchListener {
        void onEmojiFound(String emoji);
        void onSearchClosed();
    }

    private static final int FIELD_HEIGHT_DP = 40;
    private static final int RESULT_SIZE_DP = 48;
    private static final int MARGIN_DP = 8;
    private static final int MAX_QUERY_LENGTH = 40;

    private final float mDensity;
    private final int mHighlightColor;
    private final EmojiSearchField mField;
    private final HorizontalScrollView mScrollView;
    private final LinearLayout mResultsParent;
    private final TextView mEmptyView;
    private EmojiPanelView mPanel;
    private OnSearchListener mListener;
    private String mQuery = "";
    private List<String> mResults;

    public EmojiSearchView(final Context context, final AttributeSet attrs) {
        super(context, attrs);
        mDensity = getResources().getDisplayMetrics().density;
        // Touches beside the results must not reach the app.
        setClickable(true);
        setSoundEffectsEnabled(false);
        final TypedArray a = context.obtainStyledAttributes(new int[] {
                R.attr.functionalTextColor, R.attr.keyPressedBackgroundColor });
        final int textColor = a.getColor(0, Color.GRAY);
        mHighlightColor = a.getColor(1, Color.LTGRAY);
        a.recycle();

        mResultsParent = new LinearLayout(context);
        mScrollView = new HorizontalScrollView(context);
        mScrollView.setHorizontalScrollBarEnabled(false);
        mScrollView.addView(mResultsParent);
        mEmptyView = new TextView(context);
        mEmptyView.setText(R.string.emoji_search_empty);
        mEmptyView.setTextColor(textColor);
        mEmptyView.setTextSize(15);
        mEmptyView.setGravity(Gravity.CENTER);
        final FrameLayout results = new FrameLayout(context);
        results.addView(mScrollView);
        results.addView(mEmptyView);
        mField = new EmojiSearchField(context, true /* isActive */, textColor, mHighlightColor,
                this);

        final int margin = dp(MARGIN_DP);
        final boolean isLandscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        if (isLandscape) {
            // There is little height, but enough width for both.
            setOrientation(HORIZONTAL);
            final LayoutParams fieldParams = new LayoutParams(0, dp(FIELD_HEIGHT_DP), 2);
            fieldParams.setMargins(margin, dp(4), margin, dp(4));
            addView(mField, fieldParams);
            addView(results, new LayoutParams(0, dp(RESULT_SIZE_DP), 3));
        } else {
            setOrientation(VERTICAL);
            final LayoutParams resultParams =
                    new LayoutParams(LayoutParams.MATCH_PARENT, dp(RESULT_SIZE_DP));
            resultParams.topMargin = dp(4);
            addView(results, resultParams);
            final LayoutParams fieldParams =
                    new LayoutParams(LayoutParams.MATCH_PARENT, dp(FIELD_HEIGHT_DP));
            fieldParams.setMargins(margin, dp(2), margin, dp(6));
            addView(mField, fieldParams);
        }
    }

    private int dp(final int dp) {
        return Math.round(dp * mDensity);
    }

    public void initialize(final EmojiPanelView panel, final OnSearchListener listener) {
        mPanel = panel;
        mListener = listener;
    }

    public boolean isOpen() {
        return getVisibility() == VISIBLE;
    }

    public void open(final int backgroundColor) {
        GlassBackdrop.setBackground(this, backgroundColor, false /* isCovering */);
        setVisibility(VISIBLE);
        setQuery("");
    }

    public void close() {
        mPanel.getEmojiList().saveRecents();
        setVisibility(GONE);
    }

    /** Adds what was typed to the search text. */
    public void append(final String text) {
        if (mQuery.length() + text.length() <= MAX_QUERY_LENGTH) {
            setQuery(mQuery + text);
        }
    }

    public void deleteLast() {
        if (!mQuery.isEmpty()) {
            setQuery(mQuery.substring(0, mQuery.offsetByCodePoints(mQuery.length(), -1)));
        }
    }

    /** Types the best result. */
    public void pickFirst() {
        if (!mQuery.isEmpty() && !mResults.isEmpty()) {
            onEmojiClick(mResults.get(0));
        }
    }

    private void setQuery(final String query) {
        mQuery = query;
        mField.setText(query);
        final EmojiList emojiList = mPanel.getEmojiList();
        if (EmojiSearch.simplify(query).isEmpty()) {
            mResults = emojiList.getRecents();
            if (mResults.isEmpty()) {
                mResults = EmojiList.getGroups(getContext()).get(0);
            }
            mResults = mResults.subList(0, Math.min(mResults.size(), 40));
        } else {
            mResults = EmojiSearch.find(getContext(), query,
                    EmojiList.getAvailable(getContext()));
        }
        showResults();
    }

    private void showResults() {
        mResultsParent.removeAllViews();
        if (!mResults.isEmpty()) {
            final int size = dp(RESULT_SIZE_DP);
            final EmojiRowView row = new EmojiRowView(getContext(), mResults.size(), size,
                    mHighlightColor, this::onEmojiClick);
            row.setEmojis(mResults);
            mResultsParent.addView(row, new LayoutParams(mResults.size() * size, size));
        }
        mScrollView.scrollTo(0, 0);
        mEmptyView.setVisibility(mResults.isEmpty() ? VISIBLE : GONE);
    }

    private void onEmojiClick(final String emoji) {
        mPanel.getEmojiList().addRecent(emoji);
        mListener.onEmojiFound(emoji);
    }

    @Override
    public void onFieldClick() {
        mListener.onSearchClosed();
    }

    @Override
    public void onClearClick() {
        setQuery("");
    }
}
