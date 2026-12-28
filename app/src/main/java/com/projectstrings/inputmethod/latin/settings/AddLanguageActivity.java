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

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.latin.RichInputMethodManager;
import com.projectstrings.inputmethod.latin.common.LocaleUtils;
import com.projectstrings.inputmethod.latin.utils.LocaleResourceUtils;
import com.projectstrings.inputmethod.latin.utils.SubtypeLocaleUtils;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;

/** The languages that can be added, with a search field. */
public final class AddLanguageActivity extends SettingsScreen {
    private static final String STATE_QUERY = "query";

    private final List<View> mRows = new ArrayList<>();
    /** What a language can be found by, in the order of the rows. */
    private final List<String> mSearchTexts = new ArrayList<>();
    private LinearLayout mGroup;
    private TextView mEmptyView;
    private String mQuery = "";

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            mQuery = savedInstanceState.getString(STATE_QUERY, "");
        }
    }

    @Override
    protected void onSaveInstanceState(final Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_QUERY, mQuery);
    }

    @Override
    protected CharSequence getScreenTitle() {
        return getString(R.string.add_language);
    }

    @Override
    protected void onCreateContent() {
        final EditText search = createTextField(this, R.string.settings_search_languages);
        search.setBackgroundResource(R.drawable.settings_tile);
        search.setSaveEnabled(false);
        search.setText(mQuery);
        search.setSelection(mQuery.length());
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(final CharSequence s, final int start, final int count,
                    final int after) {}

            @Override
            public void onTextChanged(final CharSequence s, final int start, final int before,
                    final int count) {}

            @Override
            public void afterTextChanged(final Editable text) {
                mQuery = text.toString();
                filter();
            }
        });
        final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        params.bottomMargin = dp(8);
        getPinned().addView(search, params);

        mRows.clear();
        mSearchTexts.clear();
        mGroup = addGroup();
        final Set<Locale> usedLocales = LanguagesSettingsActivity.getUsedLocales();
        final SortedSet<Locale> locales = new TreeSet<>(new LocaleUtils.LocaleComparator());
        for (final String localeString : SubtypeLocaleUtils.getSupportedLocales()) {
            final Locale locale = LocaleUtils.constructLocaleFromString(localeString);
            if (!usedLocales.contains(locale)) {
                locales.add(locale);
            }
        }
        for (final Locale locale : locales) {
            final String localeString = LocaleUtils.getLocaleString(locale);
            final String name =
                    LocaleResourceUtils.getLocaleDisplayNameInSystemLocale(localeString);
            final String ownName = LocaleResourceUtils.getLocaleDisplayNameInLocale(localeString);
            mRows.add(addRow(mGroup, 0, name, ownName.equals(name) ? null : ownName,
                    view -> addLanguage(localeString)));
            mSearchTexts.add(simplify(name + " " + ownName));
        }
        mEmptyView = new TextView(this);
        mEmptyView.setText(R.string.settings_no_languages_found);
        mEmptyView.setTextSize(15);
        mEmptyView.setTextColor(getColor(R.color.settings_text_secondary));
        mEmptyView.setPadding(dp(16), dp(16), dp(16), dp(16));
        getContent().addView(mEmptyView);
        filter();
    }

    /** Removes accents, so that "espanol" finds "Español". */
    private static String simplify(final String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
    }

    private void filter() {
        final String query = simplify(mQuery.trim());
        boolean hasResult = false;
        for (int i = 0; i < mRows.size(); i++) {
            final boolean isResult = mSearchTexts.get(i).contains(query);
            mRows.get(i).setVisibility(isResult ? View.VISIBLE : View.GONE);
            hasResult |= isResult;
        }
        mGroup.setVisibility(hasResult ? View.VISIBLE : View.GONE);
        mEmptyView.setVisibility(hasResult ? View.GONE : View.VISIBLE);
    }

    private void addLanguage(final String localeString) {
        RichInputMethodManager.getInstance().addSubtype(
                SubtypeLocaleUtils.getDefaultSubtype(localeString, getResources()));
        onSettingChanged();
        finish();
    }

    static EditText createTextField(final SettingsScreen screen, final int hintRes) {
        final EditText field = new EditText(screen);
        field.setBackgroundResource(R.drawable.settings_field);
        field.setHint(hintRes);
        field.setSingleLine(true);
        field.setTextSize(16);
        field.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        field.setTextColor(screen.getColor(R.color.settings_text));
        field.setHintTextColor(screen.getColor(R.color.settings_text_secondary));
        field.setPadding(screen.dp(16), 0, screen.dp(16), 0);
        return field;
    }
}
