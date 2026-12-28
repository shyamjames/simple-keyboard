/*
 * Copyright (C) 2012 The Android Open Source Project
 * Copyright (C) 2025 Raimondas Rimkus
 * Copyright (C) 2021 wittmane
 * Modified by Shyam James, 2026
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

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.RestrictionsManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.latin.RichInputMethodManager;
import com.projectstrings.inputmethod.latin.Subtype;
import com.projectstrings.inputmethod.latin.utils.ApplicationUtils;

/** The first screen of the settings. */
public final class SettingsActivity extends SettingsScreen {
    private static final String TAG = SettingsActivity.class.getSimpleName();

    private static final int SETUP_ENABLE = 0;
    private static final int SETUP_SELECT = 1;
    private static final int SETUP_DONE = 2;

    private int mShownSetupState;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Settings.loadRestrictions(
                (RestrictionsManager) getSystemService(Context.RESTRICTIONS_SERVICE), getPrefs());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) {
            KeyboardPreviewView.clearCache();
        }
    }

    @Override
    public void onWindowFocusChanged(final boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // The list of keyboards is a dialog, so this screen isn't resumed after it.
        if (hasFocus && getSetupState() != mShownSetupState) {
            rebuild();
        }
    }

    @Override
    protected CharSequence getScreenTitle() {
        return null;
    }

    @Override
    protected void onCreateContent() {
        addTitle();
        mShownSetupState = getSetupState();
        if (mShownSetupState != SETUP_DONE) {
            addSetup(mShownSetupState == SETUP_ENABLE);
        }
        addKeyboard();

        final LinearLayout screens = addGroup();
        final View languages = addRow(screens, R.drawable.ic_settings_languages,
                getString(R.string.select_language), getLanguages(),
                open(LanguagesSettingsActivity.class));
        setRowEnabled(languages, !isRestricted(Settings.PREF_ENABLED_SUBTYPES));
        addRow(screens, R.drawable.ic_settings_keyboard,
                getString(R.string.settings_screen_preferences),
                getString(R.string.settings_preferences_summary),
                open(PreferencesSettingsActivity.class));
        addRow(screens, R.drawable.ic_settings_key_press,
                getString(R.string.settings_screen_key_press),
                getString(R.string.settings_key_press_summary),
                open(KeyPressSettingsActivity.class));
        addRow(screens, R.drawable.ic_settings_appearance,
                getString(R.string.settings_screen_appearance),
                getString(R.string.settings_appearance_summary),
                open(AppearanceSettingsActivity.class));

        final LinearLayout about = addGroup(R.string.settings_about);
        addRow(about, R.drawable.ic_settings_privacy, getString(R.string.privacy_policy), null,
                view -> openUrl(R.string.privacy_policy_url));
        addRow(about, R.drawable.ic_settings_license, getString(R.string.license), null,
                view -> openUrl(R.string.license_url));
        addRow(about, R.drawable.ic_settings_keyboard, getString(R.string.app_credits),
                getString(R.string.app_credits_summary),
                view -> openUrl(R.string.app_credits_url));
        addRow(about, R.drawable.ic_settings_sound, getString(R.string.sound_credits),
                getString(R.string.sound_credits_summary),
                view -> openUrl(R.string.sound_credits_url));
        addRow(about, R.drawable.ic_settings_emoji, getString(R.string.emoji_credits),
                getString(R.string.emoji_credits_summary),
                view -> openUrl(R.string.emoji_credits_url));
        addRow(about, R.drawable.ic_settings_keyboard, getString(R.string.words_credits),
                getString(R.string.words_credits_summary),
                view -> openUrl(R.string.words_credits_url));
        addRow(about, R.drawable.ic_settings_theme, getString(R.string.glass_credits),
                getString(R.string.glass_credits_summary),
                view -> openUrl(R.string.glass_credits_url));
        addNote(getString(R.string.settings_version, ApplicationUtils.getVersionName(this)));
    }

    private View.OnClickListener open(final Class<? extends SettingsScreen> screen) {
        return view -> startActivity(new Intent(this, screen));
    }

    private void addTitle() {
        final TextView title = new TextView(this);
        title.setText(R.string.english_ime_name);
        title.setTextSize(32);
        title.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        title.setTextColor(getColor(R.color.settings_text));
        title.setPadding(dp(8), dp(32), dp(8), dp(20));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            title.setAccessibilityHeading(true);
        }
        getContent().addView(title);
    }

    private void addSetup(final boolean isEnableStep) {
        final LinearLayout group = addGroup();
        final View setup = inflate(R.layout.settings_setup, group);
        ((TextView) setup.findViewById(R.id.settings_setup_title)).setText(isEnableStep
                ? R.string.settings_setup_enable_title : R.string.settings_setup_select_title);
        ((TextView) setup.findViewById(R.id.settings_setup_text)).setText(isEnableStep
                ? R.string.settings_setup_enable_text : R.string.settings_setup_select_text);
        final Button button = setup.findViewById(R.id.settings_setup_button);
        button.setText(isEnableStep ? R.string.settings_setup_enable_button
                : R.string.settings_setup_select_button);
        button.setOnClickListener(view -> {
            if (isEnableStep) {
                startActivity(new Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS));
            } else {
                getSystemService(InputMethodManager.class).showInputMethodPicker();
            }
        });
        group.addView(setup);
    }

    /** Shows the keyboard as it looks now, the way to its themes, and a field to try it. */
    private void addKeyboard() {
        final LinearLayout group = addGroup();
        final LinearLayout frame = new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);
        frame.setBackgroundColor(getColor(R.color.settings_card));
        frame.setPadding(dp(12), dp(12), dp(12), dp(12));
        final KeyboardPreviewView preview = new KeyboardPreviewView(this);
        preview.setParams(KeyboardPreviewView.createCurrentParams(this));
        frame.addView(preview);
        if (mShownSetupState == SETUP_DONE) {
            final EditText field = AddLanguageActivity.createTextField(
                    this, R.string.settings_try_keyboard);
            field.setSaveEnabled(false);
            field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
            params.topMargin = dp(12);
            frame.addView(field, params);
        }
        group.addView(frame);
        addRow(group, R.drawable.ic_settings_theme, getString(R.string.settings_change_theme),
                ThemeSettingsActivity.getThemeName(this), open(ThemeSettingsActivity.class));
    }

    private static String getLanguages() {
        final StringBuilder names = new StringBuilder();
        for (final Subtype subtype : RichInputMethodManager.getInstance().getEnabledSubtypes(true)) {
            if (names.length() > 0) {
                names.append(", ");
            }
            names.append(subtype.getName());
        }
        return names.toString();
    }

    /** @return what is left to do before this keyboard can be used. */
    private int getSetupState() {
        final InputMethodManager imm = getSystemService(InputMethodManager.class);
        try {
            boolean isEnabled = false;
            for (final InputMethodInfo info : imm.getEnabledInputMethodList()) {
                isEnabled |= info.getPackageName().equals(getPackageName());
            }
            if (!isEnabled) {
                return SETUP_ENABLE;
            }
            return isSelected(imm) ? SETUP_DONE : SETUP_SELECT;
        } catch (final RuntimeException e) {
            Log.e(TAG, "Can't check if the keyboard is turned on", e);
            return SETUP_DONE;
        }
    }

    private boolean isSelected(final InputMethodManager imm) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            final InputMethodInfo current = imm.getCurrentInputMethodInfo();
            return current != null && current.getPackageName().equals(getPackageName());
        }
        final String current = android.provider.Settings.Secure.getString(
                getContentResolver(), android.provider.Settings.Secure.DEFAULT_INPUT_METHOD);
        return current != null && current.startsWith(getPackageName() + "/");
    }

    private void openUrl(final int urlRes) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(urlRes))));
        } catch (final ActivityNotFoundException e) {
            Log.e(TAG, "Browser not found");
        }
    }
}
