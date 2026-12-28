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

package com.projectstrings.inputmethod.latin.settings;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.keyboard.KeyboardTheme;

import java.util.ArrayList;
import java.util.List;

/** The gallery of keyboard themes. */
public final class ThemeSettingsActivity extends SettingsScreen {
    /** Themes that belong together: name, first theme and its name, second theme and its name. */
    private static final int[][] FAMILIES = {
        {R.string.settings_theme_family_glass_drops,
            KeyboardTheme.THEME_ID_GLASS_DROPS, R.string.settings_theme_light,
            KeyboardTheme.THEME_ID_GLASS_DROPS_DARK, R.string.settings_theme_dark},
        {R.string.settings_theme_family_typewriter,
            KeyboardTheme.THEME_ID_TYPEWRITER, R.string.settings_theme_light,
            KeyboardTheme.THEME_ID_TYPEWRITER_DARK, R.string.settings_theme_dark},
        {R.string.settings_theme_family_ios,
            KeyboardTheme.THEME_ID_IOS, R.string.settings_theme_light,
            KeyboardTheme.THEME_ID_IOS_DARK, R.string.settings_theme_dark},
        {R.string.settings_theme_family_material,
            KeyboardTheme.THEME_ID_LIGHT, R.string.settings_theme_light,
            KeyboardTheme.THEME_ID_DARK, R.string.settings_theme_dark},
        {R.string.settings_theme_family_material_border,
            KeyboardTheme.THEME_ID_LIGHT_BORDER, R.string.settings_theme_light,
            KeyboardTheme.THEME_ID_DARK_BORDER, R.string.settings_theme_dark},
        {R.string.settings_theme_family_system,
            KeyboardTheme.THEME_ID_SYSTEM, R.string.settings_theme_plain,
            KeyboardTheme.THEME_ID_SYSTEM_BORDER, R.string.settings_theme_border},
    };

    private final List<View> mCards = new ArrayList<>();
    private KeyboardPreviewView mLargePreview;

    static String getThemeName(final Context context) {
        final Resources res = context.getResources();
        final int themeId = KeyboardTheme.getKeyboardTheme(context).mThemeId;
        final int[] ids = res.getIntArray(R.array.keyboard_theme_ids);
        final String[] names = res.getStringArray(R.array.keyboard_theme_names);
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] == themeId) {
                return names[i];
            }
        }
        return "";
    }

    @Override
    protected CharSequence getScreenTitle() {
        return getString(R.string.settings_screen_theme);
    }

    @Override
    protected void onCreateContent() {
        mCards.clear();
        mLargePreview = null;
        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT) {
            // The theme that is in use stays visible above the list.
            mLargePreview = new KeyboardPreviewView(this);
            final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = dp(8);
            getPinned().addView(mLargePreview, params);
        }
        for (final int[] family : FAMILIES) {
            final String familyName = getString(family[0]);
            addHeading(familyName);
            final LinearLayout row = new LinearLayout(this);
            row.setBaselineAligned(false);
            addCard(row, familyName, family[1], family[2]);
            row.addView(new View(this), new LinearLayout.LayoutParams(dp(6), 0));
            addCard(row, familyName, family[3], family[4]);
            getContent().addView(row);
        }
        showSelection();
    }

    private void addCard(final LinearLayout row, final String familyName, final int themeId,
            final int nameRes) {
        final View card = inflate(R.layout.settings_theme_card, row);
        final String name = getString(nameRes);
        ((TextView) card.findViewById(R.id.settings_theme_name)).setText(name);
        final KeyboardPreviewView preview = card.findViewById(R.id.settings_theme_preview);
        preview.setParams(KeyboardPreviewView.createParams(this, themeId));
        card.setTag(themeId);
        card.setContentDescription(familyName + ", " + name);
        card.setEnabled(!isRestricted(Settings.SCREEN_THEME));
        card.setOnClickListener(view -> selectTheme(themeId));
        card.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(final View host,
                    final AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(RadioButton.class.getName());
                info.setCheckable(true);
                info.setChecked(themeId == getSelectedThemeId());
            }
        });
        mCards.add(card);
        row.addView(card);
    }

    private int getSelectedThemeId() {
        return KeyboardTheme.getKeyboardTheme(getPrefs()).mThemeId;
    }

    private void selectTheme(final int themeId) {
        if (themeId == getSelectedThemeId()) {
            return;
        }
        KeyboardTheme.saveKeyboardThemeId(themeId, getPrefs());
        // The color was chosen for the previous theme.
        Settings.removeKeyboardColor(getPrefs());
        onSettingChanged();
        showSelection();
    }

    private void showSelection() {
        final int selectedThemeId = getSelectedThemeId();
        for (final View card : mCards) {
            final boolean isSelected = (int) card.getTag() == selectedThemeId;
            final GradientDrawable frame = new GradientDrawable();
            frame.setCornerRadius(dp(13));
            frame.setStroke(dp(3), isSelected ? getColor(R.color.settings_accent) : 0);
            card.findViewById(R.id.settings_theme_frame).setBackground(frame);
            card.findViewById(R.id.settings_theme_check).setVisibility(
                    isSelected ? View.VISIBLE : View.GONE);
        }
        if (mLargePreview != null) {
            mLargePreview.setParams(KeyboardPreviewView.createCurrentParams(this));
        }
    }
}
