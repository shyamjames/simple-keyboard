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
import android.util.Log;

import com.projectstrings.inputmethod.R;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Finds emojis by their names and keywords. */
final class EmojiSearch {
    private static final String TAG = EmojiSearch.class.getSimpleName();
    private static final int MAX_RESULTS = 60;

    // How well a word of the query fits.
    private static final int SCORE_WHOLE_NAME = 100;
    private static final int SCORE_NAME_WORD = 60;
    private static final int SCORE_KEYWORD = 50;
    private static final int SCORE_NAME_WORD_START = 30;
    private static final int SCORE_KEYWORD_START = 20;

    /** Just enough to put a well-known emoji before one that has the word in its name. */
    private static final int POPULAR_BONUS = 105;
    private static final Set<String> POPULAR = new HashSet<>(Arrays.asList((
            "😂 ❤️ 🤣 😍 😭 😊 🙏 😘 👍 🥰 😁 🔥 😅 🎉 😢 🥺 🎂 😎 "
            + "😉 🤔 👏 😡 😴 😱 🤗 💪 ✨ 🎁 👋 🙄 😋 🥳 🤩 😀 😃 "
            + "😜 👌 💯 ✅ ❌ 🌹 🌸 ☀️ 🌙 ⭐ 🌈 ☕ 🍕 🍔 🍺 🐶 🐱 🚗 "
            + "✈️ ⚽ 🎵 📷 💰 📱 💻 🎄 👻 💩 🤝 👀 🙈 💋 🌍").split(" ")));

    /** The names don't change while the app is running, so all the panels share them. */
    private static List<Entry> sEntries;

    private EmojiSearch() {
        // This utility class is not publicly instantiable.
    }

    static final class Entry {
        final String mEmoji;
        final String mName;
        final String[] mNameWords;
        /** Every word of the keywords on its own, and the ones of several words as a whole. */
        final String[] mKeywords;

        Entry(final String line) {
            final String[] parts = line.split("\\|");
            mEmoji = parts[0];
            mName = simplify(parts[1]);
            mNameWords = mName.split(" ");
            final Set<String> keywords = new HashSet<>();
            for (int i = 2; i < parts.length; i++) {
                final String keyword = simplify(parts[i]);
                keywords.add(keyword);
                Collections.addAll(keywords, keyword.split(" "));
            }
            mKeywords = keywords.toArray(new String[0]);
        }

        /** @return how well the word fits, or 0 if it doesn't. */
        int getScore(final String word) {
            int score = 0;
            for (final String nameWord : mNameWords) {
                if (nameWord.equals(word)) {
                    return SCORE_NAME_WORD;
                }
                if (nameWord.startsWith(word)) {
                    score = SCORE_NAME_WORD_START;
                }
            }
            for (final String keyword : mKeywords) {
                if (keyword.equals(word)) {
                    return SCORE_KEYWORD;
                }
                if (score == 0 && keyword.startsWith(word)) {
                    score = SCORE_KEYWORD_START;
                }
            }
            return score;
        }
    }

    private static final class Result {
        final String mEmoji;
        final int mScore;

        Result(final String emoji, final int score) {
            mEmoji = emoji;
            mScore = score;
        }
    }

    /** Reads the names in the background, so that the first search doesn't have to wait. */
    static void preload(final Context context) {
        final Context appContext = context.getApplicationContext();
        new Thread(() -> getEntries(appContext), "EmojiSearch").start();
    }

    private static synchronized List<Entry> getEntries(final Context context) {
        if (sEntries == null) {
            try (InputStream stream = context.getResources().openRawResource(
                    R.raw.emoji_keywords)) {
                sEntries = read(stream);
            } catch (final IOException e) {
                Log.e(TAG, "Can't read the names of the emojis", e);
                sEntries = Collections.emptyList();
            }
        }
        return sEntries;
    }

    static List<Entry> read(final InputStream stream) throws IOException {
        final List<Entry> entries = new ArrayList<>();
        final BufferedReader reader =
                new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        reader.readLine(); // The first line tells where the names come from.
        String line;
        while ((line = reader.readLine()) != null) {
            entries.add(new Entry(line));
        }
        return entries;
    }

    /** Leaves only lower case letters without accents, digits and single spaces. */
    static String simplify(final String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("[\\p{M}'’]+", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /**
     * @param available the emojis that this device can show.
     * @return the emojis that fit all the words of the query, the best ones first.
     */
    static List<String> find(final Context context, final String query,
            final Set<String> available) {
        return find(getEntries(context), query, available);
    }

    static List<String> find(final List<Entry> entries, final String query,
            final Set<String> available) {
        final String simpleQuery = simplify(query);
        if (simpleQuery.isEmpty()) {
            return Collections.emptyList();
        }
        final String[] words = simpleQuery.split(" ");
        final List<Result> results = new ArrayList<>();
        for (final Entry entry : entries) {
            int total = entry.mName.equals(simpleQuery) ? SCORE_WHOLE_NAME : 0;
            for (final String word : words) {
                final int score = entry.getScore(word);
                if (score == 0) {
                    total = 0;
                    break;
                }
                total += score;
            }
            if (total > 0 && available.contains(entry.mEmoji)) {
                // Of two names with the word, the shorter one is more about it.
                results.add(new Result(entry.mEmoji, total * 10 - entry.mNameWords.length
                        + (POPULAR.contains(entry.mEmoji) ? POPULAR_BONUS : 0)));
            }
        }
        // This keeps the order of the panel for the ones that fit equally.
        Collections.sort(results, (a, b) -> Integer.compare(b.mScore, a.mScore));
        final List<String> emojis = new ArrayList<>();
        for (final Result result : results.subList(0, Math.min(MAX_RESULTS, results.size()))) {
            emojis.add(result.mEmoji);
        }
        return emojis;
    }
}
