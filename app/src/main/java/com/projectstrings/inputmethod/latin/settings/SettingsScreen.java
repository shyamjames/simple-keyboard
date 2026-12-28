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

import android.app.Activity;
import android.app.backup.BackupManager;
import android.content.SharedPreferences;
import android.graphics.Insets;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.compat.PreferenceManagerCompat;
import com.projectstrings.inputmethod.latin.RichInputMethodManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Base of all settings screens: a title, an optional part that stays in place, and a scrolling
 * list of groups of rows.
 */
abstract class SettingsScreen extends Activity {
    private static final int MARGIN_DP = 16;
    private static final int MAX_CONTENT_WIDTH_DP = 640;
    private static final float DISABLED_ALPHA = 0.4f;

    /** Reads and writes the setting behind a slider. */
    interface SliderValue {
        int read();
        int readDefault();
        void write(int value);
        void writeDefault();
        String getText(int value);
        /** Called while the slider moves. */
        default void onPreview(final int value) {}
        /** Called when the slider is released. */
        default void onReleased(final int value) {}
    }

    private SharedPreferences mPrefs;
    private Set<String> mRestrictions = Collections.emptySet();
    private LinearLayout mContent;
    private FrameLayout mPinned;
    private final List<Runnable> mEnabledUpdaters = new ArrayList<>();

    /** Adds the rows. Called each time the screen comes to the front. */
    protected abstract void onCreateContent();

    /** @return the title next to the back button, or null for a screen without them. */
    protected abstract CharSequence getScreenTitle();

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        RichInputMethodManager.init(this);
        mPrefs = PreferenceManagerCompat.getDeviceSharedPreferences(this);
        setContentView(R.layout.settings_page);
        mContent = findViewById(R.id.settings_content);
        mPinned = findViewById(R.id.settings_pinned);
        final CharSequence title = getScreenTitle();
        if (title == null) {
            findViewById(R.id.settings_toolbar).setVisibility(View.GONE);
        } else {
            setTitle(title);
            final TextView titleView = findViewById(R.id.settings_title);
            titleView.setText(title);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                titleView.setAccessibilityHeading(true);
            }
            findViewById(R.id.settings_back).setOnClickListener(view -> finish());
        }
        final int margin = getSideMargin();
        mContent.setPadding(margin, dp(8), margin, dp(32));
        mPinned.setPadding(margin, 0, margin, 0);
        applyInsets();
    }

    private void applyInsets() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return;
        }
        getWindow().setDecorFitsSystemWindows(false);
        findViewById(R.id.settings_root).setOnApplyWindowInsetsListener((view, windowInsets) -> {
            final Insets bars = windowInsets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout());
            final Insets ime = windowInsets.getInsets(WindowInsets.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, ime.bottom);
            // The list scrolls behind the navigation bar.
            findViewById(R.id.settings_scroll).setPadding(
                    0, 0, 0, ime.bottom > 0 ? 0 : bars.bottom);
            return WindowInsets.CONSUMED;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        rebuild();
    }

    protected final void rebuild() {
        final Set<String> restrictions =
                mPrefs.getStringSet(Settings.ACTIVE_RESTRICTIONS, null);
        mRestrictions = restrictions == null ? Collections.emptySet() : restrictions;
        mEnabledUpdaters.clear();
        mContent.removeAllViews();
        mPinned.removeAllViews();
        onCreateContent();
        updateEnabled();
    }

    protected final SharedPreferences getPrefs() {
        return mPrefs;
    }

    /** Has to be called after each change of a setting. */
    protected final void onSettingChanged() {
        new BackupManager(this).dataChanged();
    }

    /** @return true if the setting is fixed by the administrator of the device. */
    protected final boolean isRestricted(final String key) {
        return mRestrictions.contains(key);
    }

    protected final int dp(final float dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    /** @return the margin beside the content, which keeps it from getting too wide. */
    protected final int getSideMargin() {
        final int screenWidthDp = getResources().getConfiguration().screenWidthDp;
        return dp(Math.max(MARGIN_DP, (screenWidthDp - MAX_CONTENT_WIDTH_DP) / 2f));
    }

    protected final LinearLayout getContent() {
        return mContent;
    }

    protected final FrameLayout getPinned() {
        return mPinned;
    }

    protected final View inflate(final int layout, final ViewGroup parent) {
        return LayoutInflater.from(this).inflate(layout, parent, false);
    }

    protected final TextView addHeading(final CharSequence text) {
        final TextView heading = new TextView(this);
        heading.setText(text);
        heading.setTextSize(14);
        heading.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        heading.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        heading.setTextColor(getColor(R.color.settings_accent));
        heading.setPadding(dp(16), dp(mContent.getChildCount() == 0 ? 8 : 24), dp(16), dp(8));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            heading.setAccessibilityHeading(true);
        }
        mContent.addView(heading);
        return heading;
    }

    /** Adds a group of rows with rounded corners. */
    protected final LinearLayout addGroup() {
        final LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        final GradientDrawable gap = new GradientDrawable();
        gap.setSize(0, dp(2));
        gap.setColor(0);
        group.setDividerDrawable(gap);
        group.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        final float radius = dp(24);
        group.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(final View view, final Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        group.setClipToOutline(true);
        final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (mContent.getChildCount() > 0
                && !(mContent.getChildAt(mContent.getChildCount() - 1) instanceof TextView)) {
            params.topMargin = dp(16);
        }
        mContent.addView(group, params);
        return group;
    }

    protected final LinearLayout addGroup(final int titleRes) {
        addHeading(getString(titleRes));
        return addGroup();
    }

    /** Adds a row. The icon and the listener can be 0 and null, and the summary as well. */
    protected final View addRow(final LinearLayout group, final int icon, final CharSequence title,
            final CharSequence summary, final View.OnClickListener listener) {
        final View row = inflate(R.layout.settings_row, group);
        final ImageView iconView = row.findViewById(R.id.settings_row_icon);
        if (icon == 0) {
            iconView.setVisibility(View.GONE);
        } else {
            iconView.setImageResource(icon);
        }
        ((TextView) row.findViewById(R.id.settings_row_title)).setText(title);
        final TextView summaryView = row.findViewById(R.id.settings_row_summary);
        summaryView.setText(summary);
        summaryView.setVisibility(summary == null ? View.GONE : View.VISIBLE);
        if (listener == null) {
            row.setBackground(new ColorDrawable(getColor(R.color.settings_card)));
        } else {
            row.setOnClickListener(listener);
        }
        group.addView(row);
        return row;
    }

    protected final void setRowEnabled(final View row, final boolean isEnabled) {
        row.setEnabled(isEnabled);
        for (int i = 0; i < ((ViewGroup) row).getChildCount(); i++) {
            ((ViewGroup) row).getChildAt(i).setAlpha(isEnabled ? 1 : DISABLED_ALPHA);
        }
    }

    interface OnCheckedListener {
        /** @return whether the change was accepted. */
        boolean onChecked(boolean isChecked);
    }

    protected final View addSwitchRow(final LinearLayout group, final CharSequence title,
            final CharSequence summary, final boolean isChecked, final OnCheckedListener listener) {
        final View row = addRow(group, 0, title, summary, null);
        row.setBackgroundResource(R.drawable.settings_row);
        final Switch switchView = row.findViewById(R.id.settings_row_switch);
        switchView.setVisibility(View.VISIBLE);
        switchView.setChecked(isChecked);
        // The state belongs to the setting, not to the view.
        switchView.setSaveEnabled(false);
        row.setOnClickListener(view -> {
            final boolean isCheckedNow = !switchView.isChecked();
            if (listener.onChecked(isCheckedNow)) {
                switchView.setChecked(isCheckedNow);
            }
        });
        row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(final View host,
                    final AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Switch.class.getName());
                info.setCheckable(true);
                info.setChecked(switchView.isChecked());
            }
        });
        return row;
    }

    /**
     * Adds a switch for a setting.
     * @param dependency the key of the switch that has to be on, or null.
     */
    protected final void addSwitch(final LinearLayout group, final String key, final int titleRes,
            final int summaryRes, final boolean defaultValue, final String dependency,
            final boolean dependencyDefault) {
        final View row = addSwitchRow(group, getString(titleRes),
                summaryRes == 0 ? null : getString(summaryRes),
                mPrefs.getBoolean(key, defaultValue), isChecked -> {
                    mPrefs.edit().putBoolean(key, isChecked).apply();
                    onSettingChanged();
                    updateEnabled();
                    return true;
                });
        mEnabledUpdaters.add(() -> setRowEnabled(row, !isRestricted(key)
                && (dependency == null || mPrefs.getBoolean(dependency, dependencyDefault))));
    }

    protected final void addSwitch(final LinearLayout group, final String key, final int titleRes,
            final int summaryRes, final boolean defaultValue) {
        addSwitch(group, key, titleRes, summaryRes, defaultValue, null, false);
    }

    private void updateEnabled() {
        for (final Runnable updater : mEnabledUpdaters) {
            updater.run();
        }
    }

    /** Adds a slider for a setting. The dependency is the same as for a switch. */
    protected final void addSlider(final LinearLayout group, final String key, final int titleRes,
            final int min, final int max, final int step, final SliderValue value,
            final String dependency, final boolean dependencyDefault) {
        final View row = inflate(R.layout.settings_slider_row, group);
        final TextView titleView = row.findViewById(R.id.settings_slider_title);
        final TextView valueView = row.findViewById(R.id.settings_slider_value);
        final View resetView = row.findViewById(R.id.settings_slider_reset);
        final SeekBar bar = row.findViewById(R.id.settings_slider_bar);
        titleView.setText(titleRes);
        bar.setContentDescription(getString(titleRes));
        bar.setSaveEnabled(false);
        bar.setMax((max - min) / step);
        bar.setKeyProgressIncrement(1);
        final Runnable showValue = () -> {
            final int current = value.read();
            valueView.setText(value.getText(current));
            resetView.setVisibility(
                    current == value.readDefault() ? View.INVISIBLE : View.VISIBLE);
            bar.setProgress(Math.round((float) (current - min) / step));
        };
        showValue.run();
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private boolean mIsTracking;

            @Override
            public void onProgressChanged(final SeekBar seekBar, final int progress,
                    final boolean fromUser) {
                if (!fromUser) {
                    return;
                }
                final int newValue = min + progress * step;
                valueView.setText(value.getText(newValue));
                value.onPreview(newValue);
                if (!mIsTracking) {
                    // Changed with the keyboard or an accessibility service.
                    save(newValue);
                }
            }

            @Override
            public void onStartTrackingTouch(final SeekBar seekBar) {
                mIsTracking = true;
            }

            @Override
            public void onStopTrackingTouch(final SeekBar seekBar) {
                mIsTracking = false;
                final int newValue = min + seekBar.getProgress() * step;
                save(newValue);
                value.onReleased(newValue);
            }

            private void save(final int newValue) {
                value.write(newValue);
                onSettingChanged();
                showValue.run();
            }
        });
        resetView.setOnClickListener(view -> {
            value.writeDefault();
            onSettingChanged();
            showValue.run();
            value.onPreview(value.read());
        });
        resetView.setContentDescription(getString(titleRes) + ", "
                + getString(R.string.button_default));
        group.addView(row);
        mEnabledUpdaters.add(() -> {
            final boolean isEnabled = !isRestricted(key)
                    && (dependency == null || mPrefs.getBoolean(dependency, dependencyDefault));
            setRowEnabled(row, isEnabled);
            bar.setEnabled(isEnabled);
            resetView.setEnabled(isEnabled);
        });
    }

    /** Adds a small text below a group. */
    protected final void addNote(final CharSequence text) {
        final TextView note = new TextView(this);
        note.setText(text);
        note.setTextSize(13);
        note.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        note.setTextColor(getColor(R.color.settings_text_secondary));
        note.setPadding(dp(16), dp(12), dp(16), 0);
        mContent.addView(note);
    }
}
