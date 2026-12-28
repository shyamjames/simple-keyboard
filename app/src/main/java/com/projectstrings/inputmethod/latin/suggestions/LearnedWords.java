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

package com.projectstrings.inputmethod.latin.suggestions;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The words that the user types and the word list doesn't have. They stay on the device: the file
 * is in the folder that Android leaves out of backups.
 */
public final class LearnedWords {
    private static final String TAG = LearnedWords.class.getSimpleName();
    private static final String FILE_NAME = "learned_words.txt";
    private static final int MAX_WORDS = 2000;
    /** A word that was typed only once may be a mistake. */
    static final int MIN_COUNT = 2;

    private static LearnedWords sInstance;

    static final class Entry {
        final String mKey;
        String mWord;
        int mCount;

        Entry(final String key, final String word, final int count) {
            mKey = key;
            mWord = word;
            mCount = count;
        }
    }

    private final File mFile;
    /** By key, the word that wasn't used for the longest time first. */
    private final Map<String, Entry> mEntries = new LinkedHashMap<>(16, 0.75f, true);
    private boolean mIsChanged;

    LearnedWords(final File file) {
        mFile = file;
        if (!file.exists()) {
            return;
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                final String[] parts = line.split(" ");
                final String key = WordList.getKey(parts[0]);
                mEntries.put(key, new Entry(key, parts[0], Integer.parseInt(parts[1])));
            }
        } catch (final IOException | RuntimeException e) {
            Log.e(TAG, "Can't read the learned words", e);
        }
    }

    /** Must not be called before the user has unlocked the device for the first time. */
    public static synchronized LearnedWords getInstance(final Context context) {
        if (sInstance == null) {
            sInstance = new LearnedWords(new File(
                    context.getApplicationContext().getNoBackupFilesDir(), FILE_NAME));
        }
        return sInstance;
    }

    /** @param count how much this use counts; {@link #MIN_COUNT} is enough to know the word. */
    synchronized void add(final String word, final int count) {
        final String key = WordList.getKey(word);
        if (key.isEmpty()) {
            return;
        }
        mIsChanged = true;
        final Entry entry = mEntries.get(key);
        if (entry == null) {
            mEntries.put(key, new Entry(key, word, count));
            if (mEntries.size() > MAX_WORDS) {
                final Iterator<Entry> iterator = mEntries.values().iterator();
                iterator.next();
                iterator.remove();
            }
            return;
        }
        entry.mCount = Math.min(entry.mCount + count, 1000);
        if (word.equals(word.toLowerCase()) || entry.mWord.equals(entry.mWord.toUpperCase())) {
            // The capital letter was only there because a sentence began with the word.
            entry.mWord = word;
        }
    }

    synchronized boolean isKnown(final String key) {
        final Entry entry = mEntries.get(key);
        return entry != null && entry.mCount >= MIN_COUNT;
    }

    /** @return copies of the known words that start with the key. */
    synchronized List<Entry> findByPrefix(final String key) {
        final List<Entry> entries = new ArrayList<>();
        for (final Entry entry : mEntries.values()) {
            if (entry.mCount >= MIN_COUNT && entry.mKey.startsWith(key)) {
                entries.add(new Entry(entry.mKey, entry.mWord, entry.mCount));
            }
        }
        return entries;
    }

    public synchronized boolean isEmpty() {
        return mEntries.isEmpty();
    }

    public synchronized void clear() {
        mEntries.clear();
        mIsChanged = false;
        if (mFile.exists() && !mFile.delete()) {
            Log.e(TAG, "Can't delete the learned words");
        }
    }

    synchronized void save() {
        if (!mIsChanged) {
            return;
        }
        mIsChanged = false;
        final File newFile = new File(mFile.getPath() + ".new");
        try (Writer writer = new OutputStreamWriter(new FileOutputStream(newFile),
                StandardCharsets.UTF_8)) {
            for (final Entry entry : mEntries.values()) {
                writer.write(entry.mWord + " " + entry.mCount + "\n");
            }
        } catch (final IOException e) {
            Log.e(TAG, "Can't save the learned words", e);
            return;
        }
        if (!newFile.renameTo(mFile)) {
            Log.e(TAG, "Can't replace the learned words");
        }
    }
}
