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

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.keyboard.KeyboardPreview;
import com.projectstrings.inputmethod.keyboard.KeyboardTheme;
import com.projectstrings.inputmethod.keyboard.internal.GlassBackdrop;
import com.projectstrings.inputmethod.latin.utils.ResourceUtils;

import java.io.IOException;
import java.util.Locale;
import java.util.function.IntConsumer;

/** Theme, size and color of the keyboard, with a preview that follows the sliders. */
public final class AppearanceSettingsActivity extends SettingsScreen {
    private static final String TAG = AppearanceSettingsActivity.class.getSimpleName();
    private static final int REQUEST_PHOTO = 1;
    private static final float PERCENT = 100f;
    /** Width of the preview in proportion to the screen. */
    private static final float PREVIEW_SCALE = 0.62f;
    private static final int SWATCH_COLUMNS = 5;
    private static final int[] LIGHT_COLORS = {
        0xFFFFFFFF, 0xFFF8E1DD, 0xFFFBE9CF, 0xFFF3EFC3, 0xFFDDEBD2, 0xFFCFE9E5, 0xFFD5E4F7,
        0xFFE2DDF5,
    };
    private static final int[] DARK_COLORS = {
        0xFF000000, 0xFF3A2326, 0xFF3B2A1C, 0xFF33301A, 0xFF20321F, 0xFF163231, 0xFF1B2B45,
        0xFF2B2545,
    };

    private KeyboardPreview.Params mParams;
    private KeyboardPreviewView mPreview;

    @Override
    protected CharSequence getScreenTitle() {
        return getString(R.string.settings_screen_appearance);
    }

    @Override
    protected void onCreateContent() {
        final Resources res = getResources();
        final boolean isPortrait =
                res.getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
        mParams = KeyboardPreviewView.createCurrentParams(this);
        if (isPortrait) {
            addPreview();
        }

        addRow(addGroup(), R.drawable.ic_settings_theme,
                getString(R.string.settings_screen_theme), ThemeSettingsActivity.getThemeName(this),
                view -> startActivity(new Intent(this, ThemeSettingsActivity.class)));

        final LinearLayout size = addGroup(R.string.settings_group_size);
        addSlider(size, Settings.PREF_KEYBOARD_HEIGHT, R.string.prefs_keyboard_height_settings,
                res.getInteger(R.integer.config_min_keyboar_height),
                res.getInteger(R.integer.config_max_keyboar_height),
                res.getInteger(R.integer.config_keyboar_height_step), new HeightValue(),
                null, false);
        addSlider(size, Settings.PREF_BOTTOM_OFFSET_PORTRAIT,
                R.string.prefs_bottom_offset_portrait_settings,
                res.getInteger(R.integer.config_min_bottom_offset_portrait),
                res.getInteger(R.integer.config_max_bottom_offset_portrait),
                res.getInteger(R.integer.config_bottom_offset_step), new BottomOffsetValue(),
                null, false);

        if (KeyboardTheme.getKeyboardTheme(getPrefs()).isGlass()) {
            addBackgrounds();
            return;
        }
        addHeading(getString(R.string.settings_group_color));
        if (KeyboardTheme.getKeyboardTheme(getPrefs()).mCustomColorSupport) {
            addColors(addGroup());
        } else {
            addRow(addGroup(), 0, getString(R.string.settings_color_unavailable), null, null)
                    .setAlpha(0.8f);
        }
    }

    /** Shows the keyboard at the bottom of a screen that has room for its largest size. */
    private void addPreview() {
        final Resources res = getResources();
        final int screenWidth = res.getDisplayMetrics().widthPixels;
        final int width = Math.round(
                (screenWidth - 2 * getSideMargin()) * PREVIEW_SCALE);
        final int maxHeight = ResourceUtils.getDefaultKeyboardHeight(this, res)
                * res.getInteger(R.integer.config_max_keyboar_height) / 100
                + res.getInteger(R.integer.config_max_bottom_offset_portrait);
        final FrameLayout screen = new FrameLayout(this);
        final GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(dp(24));
        background.setColor(getColor(R.color.settings_tile));
        screen.setBackground(background);
        mPreview = new KeyboardPreviewView(this);
        final int margin = dp(10);
        final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        params.bottomMargin = margin;
        screen.addView(mPreview, params);
        final FrameLayout.LayoutParams screenParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.round((float) width * maxHeight / screenWidth) + 2 * margin);
        screenParams.bottomMargin = dp(8);
        getPinned().addView(screen, screenParams);
        updatePreview();
    }

    private void updatePreview() {
        if (mPreview != null) {
            mPreview.setParams(mParams);
        }
    }

    private void addColors(final LinearLayout group) {
        final int themeId = mParams.mThemeId;
        final boolean isDark = themeId == KeyboardTheme.THEME_ID_DARK
                || themeId == KeyboardTheme.THEME_ID_DARK_BORDER;
        final int defaultColor = KeyboardPreviewView.getDefaultColor(getResources(), themeId);
        final int color = Settings.readKeyboardColor(getPrefs(), this);
        final boolean isDefault = !getPrefs().contains(Settings.PREF_KEYBOARD_COLOR);

        final GridLayout swatches = new GridLayout(this);
        swatches.setBackgroundColor(getColor(R.color.settings_card));
        swatches.setColumnCount(SWATCH_COLUMNS);
        swatches.setPadding(dp(12), dp(12), dp(12), dp(12));
        group.addView(swatches);

        addSwatch(swatches, defaultColor, getString(R.string.settings_color_default), isDefault,
                0, view -> saveColor(null));
        boolean isPreset = isDefault;
        for (final int preset : isDark ? DARK_COLORS : LIGHT_COLORS) {
            final boolean isSelected = !isDefault && preset == color;
            isPreset |= isSelected;
            addSwatch(swatches, preset,
                    getString(R.string.settings_color_option, toHex(preset)), isSelected, 0,
                    view -> saveColor(preset));
        }
        addSwatch(swatches, isPreset ? getColor(R.color.settings_tile) : color,
                getString(R.string.settings_color_custom), !isPreset,
                isPreset ? R.drawable.ic_settings_add : 0, view -> showColorDialog(
                        R.string.settings_color_custom, color, this::saveColor));
    }

    private void addBackgrounds() {
        final String background = GlassBackdrop.read(getPrefs());
        final boolean isDark = mParams.mThemeId == KeyboardTheme.THEME_ID_GLASS_DROPS_DARK;
        final LinearLayout group = addGroup(R.string.settings_group_background);
        final GridLayout swatches = new GridLayout(this);
        swatches.setBackgroundColor(getColor(R.color.settings_card));
        swatches.setColumnCount(GlassBackdrop.PRESETS.length + 1);
        swatches.setPadding(dp(12), dp(12), dp(12), dp(12));
        group.addView(swatches);
        for (int i = 0; i < GlassBackdrop.PRESETS.length; i++) {
            final String preset = GlassBackdrop.PRESETS[i];
            addSwatch(swatches, GlassBackdrop.getPresetColors(i, isDark),
                    getString(GlassBackdrop.PRESET_NAMES[i]), preset.equals(background), 0,
                    view -> saveBackground(preset));
        }
        final int plain = KeyboardPreviewView.getDefaultColor(getResources(), mParams.mThemeId);
        addSwatch(swatches, new int[] {plain, plain}, getString(R.string.glass_background_plain),
                GlassBackdrop.PLAIN.equals(background), 0,
                view -> saveBackground(GlassBackdrop.PLAIN));

        final int[] gradient = GlassBackdrop.getGradientColors(background);
        if (gradient == null) {
            final int[] preset = GlassBackdrop.getPresetColors(0, isDark);
            addRow(group, R.drawable.ic_settings_appearance,
                    getString(R.string.glass_background_gradient),
                    getString(R.string.glass_background_gradient_summary),
                    view -> saveBackground(GlassBackdrop.createGradient(
                            preset[0], preset[preset.length - 1])));
        } else {
            addGradientColor(group, R.string.glass_background_first_color, gradient[0],
                    color -> saveBackground(GlassBackdrop.createGradient(color, gradient[1])));
            addGradientColor(group, R.string.glass_background_second_color, gradient[1],
                    color -> saveBackground(GlassBackdrop.createGradient(gradient[0], color)));
        }
        final boolean isPhoto = GlassBackdrop.isPhoto(background);
        addRow(group, R.drawable.ic_settings_photo, getString(R.string.glass_background_photo),
                getString(isPhoto ? R.string.glass_background_photo_change
                        : R.string.glass_background_photo_summary), view -> choosePhoto());
        if (isPhoto) {
            addSlider(group, Settings.PREF_GLASS_BACKGROUND,
                    R.string.glass_background_photo_position, 0, 100, 5, new PhotoPosition(),
                    null, false);
        }
        addNote(getString(R.string.glass_background_note));
    }

    private void addGradientColor(final LinearLayout group, final int titleRes, final int color,
            final IntConsumer listener) {
        final View row = addRow(group, R.drawable.ic_settings_appearance, getString(titleRes),
                toHex(color), view -> showColorDialog(titleRes, color, listener));
        final GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setSize(dp(24), dp(24));
        circle.setColor(color);
        circle.setStroke(dp(1), getColor(R.color.settings_outline));
        final ImageView icon = row.findViewById(R.id.settings_row_icon);
        icon.setImageTintList(null);
        icon.setImageDrawable(circle);
    }

    private void saveBackground(final String background) {
        getPrefs().edit().putString(Settings.PREF_GLASS_BACKGROUND, background).apply();
        GlassBackdrop.deleteOtherPhotos(this, background);
        onSettingChanged();
        rebuild();
    }

    private void choosePhoto() {
        final Intent intent = new Intent(Intent.ACTION_GET_CONTENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try {
            startActivityForResult(intent, REQUEST_PHOTO);
        } catch (final ActivityNotFoundException e) {
            Log.w(TAG, "No app to choose a photo", e);
            showPhotoError();
        }
    }

    @Override
    protected void onActivityResult(final int request, final int result, final Intent data) {
        super.onActivityResult(request, result, data);
        final Uri uri = data == null ? null : data.getData();
        if (request != REQUEST_PHOTO || result != RESULT_OK || uri == null) {
            return;
        }
        new Thread(() -> {
            String background = null;
            try {
                background = GlassBackdrop.savePhoto(getApplicationContext(), uri);
            } catch (final IOException | RuntimeException | OutOfMemoryError e) {
                Log.w(TAG, "Can't use the photo", e);
            }
            final String newBackground = background;
            runOnUiThread(() -> {
                if (newBackground == null) {
                    showPhotoError();
                } else {
                    saveBackground(newBackground);
                }
            });
        }, "GlassPhoto").start();
    }

    private void showPhotoError() {
        Toast.makeText(getApplicationContext(), R.string.glass_background_photo_error,
                Toast.LENGTH_LONG).show();
    }

    private void addSwatch(final GridLayout swatches, final int color, final String name,
            final boolean isSelected, final int icon, final View.OnClickListener listener) {
        addSwatch(swatches, new int[] {color, color}, name, isSelected, icon, listener)
                .setEnabled(!isRestricted(Settings.PREF_KEYBOARD_COLOR));
    }

    private View addSwatch(final GridLayout swatches, final int[] colors, final String name,
            final boolean isSelected, final int icon, final View.OnClickListener listener) {
        final int color = colors[colors.length / 2];
        final ImageView swatch = new ImageView(this);
        final GradientDrawable circle = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, colors);
        circle.setShape(GradientDrawable.OVAL);
        circle.setStroke(dp(isSelected ? 3 : 1),
                getColor(isSelected ? R.color.settings_accent : R.color.settings_outline));
        // Leaves a gap around the circle, so that the whole 52dp can be touched.
        swatch.setBackground(new android.graphics.drawable.InsetDrawable(circle, dp(4)));
        swatch.setScaleType(ImageView.ScaleType.CENTER);
        if (isSelected || icon != 0) {
            swatch.setImageResource(isSelected ? R.drawable.ic_settings_check : icon);
            swatch.setColorFilter(isBright(color) ? Color.BLACK : Color.WHITE);
        }
        swatch.setContentDescription(name);
        swatch.setOnClickListener(listener);
        swatch.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(final View host,
                    final AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(RadioButton.class.getName());
                info.setCheckable(true);
                info.setChecked(isSelected);
            }
        });
        final GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 1f));
        params.width = dp(52);
        params.height = dp(52);
        params.topMargin = dp(2);
        params.bottomMargin = dp(2);
        params.setGravity(Gravity.CENTER);
        swatches.addView(swatch, params);
        return swatch;
    }

    /** @param color the color, or null for the one of the theme. */
    private void saveColor(final Integer color) {
        if (color == null) {
            Settings.removeKeyboardColor(getPrefs());
        } else {
            getPrefs().edit().putInt(Settings.PREF_KEYBOARD_COLOR, color).apply();
        }
        onSettingChanged();
        rebuild();
    }

    private void showColorDialog(final int titleRes, final int startColor,
            final IntConsumer listener) {
        final int[] parts = {
            Color.red(startColor), Color.green(startColor), Color.blue(startColor)};
        final int[] names = {R.string.settings_color_red, R.string.settings_color_green,
            R.string.settings_color_blue};
        final LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(24), dp(16), dp(24), 0);
        final TextView sample = new TextView(this);
        sample.setGravity(Gravity.CENTER);
        sample.setTextSize(18);
        layout.addView(sample, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(72)));
        final Runnable showColor = () -> {
            final int color = Color.rgb(parts[0], parts[1], parts[2]);
            final GradientDrawable background = new GradientDrawable();
            background.setCornerRadius(dp(16));
            background.setColor(color);
            background.setStroke(dp(1), getColor(R.color.settings_outline));
            sample.setBackground(background);
            sample.setText(toHex(color));
            sample.setTextColor(isBright(color) ? Color.BLACK : Color.WHITE);
        };
        showColor.run();
        for (int i = 0; i < parts.length; i++) {
            final int part = i;
            final View row = inflate(R.layout.settings_slider_row, layout);
            row.setBackground(null);
            row.findViewById(R.id.settings_slider_reset).setVisibility(View.GONE);
            ((TextView) row.findViewById(R.id.settings_slider_title)).setText(names[i]);
            final TextView value = row.findViewById(R.id.settings_slider_value);
            value.setText(String.valueOf(parts[i]));
            final SeekBar bar = row.findViewById(R.id.settings_slider_bar);
            bar.setContentDescription(getString(names[i]));
            bar.setSaveEnabled(false);
            bar.setMax(255);
            bar.setProgress(parts[i]);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(final SeekBar seekBar, final int progress,
                        final boolean fromUser) {
                    parts[part] = progress;
                    value.setText(String.valueOf(progress));
                    showColor.run();
                }

                @Override
                public void onStartTrackingTouch(final SeekBar seekBar) {}

                @Override
                public void onStopTrackingTouch(final SeekBar seekBar) {}
            });
            layout.addView(row);
        }
        new AlertDialog.Builder(this)
                .setTitle(titleRes)
                .setView(layout)
                .setPositiveButton(android.R.string.ok, (dialog, which) ->
                        listener.accept(Color.rgb(parts[0], parts[1], parts[2])))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static String toHex(final int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
    }

    private static boolean isBright(final int color) {
        return Color.luminance(color) > 0.18f;
    }

    private final class PhotoPosition implements SliderValue {
        @Override
        public int read() {
            return GlassBackdrop.getPhotoPosition(GlassBackdrop.read(getPrefs()));
        }

        @Override
        public int readDefault() {
            return GlassBackdrop.DEFAULT_PHOTO_POSITION;
        }

        @Override
        public void write(final int value) {
            getPrefs().edit().putString(Settings.PREF_GLASS_BACKGROUND, getBackground(value))
                    .apply();
        }

        @Override
        public void writeDefault() {
            write(readDefault());
        }

        @Override
        public String getText(final int value) {
            return getString(R.string.abbreviation_unit_percent, Integer.toString(value));
        }

        @Override
        public void onPreview(final int value) {
            mParams = mParams.copy();
            mParams.mGlassBackground = getBackground(value);
            updatePreview();
        }

        private String getBackground(final int position) {
            return GlassBackdrop.setPhotoPosition(GlassBackdrop.read(getPrefs()), position);
        }
    }

    private final class HeightValue implements SliderValue {
        private final SharedPreferences mPrefs = getPrefs();

        @Override
        public int read() {
            return Math.round(Settings.readKeyboardHeight(mPrefs, 1) * PERCENT);
        }

        @Override
        public int readDefault() {
            return 100;
        }

        @Override
        public void write(final int value) {
            mPrefs.edit().putFloat(Settings.PREF_KEYBOARD_HEIGHT, value / PERCENT).apply();
        }

        @Override
        public void writeDefault() {
            mPrefs.edit().remove(Settings.PREF_KEYBOARD_HEIGHT).apply();
        }

        @Override
        public String getText(final int value) {
            return getString(R.string.abbreviation_unit_percent, Integer.toString(value));
        }

        @Override
        public void onPreview(final int value) {
            mParams = mParams.copy();
            mParams.mHeight = Math.round(value / PERCENT * ResourceUtils.getDefaultKeyboardHeight(
                    AppearanceSettingsActivity.this, getResources()));
            updatePreview();
        }
    }

    private final class BottomOffsetValue implements SliderValue {
        private final SharedPreferences mPrefs = getPrefs();

        @Override
        public int read() {
            return Settings.readBottomOffsetPortrait(mPrefs);
        }

        @Override
        public int readDefault() {
            return Settings.DEFAULT_BOTTOM_OFFSET;
        }

        @Override
        public void write(final int value) {
            mPrefs.edit().putInt(Settings.PREF_BOTTOM_OFFSET_PORTRAIT, value).apply();
        }

        @Override
        public void writeDefault() {
            mPrefs.edit().remove(Settings.PREF_BOTTOM_OFFSET_PORTRAIT).apply();
        }

        @Override
        public String getText(final int value) {
            return getString(R.string.abbreviation_unit_px, value);
        }

        @Override
        public void onPreview(final int value) {
            mParams = mParams.copy();
            mParams.mBottomOffset = value;
            updatePreview();
        }
    }
}
