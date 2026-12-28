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

package com.projectstrings.inputmethod.keyboard.emoji;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Paint;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.compat.PreferenceManagerCompat;
import com.projectstrings.inputmethod.latin.settings.Settings;

/** The emojis of the panel, grouped as in res/raw/emoji.txt, and the recently used ones. */
final class EmojiList {
    private static final String TAG = EmojiList.class.getSimpleName();
    private static final int MAX_RECENTS = 40;
    private static final String SEPARATOR = " ";

    /** The groups don't change while the app is running, so all the panels share them. */
    private static List<List<String>> sGroups;
    private static Set<String> sAvailable;

    private final SharedPreferences mPrefs;
    private final LinkedHashSet<String> mRecents = new LinkedHashSet<>();
    private boolean mHasUnsavedRecents;

    EmojiList(final Context context) {
        mPrefs = PreferenceManagerCompat.getDeviceSharedPreferences(context);
        final String recents = mPrefs.getString(Settings.PREF_RECENT_EMOJIS, "");
        if (!recents.isEmpty()) {
            mRecents.addAll(Arrays.asList(recents.split(SEPARATOR)));
        }
    }

    static List<List<String>> getGroups(final Context context) {
        if (sGroups == null) {
            sGroups = readGroups(context);
        }
        return sGroups;
    }

    /** @return all the emojis that this device can show. */
    static Set<String> getAvailable(final Context context) {
        if (sAvailable == null) {
            sAvailable = new HashSet<>();
            for (final List<String> group : getGroups(context)) {
                sAvailable.addAll(group);
            }
        }
        return sAvailable;
    }

    private static List<List<String>> readGroups(final Context context) {
        final List<List<String>> groups = new ArrayList<>();
        final Paint paint = new Paint();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                context.getResources().openRawResource(R.raw.emoji), StandardCharsets.UTF_8))) {
            reader.readLine(); // The first line tells where the list comes from.
            String line;
            while ((line = reader.readLine()) != null) {
                final List<String> group = new ArrayList<>();
                for (final String emoji : line.split(SEPARATOR)) {
                    // Older Android versions can't show the newer emojis.
                    if (paint.hasGlyph(emoji)) {
                        group.add(emoji);
                    }
                }
                groups.add(group);
            }
        } catch (final IOException e) {
            Log.e(TAG, "Can't read the emojis", e);
        }
        return groups;
    }

    /** @return the recently used emojis, the last one first. */
    List<String> getRecents() {
        return new ArrayList<>(mRecents);
    }

    void addRecent(final String emoji) {
        final List<String> previous = getRecents();
        mRecents.clear();
        mRecents.add(emoji);
        for (final String recent : previous) {
            if (mRecents.size() == MAX_RECENTS) {
                break;
            }
            mRecents.add(recent);
        }
        mHasUnsavedRecents = true;
    }

    void saveRecents() {
        if (mHasUnsavedRecents) {
            mPrefs.edit().putString(Settings.PREF_RECENT_EMOJIS,
                    String.join(SEPARATOR, mRecents)).apply();
            mHasUnsavedRecents = false;
        }
    }
}
