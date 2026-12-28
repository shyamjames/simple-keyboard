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

import android.content.Intent;
import android.widget.LinearLayout;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.latin.RichInputMethodManager;
import com.projectstrings.inputmethod.latin.Subtype;
import com.projectstrings.inputmethod.latin.common.LocaleUtils;
import com.projectstrings.inputmethod.latin.utils.LocaleResourceUtils;

import java.util.Locale;
import java.util.SortedSet;
import java.util.TreeSet;

/** The languages that are in use. */
public final class LanguagesSettingsActivity extends SettingsScreen {
    @Override
    protected CharSequence getScreenTitle() {
        return getString(R.string.select_language);
    }

    static SortedSet<Locale> getUsedLocales() {
        final SortedSet<Locale> locales = new TreeSet<>(new LocaleUtils.LocaleComparator());
        for (final Subtype subtype
                : RichInputMethodManager.getInstance().getEnabledSubtypes(false)) {
            locales.add(subtype.getLocaleObject());
        }
        return locales;
    }

    @Override
    protected void onCreateContent() {
        final LinearLayout languages = addGroup(R.string.user_languages);
        for (final Locale locale : getUsedLocales()) {
            final String localeString = LocaleUtils.getLocaleString(locale);
            final StringBuilder layouts = new StringBuilder();
            for (final Subtype subtype : RichInputMethodManager.getInstance()
                    .getEnabledSubtypesForLocale(localeString)) {
                if (layouts.length() > 0) {
                    layouts.append(", ");
                }
                layouts.append(subtype.getLayoutDisplayName());
            }
            addRow(languages, 0,
                    LocaleResourceUtils.getLocaleDisplayNameInSystemLocale(localeString), layouts,
                    view -> startActivity(new Intent(this, SingleLanguageSettingsActivity.class)
                            .putExtra(SingleLanguageSettingsActivity.EXTRA_LOCALE, localeString)));
        }
        addRow(addGroup(), R.drawable.ic_settings_add, getString(R.string.add_language), null,
                view -> startActivity(new Intent(this, AddLanguageActivity.class)));
    }
}
