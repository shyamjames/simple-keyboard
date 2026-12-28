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
import android.content.res.TypedArray;
import android.graphics.Color;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.keyboard.Key;
import com.projectstrings.inputmethod.keyboard.Keyboard;
import com.projectstrings.inputmethod.keyboard.KeyboardActionListener;
import com.projectstrings.inputmethod.keyboard.MainKeyboardView;
import com.projectstrings.inputmethod.keyboard.internal.GlassBackdrop;
import com.projectstrings.inputmethod.latin.common.Constants;

/**
 * The emoji panel. It lies on top of the keyboard and is exactly as large, so that the window
 * doesn't move when the panel opens.
 */
public final class EmojiPanelView extends LinearLayout
        implements EmojiRowView.OnEmojiClickListener, EmojiBarView.OnBarTouchListener,
        EmojiSearchField.OnFieldTouchListener {
    /** The recently used emojis, and then the groups of {@link EmojiList}. */
    private static final String[] GROUP_ICONS = {
        "\uD83D\uDD52", "\uD83D\uDE00", "\uD83D\uDC3B", "\uD83C\uDF54", "\u26BD",
        "\uD83D\uDE97", "\uD83D\uDCA1", "\uD83D\uDD23", "\uD83C\uDFC1",
    };
    private static final int CELL_SIZE_DP = 44;
    private static final int ROW_HEIGHT_DP = 43;
    private static final int GROUP_GAP_DP = 12;
    private static final int SEARCH_HEIGHT_DP = 36;
    private static final int SEARCH_MARGIN_DP = 8;
    private static final float BAR_HEIGHT_RATIO = 0.19f;
    private static final int DELETE_REPEAT_START_TIMEOUT = 400;
    private static final int DELETE_REPEAT_INTERVAL = 50;

    private final EmojiList mEmojiList;
    private final ListView mListView;
    private final EmojiBarView mBarView;
    private final RowAdapter mAdapter = new RowAdapter();
    private final int mHighlightColor;
    private final float mDensity;

    private KeyboardActionListener mListener = KeyboardActionListener.EMPTY_LISTENER;
    private MainKeyboardView mKeyboardView;
    private View mSuggestionBar;
    private Runnable mOnClose;
    private Runnable mOnSearch;
    private int mDeleteCount;

    /** An empty list is the gap between two groups. */
    private final List<List<String>> mRows = new ArrayList<>();
    private final List<Integer> mRowGroups = new ArrayList<>();
    private int mColumns = 1;

    private final Runnable mDeleteRepeater = new Runnable() {
        @Override
        public void run() {
            delete();
            postDelayed(this, DELETE_REPEAT_INTERVAL);
        }
    };

    public EmojiPanelView(final Context context, final AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        // Touches between the emojis must not reach the keyboard below.
        setClickable(true);
        setSoundEffectsEnabled(false);
        mDensity = getResources().getDisplayMetrics().density;
        mEmojiList = new EmojiList(context);

        final TypedArray a = context.obtainStyledAttributes(new int[] {
                R.attr.functionalTextColor, R.attr.keyPressedBackgroundColor,
                R.attr.emojiButtonBackground });
        final int textColor = a.getColor(0, Color.GRAY);
        mHighlightColor = a.getColor(1, Color.LTGRAY);
        mBarView = new EmojiBarView(context, GROUP_ICONS, textColor, mHighlightColor,
                a.getDrawable(2), this);
        a.recycle();

        mListView = new ListView(context);
        mListView.setDivider(null);
        mListView.setSelector(android.R.color.transparent);
        mListView.setOverScrollMode(OVER_SCROLL_NEVER);
        mListView.setVerticalScrollBarEnabled(false);
        mListView.setAdapter(mAdapter);
        mListView.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(final AbsListView view, final int state) {}

            @Override
            public void onScroll(final AbsListView view, final int first, final int visible,
                    final int total) {
                if (first < mRowGroups.size()) {
                    mBarView.setActiveGroup(mRowGroups.get(first));
                }
            }
        });
        final LayoutParams searchParams = new LayoutParams(LayoutParams.MATCH_PARENT,
                Math.round(SEARCH_HEIGHT_DP * mDensity));
        final int margin = Math.round(SEARCH_MARGIN_DP * mDensity);
        searchParams.setMargins(margin, margin, margin, margin / 2);
        addView(new EmojiSearchField(context, false /* isActive */, textColor, mHighlightColor,
                this), searchParams);
        addView(mListView, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        addView(mBarView, new LayoutParams(LayoutParams.MATCH_PARENT, 0));
    }

    /** @param suggestionBar the strip above the keyboard, which the panel covers too. */
    public void initialize(final MainKeyboardView keyboardView, final View suggestionBar,
            final KeyboardActionListener listener, final Runnable onClose,
            final Runnable onSearch) {
        mKeyboardView = keyboardView;
        mSuggestionBar = suggestionBar;
        mListener = listener;
        mOnClose = onClose;
        mOnSearch = onSearch;
    }

    EmojiList getEmojiList() {
        return mEmojiList;
    }

    public boolean isOpen() {
        return getVisibility() == VISIBLE;
    }

    public void open(final int backgroundColor, final String lettersLabel) {
        GlassBackdrop.setBackground(this, backgroundColor, true /* isCovering */);
        final Keyboard keyboard = mKeyboardView.getKeyboard();
        final Key deleteKey = keyboard.getKey(Constants.CODE_DELETE);
        mBarView.setButtons(lettersLabel, mKeyboardView.getLabelTypeface(),
                deleteKey == null ? null
                        : deleteKey.getIcon(keyboard.mIconsSet, Constants.Color.ALPHA_OPAQUE));
        EmojiSearch.preload(getContext());
        updateRows(mKeyboardView.getWidth());
        mListView.setSelection(0);
        setVisibility(VISIBLE);
    }

    public void close() {
        onDeleteReleased();
        mEmojiList.saveRecents();
        setVisibility(GONE);
    }

    private void updateRows(final int width) {
        mColumns = Math.max(1, Math.round(width / (CELL_SIZE_DP * mDensity)));
        mRows.clear();
        mRowGroups.clear();
        addGroup(mEmojiList.getRecents(), 0);
        final List<List<String>> groups = EmojiList.getGroups(getContext());
        for (int i = 0; i < groups.size(); i++) {
            addGroup(groups.get(i), i + 1);
        }
        // The rows have a fixed number of columns, so the old ones can't be used again.
        mListView.setAdapter(mAdapter);
    }

    private void addGroup(final List<String> emojis, final int group) {
        if (emojis.isEmpty()) {
            return;
        }
        if (!mRows.isEmpty()) {
            mRows.add(Collections.<String>emptyList());
            mRowGroups.add(group);
        }
        for (int i = 0; i < emojis.size(); i += mColumns) {
            mRows.add(emojis.subList(i, Math.min(i + mColumns, emojis.size())));
            mRowGroups.add(group);
        }
    }

    @Override
    protected void onMeasure(final int widthMeasureSpec, final int heightMeasureSpec) {
        // The keyboard is the first child of the parent, so it has been measured already.
        final int height = mKeyboardView.getMeasuredHeight();
        // This is the room for the navigation bar.
        final int bottomPadding = mKeyboardView.getPaddingBottom();
        setPadding(0, 0, 0, bottomPadding);
        mBarView.getLayoutParams().height = Math.round((height - bottomPadding) * BAR_HEIGHT_RATIO);
        final int suggestionBarHeight =
                mSuggestionBar.getVisibility() == GONE ? 0 : mSuggestionBar.getMeasuredHeight();
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(
                height + suggestionBarHeight, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onSizeChanged(final int width, final int height, final int oldWidth,
            final int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (oldWidth != 0 && width != oldWidth) {
            post(() -> updateRows(width));
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(mDeleteRepeater);
        mEmojiList.saveRecents();
    }

    @Override
    public void onEmojiClick(final String emoji) {
        mListener.onPressKey(emoji.codePointAt(0), 0 /* repeatCount */, true /* isSinglePointer */);
        mListener.onTextInput(emoji);
        // The new order is shown when the panel opens again, the emojis shouldn't move now.
        mEmojiList.addRecent(emoji);
    }

    private void playKeyFeedback() {
        mListener.onPressKey(Constants.CODE_EMOJI, 0 /* repeatCount */, true /* isSinglePointer */);
        mListener.onReleaseKey(Constants.CODE_EMOJI, false /* withSliding */);
    }

    @Override
    public void onLettersClick() {
        playKeyFeedback();
        mOnClose.run();
    }

    @Override
    public void onFieldClick() {
        playKeyFeedback();
        mOnSearch.run();
    }

    @Override
    public void onClearClick() {
        // This field is always empty.
    }

    @Override
    public void onGroupClick(final int group) {
        final int row = mRowGroups.indexOf(group);
        if (row >= 0) {
            // Skip the gap above the group.
            mListView.setSelection(mRows.get(row).isEmpty() ? row + 1 : row);
            mBarView.setActiveGroup(group);
        }
    }

    @Override
    public void onDeletePressed() {
        mDeleteCount = 0;
        delete();
        postDelayed(mDeleteRepeater, DELETE_REPEAT_START_TIMEOUT);
    }

    private void delete() {
        mListener.onPressKey(Constants.CODE_DELETE, mDeleteCount, true /* isSinglePointer */);
        mListener.onCodeInput(Constants.CODE_DELETE, Constants.NOT_A_COORDINATE,
                Constants.NOT_A_COORDINATE, mDeleteCount > 0 /* isKeyRepeat */);
        mDeleteCount++;
    }

    @Override
    public void onDeleteReleased() {
        removeCallbacks(mDeleteRepeater);
        if (mDeleteCount > 0) {
            mListener.onReleaseKey(Constants.CODE_DELETE, false /* withSliding */);
            mDeleteCount = 0;
        }
    }

    private final class RowAdapter extends BaseAdapter {
        private static final int TYPE_GAP = 0;
        private static final int TYPE_EMOJIS = 1;

        @Override
        public int getCount() {
            return mRows.size();
        }

        @Override
        public Object getItem(final int position) {
            return mRows.get(position);
        }

        @Override
        public long getItemId(final int position) {
            return position;
        }

        @Override
        public int getViewTypeCount() {
            return 2;
        }

        @Override
        public int getItemViewType(final int position) {
            return mRows.get(position).isEmpty() ? TYPE_GAP : TYPE_EMOJIS;
        }

        @Override
        public boolean isEnabled(final int position) {
            return false;
        }

        @Override
        public View getView(final int position, final View convertView, final ViewGroup parent) {
            if (getItemViewType(position) == TYPE_GAP) {
                if (convertView != null) {
                    return convertView;
                }
                final View gap = new View(getContext());
                gap.setLayoutParams(new AbsListView.LayoutParams(
                        AbsListView.LayoutParams.MATCH_PARENT, Math.round(GROUP_GAP_DP * mDensity)));
                return gap;
            }
            final EmojiRowView rowView = convertView != null ? (EmojiRowView)convertView
                    : new EmojiRowView(getContext(), mColumns, Math.round(ROW_HEIGHT_DP * mDensity),
                            mHighlightColor, EmojiPanelView.this);
            rowView.setEmojis(mRows.get(position));
            return rowView;
        }
    }
}
