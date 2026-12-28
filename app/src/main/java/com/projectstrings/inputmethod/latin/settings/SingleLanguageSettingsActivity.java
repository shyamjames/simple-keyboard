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

import android.view.View;
import android.widget.LinearLayout;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.latin.RichInputMethodManager;
import com.projectstrings.inputmethod.latin.Subtype;
import com.projectstrings.inputmethod.latin.utils.LocaleResourceUtils;
import com.projectstrings.inputmethod.latin.utils.SubtypeLocaleUtils;

import java.util.Set;

/** The layouts of one language. */
public final class SingleLanguageSettingsActivity extends SettingsScreen {
    static final String EXTRA_LOCALE = "locale";

    private LinearLayout mLayouts;

    private String getLocaleString() {
        return getIntent().getStringExtra(EXTRA_LOCALE);
    }

    @Override
    protected CharSequence getScreenTitle() {
        return LocaleResourceUtils.getLocaleDisplayNameInSystemLocale(getLocaleString());
    }

    @Override
    protected void onCreateContent() {
        final RichInputMethodManager richImm = RichInputMethodManager.getInstance();
        final String localeString = getLocaleString();
        final Set<Subtype> enabled = richImm.getEnabledSubtypesForLocale(localeString);
        final LinearLayout layouts = addGroup(R.string.settings_group_layouts);
        for (final Subtype subtype
                : SubtypeLocaleUtils.getSubtypes(localeString, getResources())) {
            final boolean isEnabled = enabled.contains(subtype);
            final View row = addSwitchRow(layouts, subtype.getLayoutDisplayName(), null, isEnabled,
                    isChecked -> setLayoutEnabled(subtype, isChecked));
            row.setTag(subtype);
        }
        updateLayoutRows(layouts);
        if (LanguagesSettingsActivity.getUsedLocales().size() > 1) {
            addRow(addGroup(), R.drawable.ic_settings_remove, getString(R.string.remove_language),
                    null, view -> removeLanguage());
        }
        mLayouts = layouts;
    }

    private boolean setLayoutEnabled(final Subtype subtype, final boolean isEnabled) {
        final RichInputMethodManager richImm = RichInputMethodManager.getInstance();
        final boolean isChanged =
                isEnabled ? richImm.addSubtype(subtype) : richImm.removeSubtype(subtype);
        if (isChanged) {
            onSettingChanged();
            updateLayoutRows(mLayouts);
        }
        return isChanged;
    }

    /** The last layout can't be turned off, only the whole language can be removed. */
    private void updateLayoutRows(final LinearLayout layouts) {
        final Set<Subtype> enabled = RichInputMethodManager.getInstance()
                .getEnabledSubtypesForLocale(getLocaleString());
        for (int i = 0; i < layouts.getChildCount(); i++) {
            final View row = layouts.getChildAt(i);
            setRowEnabled(row, enabled.size() > 1 || !enabled.contains((Subtype) row.getTag()));
        }
    }

    private void removeLanguage() {
        final RichInputMethodManager richImm = RichInputMethodManager.getInstance();
        for (final Subtype subtype : richImm.getEnabledSubtypesForLocale(getLocaleString())) {
            richImm.removeSubtype(subtype);
        }
        onSettingChanged();
        finish();
    }
}
