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
import android.os.Build;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.latin.suggestions.LearnedWords;

/** Which keys there are, and what they do. */
public final class PreferencesSettingsActivity extends SettingsScreen {
    @Override
    protected CharSequence getScreenTitle() {
        return getString(R.string.settings_screen_preferences);
    }

    @Override
    protected void onCreateContent() {
        final LinearLayout typing = addGroup(R.string.settings_group_typing);
        addSwitch(typing, Settings.PREF_AUTO_CAP, R.string.auto_cap, R.string.auto_cap_summary,
                true);

        final LinearLayout suggestions = addGroup(R.string.settings_group_suggestions);
        addSwitch(suggestions, Settings.PREF_SHOW_SUGGESTIONS, R.string.show_suggestions,
                R.string.show_suggestions_summary, true);
        addSwitch(suggestions, Settings.PREF_AUTO_CORRECT, R.string.auto_correct,
                R.string.auto_correct_summary, false, Settings.PREF_SHOW_SUGGESTIONS, true);
        addSwitch(suggestions, Settings.PREF_LEARN_WORDS, R.string.learn_words,
                R.string.learn_words_summary, true, Settings.PREF_SHOW_SUGGESTIONS, true);
        addRow(suggestions, 0, getString(R.string.forget_words), null,
                view -> askToForgetWords());

        final LinearLayout keys = addGroup(R.string.settings_group_keys);
        addSwitch(keys, Settings.PREF_SHOW_NUMBER_ROW, R.string.show_number_row, 0, false);
        addSwitch(keys, Settings.PREF_SHOW_SPECIAL_CHARS, R.string.show_special_chars, 0, true);
        addSwitch(keys, Settings.PREF_SHOW_LANGUAGE_SWITCH_KEY,
                R.string.show_language_switch_key, 0, true);
        addSwitch(keys, Settings.PREF_ENABLE_IME_SWITCH, R.string.pref_enable_ime_switch, 0,
                false, Settings.PREF_SHOW_LANGUAGE_SWITCH_KEY, true);

        final LinearLayout gestures = addGroup(R.string.settings_group_gestures);
        addSwitch(gestures, Settings.PREF_SPACE_SWIPE, R.string.space_swipe, 0, false);
        addSwitch(gestures, Settings.PREF_DELETE_SWIPE, R.string.delete_swipe, 0, false);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            final LinearLayout physical = addGroup(R.string.settings_group_physical);
            addSwitch(physical, Settings.PREF_USE_ON_SCREEN, R.string.pref_use_on_screen,
                    R.string.pref_use_on_screen_summary, true);
        }
    }

    private void askToForgetWords() {
        final LearnedWords words = LearnedWords.getInstance(this);
        if (words.isEmpty()) {
            Toast.makeText(this, R.string.forget_words_none, Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.forget_words)
                .setMessage(R.string.forget_words_message)
                .setPositiveButton(R.string.forget_words_confirm,
                        (dialog, which) -> words.clear())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
