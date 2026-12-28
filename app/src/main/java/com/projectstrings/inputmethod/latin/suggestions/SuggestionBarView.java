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

package com.projectstrings.inputmethod.latin.suggestions;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.keyboard.internal.GlassBackdrop;

import java.util.List;

/**
 * The strip above the keyboard with up to three words. The best one is in the middle. While there
 * are no words, it has icons that lead to the settings.
 */
public final class SuggestionBarView extends FrameLayout {
    interface OnSuggestionListener {
        void onSuggestionClick(int index);
        void onSettingsClick();
        void onAppearanceClick();
    }

    private static final int HEIGHT_DP = 42;
    private static final int HEIGHT_LANDSCAPE_DP = 36;
    private static final int DIVIDER_HEIGHT_DP = 20;
    private static final int DIVIDER_ALPHA = 60;
    private static final int TEXT_SIZE_SP = 17;
    private static final int ICON_WIDTH_DP = 52;
    private static final int ICON_SIZE_DP = 23;
    private static final int ICONS_MARGIN_DP = 6;
    /** The place of every suggestion, from the best one to the last one. */
    private static final int[] PLACES = { 1, 0, 2 };

    private final TextView[] mWordViews = new TextView[PLACES.length];
    private final View[] mDividers = new View[PLACES.length - 1];
    private final LinearLayout mWordsView;
    private final LinearLayout mIconsView;
    private final int mHeight;
    private OnSuggestionListener mListener;

    public SuggestionBarView(final Context context, final AttributeSet attrs) {
        super(context, attrs);
        final float density = getResources().getDisplayMetrics().density;
        mHeight = Math.round(density * (getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE ? HEIGHT_LANDSCAPE_DP : HEIGHT_DP));
        mWordsView = new LinearLayout(context);
        mWordsView.setGravity(Gravity.CENTER_VERTICAL);
        addView(mWordsView);
        mIconsView = new LinearLayout(context);
        final LayoutParams iconsParams =
                new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT);
        iconsParams.leftMargin = Math.round(ICONS_MARGIN_DP * density);
        addView(mIconsView, iconsParams);
        // Touches between the words must not reach the app.
        setClickable(true);
        setSoundEffectsEnabled(false);
        final TypedArray a = context.obtainStyledAttributes(new int[] {
                R.attr.functionalTextColor, R.attr.keyPressedBackgroundColor });
        final int textColor = a.getColor(0, Color.GRAY);
        final int pressedColor = a.getColor(1, Color.LTGRAY);
        a.recycle();

        final int padding = Math.round(6 * density);
        for (int place = 0; place < PLACES.length; place++) {
            if (place > 0) {
                final View divider = new View(context);
                divider.setBackgroundColor(Color.argb(DIVIDER_ALPHA, Color.red(textColor),
                        Color.green(textColor), Color.blue(textColor)));
                mWordsView.addView(divider, new LinearLayout.LayoutParams(Math.max(1, Math.round(density)),
                        Math.round(DIVIDER_HEIGHT_DP * density)));
                mDividers[place - 1] = divider;
            }
            final TextView view = new TextView(context);
            view.setTextColor(textColor);
            view.setTextSize(TEXT_SIZE_SP);
            view.setGravity(Gravity.CENTER);
            view.setSingleLine();
            view.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            view.setPadding(padding, 0, padding, 0);
            view.setBackground(createBackground(pressedColor, 8 * density));
            view.setSoundEffectsEnabled(false);
            mWordsView.addView(view,
                    new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1));
            mWordViews[place] = view;
        }
        for (int i = 0; i < PLACES.length; i++) {
            final int index = i;
            mWordViews[PLACES[i]].setOnClickListener(view -> mListener.onSuggestionClick(index));
        }
        addIcon(R.drawable.sym_keyboard_settings, R.string.toolbar_settings, pressedColor, density,
                view -> mListener.onSettingsClick());
        addIcon(R.drawable.sym_keyboard_appearance, R.string.toolbar_appearance, pressedColor,
                density, view -> mListener.onAppearanceClick());
        showWords(null, false);
    }

    private void addIcon(final int icon, final int description, final int pressedColor,
            final float density, final OnClickListener listener) {
        final ImageView view = new ImageView(getContext());
        view.setImageResource(icon);
        view.setContentDescription(getResources().getString(description));
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        final int horizontalPadding = Math.round((ICON_WIDTH_DP - ICON_SIZE_DP) * density / 2);
        final int verticalPadding = Math.round((mHeight - ICON_SIZE_DP * density) / 2);
        view.setPadding(horizontalPadding, verticalPadding, horizontalPadding, verticalPadding);
        view.setBackground(createBackground(pressedColor, 8 * density));
        view.setSoundEffectsEnabled(false);
        view.setOnClickListener(listener);
        mIconsView.addView(view, new LinearLayout.LayoutParams(
                Math.round(ICON_WIDTH_DP * density), LayoutParams.MATCH_PARENT));
    }

    private static Drawable createBackground(final int pressedColor, final float radius) {
        final GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(pressedColor);
        pressed.setCornerRadius(radius);
        final StateListDrawable background = new StateListDrawable();
        background.addState(new int[] { android.R.attr.state_pressed }, pressed);
        background.addState(new int[0], new ColorDrawable(Color.TRANSPARENT));
        return background;
    }

    void setListener(final OnSuggestionListener listener) {
        mListener = listener;
    }

    void setStyle(final int backgroundColor, final Typeface typeface) {
        GlassBackdrop.setBackground(this, backgroundColor, false /* isCovering */);
        for (final TextView view : mWordViews) {
            view.setTypeface(typeface);
        }
    }

    /**
     * @param words the best one first, or null to show the icons.
     * @param isFirstAutomatic whether the space key puts in the first word.
     */
    void showWords(final List<String> words, final boolean isFirstAutomatic) {
        final int count = words == null ? 0 : words.size();
        for (int i = 0; i < PLACES.length; i++) {
            final TextView view = mWordViews[PLACES[i]];
            view.setText(i < count ? words.get(i) : "");
            view.setVisibility(i < count ? VISIBLE : INVISIBLE);
            view.getPaint().setFakeBoldText(i == 0 && isFirstAutomatic);
        }
        mIconsView.setVisibility(count == 0 ? VISIBLE : GONE);
        mDividers[0].setVisibility(count > 1 ? VISIBLE : INVISIBLE);
        mDividers[1].setVisibility(count > 2 ? VISIBLE : INVISIBLE);
    }

    @Override
    protected void onMeasure(final int widthMeasureSpec, final int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec,
                MeasureSpec.makeMeasureSpec(mHeight, MeasureSpec.EXACTLY));
    }
}
