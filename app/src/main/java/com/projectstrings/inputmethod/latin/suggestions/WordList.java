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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;

/**
 * A sorted list of words with their frequencies, made by tools/word_list.py. It stays in one array
 * of bytes, because that many strings would take a lot of memory.
 */
final class WordList {
    private static final int INITIAL_CAPACITY = 200000;

    private final byte[] mData;
    private int[] mStarts = new int[INITIAL_CAPACITY];
    private byte[] mKeyLengths = new byte[INITIAL_CAPACITY];
    private byte[] mFrequencies = new byte[INITIAL_CAPACITY];
    private int mSize;

    WordList(final InputStream stream) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 21);
        final byte[] buffer = new byte[1 << 16];
        int length;
        while ((length = stream.read(buffer)) > 0) {
            out.write(buffer, 0, length);
        }
        mData = out.toByteArray();
        int start = indexOf('\n', 0) + 1; // The first line tells where the words come from.
        while (start < mData.length) {
            final int keyEnd = indexOf(',', start);
            int position = keyEnd + 1;
            int frequency = 0;
            while (mData[position] >= '0' && mData[position] <= '9') {
                frequency = frequency * 10 + mData[position++] - '0';
            }
            add(start, keyEnd - start, frequency);
            start = indexOf('\n', position) + 1;
        }
    }

    private int indexOf(final char c, final int start) {
        int i = start;
        while (mData[i] != c) {
            i++;
        }
        return i;
    }

    private void add(final int start, final int keyLength, final int frequency) {
        if (mSize == mStarts.length) {
            mStarts = Arrays.copyOf(mStarts, mSize * 2);
            mKeyLengths = Arrays.copyOf(mKeyLengths, mSize * 2);
            mFrequencies = Arrays.copyOf(mFrequencies, mSize * 2);
        }
        mStarts[mSize] = start;
        mKeyLengths[mSize] = (byte) keyLength;
        mFrequencies[mSize++] = (byte) frequency;
    }

    /** @return the word with only the letters a to z, or an empty string if it has others. */
    static String getKey(final String word) {
        final String plain = Normalizer.normalize(word, Normalizer.Form.NFD)
                .toLowerCase(Locale.ROOT);
        final StringBuilder key = new StringBuilder(plain.length());
        for (int i = 0; i < plain.length(); i++) {
            final char c = plain.charAt(i);
            if (c >= 'a' && c <= 'z') {
                key.append(c);
            } else if (c != '\'' && c != '’' && Character.getType(c) != Character.NON_SPACING_MARK) {
                return "";
            }
        }
        return key.toString();
    }

    int size() {
        return mSize;
    }

    int getFrequency(final int index) {
        return mFrequencies[index] & 0xFF;
    }

    int getKeyLength(final int index) {
        return mKeyLengths[index];
    }

    char getKeyChar(final int index, final int position) {
        return (char) mData[mStarts[index] + position];
    }

    String getWord(final int index) {
        int start = mStarts[index];
        int end = start + mKeyLengths[index];
        int position = end + 1;
        while (mData[position] >= '0' && mData[position] <= '9') {
            position++;
        }
        if (mData[position] == ',') {
            start = position + 1;
            end = indexOf('\n', start);
        }
        return new String(mData, start, end - start, StandardCharsets.UTF_8);
    }

    /** @return the first index with a key that isn't before the given one. */
    int findStart(final CharSequence key) {
        return find(key, false /* isAfterPrefix */);
    }

    /** @return the first index after the keys that start with the given one. */
    int findEnd(final CharSequence key) {
        return find(key, true /* isAfterPrefix */);
    }

    private int find(final CharSequence key, final boolean isAfterPrefix) {
        int low = 0;
        int high = mSize;
        while (low < high) {
            final int middle = (low + high) >>> 1;
            final int order = compare(middle, key);
            if (order < 0 || (isAfterPrefix && order == 0)) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        return low;
    }

    /** @return 0 if the key at the index starts with the given one. */
    private int compare(final int index, final CharSequence key) {
        final int start = mStarts[index];
        final int keyLength = mKeyLengths[index];
        for (int i = 0; i < key.length(); i++) {
            if (i == keyLength) {
                return -1;
            }
            final int difference = mData[start + i] - key.charAt(i);
            if (difference != 0) {
                return difference;
            }
        }
        return 0;
    }
}
