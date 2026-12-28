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

import android.content.SharedPreferences;
import android.content.res.Resources;
import android.media.AudioManager;
import android.widget.LinearLayout;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.latin.AudioAndHapticFeedbackManager;

/** What happens when a key is pressed. */
public final class KeyPressSettingsActivity extends SettingsScreen {
    private static final float PERCENT = 100f;

    @Override
    protected CharSequence getScreenTitle() {
        return getString(R.string.settings_screen_key_press);
    }

    @Override
    protected void onCreateContent() {
        // The keyboard might not have been running yet.
        AudioAndHapticFeedbackManager.init(this);
        final Resources res = getResources();
        final boolean defaultSound = res.getBoolean(R.bool.config_default_sound_enabled);

        final LinearLayout feedback = addGroup(R.string.settings_group_feedback);
        if (AudioAndHapticFeedbackManager.getInstance().hasVibrator()) {
            addSwitch(feedback, Settings.PREF_VIBRATE_ON, R.string.vibrate_on_keypress, 0,
                    res.getBoolean(R.bool.config_default_vibration_enabled));
        }
        addSwitch(feedback, Settings.PREF_POPUP_ON, R.string.popup_on_keypress, 0,
                res.getBoolean(R.bool.config_default_key_preview_popup));
        addSwitch(feedback, Settings.PREF_SOUND_ON, R.string.sound_on_keypress, 0, defaultSound);
        addSlider(feedback, Settings.PREF_KEYPRESS_SOUND_VOLUME,
                R.string.prefs_keypress_sound_volume_settings, 0, 100, 1, new VolumeValue(),
                Settings.PREF_SOUND_ON, defaultSound);

        final LinearLayout longPress = addGroup();
        addSlider(longPress, Settings.PREF_KEY_LONGPRESS_TIMEOUT,
                R.string.prefs_key_longpress_timeout_settings,
                res.getInteger(R.integer.config_min_longpress_timeout),
                res.getInteger(R.integer.config_max_longpress_timeout),
                res.getInteger(R.integer.config_longpress_timeout_step), new LongPressValue(),
                null, false);
    }

    private final class VolumeValue implements SliderValue {
        private final SharedPreferences mPrefs = getPrefs();

        @Override
        public int read() {
            return Math.round(Settings.readKeypressSoundVolume(mPrefs) * PERCENT);
        }

        @Override
        public int readDefault() {
            return Math.round(Settings.readDefaultKeypressSoundVolume() * PERCENT);
        }

        @Override
        public void write(final int value) {
            mPrefs.edit().putFloat(Settings.PREF_KEYPRESS_SOUND_VOLUME, value / PERCENT).apply();
        }

        @Override
        public void writeDefault() {
            mPrefs.edit().remove(Settings.PREF_KEYPRESS_SOUND_VOLUME).apply();
        }

        @Override
        public String getText(final int value) {
            return getString(R.string.abbreviation_unit_percent, Integer.toString(value));
        }

        @Override
        public void onReleased(final int value) {
            AudioAndHapticFeedbackManager.getInstance().playSoundEffect(
                    AudioManager.FX_KEYPRESS_STANDARD, value / PERCENT);
        }
    }

    private final class LongPressValue implements SliderValue {
        private final SharedPreferences mPrefs = getPrefs();

        @Override
        public int read() {
            return Settings.readKeyLongpressTimeout(mPrefs, getResources());
        }

        @Override
        public int readDefault() {
            return Settings.readDefaultKeyLongpressTimeout(getResources());
        }

        @Override
        public void write(final int value) {
            mPrefs.edit().putInt(Settings.PREF_KEY_LONGPRESS_TIMEOUT, value).apply();
        }

        @Override
        public void writeDefault() {
            mPrefs.edit().remove(Settings.PREF_KEY_LONGPRESS_TIMEOUT).apply();
        }

        @Override
        public String getText(final int value) {
            return getString(R.string.abbreviation_unit_milliseconds, Integer.toString(value));
        }
    }
}
