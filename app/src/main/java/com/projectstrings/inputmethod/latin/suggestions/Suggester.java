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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Finds the words that the user may want, from what is typed so far. */
final class Suggester {
    static final int MAX_SUGGESTIONS = 3;

    // The frequencies in the word list go from 0 to 222. These are added to them.
    private static final int BONUS_SAME_LETTERS = 200;
    private static final int BONUS_SAME_LETTERS_OF_KNOWN_WORD = 40;
    private static final int BONUS_COMPLETION = 50;
    private static final int BONUS_CORRECTION = 60;
    private static final int BONUS_LEARNED = 180;
    private static final int PENALTY_CORRECTED_START = 100;
    private static final int PENALTY_HAS_COMPLETIONS = 60;
    private static final int PENALTY_FIRST_LETTER = 30;
    private static final int PENALTY_SWAPPED = 10;
    private static final int PENALTY_DOUBLE_LETTER = -10;
    private static final int PENALTY_NEAR_KEY = 25;
    private static final int PENALTY_VOWEL = 20;
    private static final int PENALTY_EXTRA_LETTER = 20;
    private static final int PENALTY_MISSING_LETTER = 25;
    private static final int PENALTY_OTHER_LETTER = 45;
    private static final int PENALTY_TWO_MISTAKES = 35;

    /** A word that is this much more frequent is meant, as in "cant" and "can't". */
    private static final int MUCH_MORE_FREQUENT = 70;
    private static final int MIN_COMPLETION_FREQUENCY = 50;
    /** Only abbreviations like "USA" are clear without the capital letters. */
    private static final int MIN_ABBREVIATION_FREQUENCY = 85;
    private static final int MIN_LENGTH_FOR_CORRECTED_START = 4;
    private static final int MIN_LENGTH_FOR_TWO_MISTAKES = 6;

    // When a correction is safe enough to be made without asking.
    private static final int MIN_LENGTH_TO_CORRECT = 3;
    private static final int MIN_SCORE_TO_CORRECT = 85;
    private static final int MIN_SCORE_TO_CORRECT_NAME = 130;
    private static final int MIN_LEAD_TO_CORRECT = 10;
    private static final int MIN_LENGTH_TO_CORRECT_TWO_MISTAKES = 7;

    private static final String[] KEY_ROWS = { "qwertyuiop", "asdfghjkl", "zxcvbnm" };
    private static final String VOWELS = "aeiouy";

    static final class Result {
        static final Result EMPTY = new Result("", Collections.emptyList(), null, true);

        final String mTyped;
        /** The best one first, without the typed word itself. */
        final List<String> mSuggestions;
        /** The word that almost certainly was meant, or null. */
        final String mCorrection;
        final boolean mIsKnown;

        Result(final String typed, final List<String> suggestions, final String correction,
                final boolean isKnown) {
            mTyped = typed;
            mSuggestions = suggestions;
            mCorrection = correction;
            mIsKnown = isKnown;
        }
    }

    private final WordList mWords;
    /** Null while the device is locked after a restart. */
    private final LearnedWords mLearnedWords;

    Suggester(final WordList words, final LearnedWords learnedWords) {
        mWords = words;
        mLearnedWords = learnedWords;
    }

    boolean isInWordList(final String word) {
        final String key = WordList.getKey(word);
        final int index = mWords.findStart(key);
        return key.isEmpty()
                || (index < mWords.size() && mWords.getKeyLength(index) == key.length()
                        && index < mWords.findEnd(key));
    }

    /** @param isSentenceStart whether the word has a capital letter anyway. */
    Result suggest(final String typed, final boolean isSentenceStart) {
        final String key = WordList.getKey(typed);
        if (key.isEmpty()) {
            return Result.EMPTY;
        }
        return new Search(typed, key, isSentenceStart).run();
    }

    /** The work for one typed word. */
    private final class Search {
        private final String mTyped;
        private final String mKey;
        private final boolean mIsSentenceStart;
        private final Map<String, Integer> mScores = new HashMap<>();
        /** Whole words with a mistake or two, and how sure they are. */
        private final Map<String, Integer> mCorrections = new HashMap<>();

        Search(final String typed, final String key, final boolean isSentenceStart) {
            mIsSentenceStart = isSentenceStart;
            mTyped = typed;
            mKey = key;
        }

        Result run() {
            // Look for the same letters first: the word itself, or "don't" for "dont".
            int typedFrequency = -1;
            int bestFrequency = -1;
            String bestWord = null;
            final int start = mWords.findStart(mKey);
            for (int i = start; i < mWords.size() && isKeyAt(i, mKey); i++) {
                final int frequency = mWords.getFrequency(i);
                final String word = mWords.getWord(i);
                if (isTyped(word)) {
                    typedFrequency = Math.max(typedFrequency, frequency);
                } else if (frequency > bestFrequency && frequency > 0
                        && (word.length() == 1 || frequency >= MIN_ABBREVIATION_FREQUENCY
                                || !word.equals(word.toUpperCase(Locale.ROOT)))) {
                    bestFrequency = frequency;
                    bestWord = word;
                }
            }
            final boolean isLearned = mLearnedWords != null && mLearnedWords.isKnown(mKey);
            final boolean isKnown = isLearned || typedFrequency >= 0;
            String correction = null;
            if (bestWord != null) {
                final boolean isMeant = !isLearned
                        && bestFrequency >= typedFrequency + MUCH_MORE_FREQUENT;
                addScore(bestWord, bestFrequency + (isMeant || !isKnown ? BONUS_SAME_LETTERS
                        : BONUS_SAME_LETTERS_OF_KNOWN_WORD));
                if (isMeant) {
                    correction = bestWord;
                }
            }

            final int completionFrequency =
                    addBest(start, mWords.findEnd(mKey), BONUS_COMPLETION, mKey.length());
            if (mLearnedWords != null) {
                for (final LearnedWords.Entry entry : mLearnedWords.findByPrefix(mKey)) {
                    addScore(entry.mWord, BONUS_LEARNED + Math.min(entry.mCount, 10) * 8);
                }
            }
            if (mKey.length() > 1 && !isKnown) {
                addCorrections(completionFrequency >= MIN_COMPLETION_FREQUENCY
                        ? PENALTY_HAS_COMPLETIONS : 0);
                if (correction == null) {
                    correction = getSafeCorrection();
                }
            }

            final List<Map.Entry<String, Integer>> entries = new ArrayList<>(mScores.entrySet());
            Collections.sort(entries, (a, b) -> a.getValue().equals(b.getValue())
                    ? a.getKey().compareTo(b.getKey()) : b.getValue() - a.getValue());
            final List<String> suggestions = new ArrayList<>();
            if (correction != null) {
                correction = matchCase(correction);
                suggestions.add(correction);
            }
            for (final Map.Entry<String, Integer> entry : entries) {
                final String word = matchCase(entry.getKey());
                if (suggestions.size() < MAX_SUGGESTIONS && !word.equals(mTyped)
                        && !containsIgnoringCase(suggestions, word)) {
                    suggestions.add(word);
                }
            }
            return new Result(mTyped, suggestions, correction, isKnown);
        }

        private boolean containsIgnoringCase(final List<String> words, final String word) {
            for (final String other : words) {
                if (other.equalsIgnoreCase(word)) {
                    return true;
                }
            }
            return false;
        }

        private boolean isKeyAt(final int index, final String key) {
            if (mWords.getKeyLength(index) != key.length()) {
                return false;
            }
            for (int i = 0; i < key.length(); i++) {
                if (mWords.getKeyChar(index, i) != key.charAt(i)) {
                    return false;
                }
            }
            return true;
        }

        /** @return true if this is what was typed, apart from capital letters that are extra. */
        private boolean isTyped(final String word) {
            final String typed = mTyped.replace('’', '\'');
            return word.equals(typed) || word.equals(typed.toLowerCase(Locale.ROOT))
                    || (isAllCaps() && word.equalsIgnoreCase(typed))
                    // "iPhone" is fine for "Iphone" only as a correction, but "Paris" is "Paris".
                    || word.equals(capitalize(typed.toLowerCase(Locale.ROOT)))
                            && Character.isUpperCase(typed.charAt(0));
        }

        private boolean isAllCaps() {
            return mTyped.length() > 1 && mTyped.equals(mTyped.toUpperCase(Locale.ROOT));
        }

        private String matchCase(final String word) {
            if (isAllCaps()) {
                return word.toUpperCase(Locale.ROOT);
            }
            return Character.isUpperCase(mTyped.charAt(0)) ? capitalize(word) : word;
        }

        private String capitalize(final String word) {
            return Character.toUpperCase(word.charAt(0)) + word.substring(1);
        }

        private void addScore(final String word, final int score) {
            final Integer oldScore = mScores.get(word);
            if (oldScore == null || oldScore < score) {
                mScores.put(word, score);
            }
        }

        /**
         * Adds the most frequent words of a range.
         * @param length words with this many letters are left out.
         * @return the highest frequency.
         */
        private int addBest(final int start, final int end, final int bonus, final int length) {
            final int[] best = new int[MAX_SUGGESTIONS + 1];
            int size = 0;
            for (int i = start; i < end; i++) {
                final int frequency = mWords.getFrequency(i);
                if (frequency == 0 || mWords.getKeyLength(i) == length || (size == best.length
                        && frequency <= mWords.getFrequency(best[size - 1]))) {
                    continue;
                }
                int position = size < best.length ? size++ : size - 1;
                while (position > 0 && mWords.getFrequency(best[position - 1]) < frequency) {
                    best[position] = best[position - 1];
                    position--;
                }
                best[position] = i;
            }
            for (int i = 0; i < size; i++) {
                addScore(mWords.getWord(best[i]), mWords.getFrequency(best[i]) + bonus);
            }
            return size == 0 ? 0 : mWords.getFrequency(best[0]);
        }

        /** Adds the words that differ from the typed one by a mistake or two. */
        private void addCorrections(final int extraPenalty) {
            final Set<String> tried = new HashSet<>();
            tried.add(mKey);
            final int length = mKey.length();
            // The likely mistakes come first, because each word is tried only once.
            for (int i = 0; i < length - 1; i++) {
                if (mKey.charAt(i) != mKey.charAt(i + 1)) {
                    tryKey(tried, mKey.substring(0, i) + mKey.charAt(i + 1) + mKey.charAt(i)
                            + mKey.substring(i + 2), i, PENALTY_SWAPPED, extraPenalty);
                }
            }
            for (int i = 0; i < length; i++) {
                final boolean isDouble = i > 0 && mKey.charAt(i) == mKey.charAt(i - 1);
                tryKey(tried, mKey.substring(0, i) + mKey.substring(i + 1), i,
                        isDouble ? PENALTY_DOUBLE_LETTER : PENALTY_EXTRA_LETTER, extraPenalty);
            }
            for (int i = 0; i <= length; i++) {
                for (char c = 'a'; c <= 'z'; c++) {
                    final boolean isDouble = (i > 0 && mKey.charAt(i - 1) == c)
                            || (i < length && mKey.charAt(i) == c);
                    tryKey(tried, mKey.substring(0, i) + c + mKey.substring(i), i,
                            isDouble ? PENALTY_DOUBLE_LETTER : PENALTY_MISSING_LETTER,
                            extraPenalty);
                    if (i < length) {
                        final char typed = mKey.charAt(i);
                        tryKey(tried, mKey.substring(0, i) + c + mKey.substring(i + 1), i,
                                isNear(typed, c) ? PENALTY_NEAR_KEY
                                        : VOWELS.indexOf(typed) >= 0 && VOWELS.indexOf(c) >= 0
                                        ? PENALTY_VOWEL : PENALTY_OTHER_LETTER, extraPenalty);
                    }
                }
            }
            if (length >= MIN_LENGTH_FOR_TWO_MISTAKES && getSafeCorrection() == null) {
                addWordsWithTwoMistakes(extraPenalty);
            }
        }

        private void tryKey(final Set<String> tried, final String key, final int position,
                final int mistakePenalty, final int extraPenalty) {
            if (key.isEmpty() || !tried.add(key)) {
                return;
            }
            final int penalty = mistakePenalty + (position == 0 && mistakePenalty != PENALTY_SWAPPED
                    ? PENALTY_FIRST_LETTER : 0);
            final int start = mWords.findStart(key);
            int i = start;
            for (; i < mWords.size() && isKeyAt(i, key); i++) {
                // Without the last letter, it may just be a longer word that isn't finished.
                addCorrection(i, penalty, extraPenalty, mistakePenalty != PENALTY_EXTRA_LETTER
                        || position < mKey.length() - 1);
            }
            if (key.length() >= MIN_LENGTH_FOR_CORRECTED_START) {
                addBest(i, mWords.findEnd(key),
                        BONUS_CORRECTION - PENALTY_CORRECTED_START - penalty - extraPenalty,
                        key.length());
            }
        }

        private void addCorrection(final int index, final int penalty, final int extraPenalty,
                final boolean isSafe) {
            final int frequency = mWords.getFrequency(index);
            if (frequency > 0) {
                final String word = mWords.getWord(index);
                addScore(word, frequency + BONUS_CORRECTION - penalty - extraPenalty);
                final Integer old = mCorrections.get(word);
                if (isSafe && (old == null || old < frequency - penalty)) {
                    mCorrections.put(word, frequency - penalty);
                }
            }
        }

        /** The first letter is nearly always right, so only words with the same one are tried. */
        private void addWordsWithTwoMistakes(final int extraPenalty) {
            final String first = mKey.substring(0, 1);
            final int end = mWords.findEnd(first);
            final int[][] rows = new int[3][mKey.length() + 1];
            for (int i = mWords.findStart(first); i < end; i++) {
                if (Math.abs(mWords.getKeyLength(i) - mKey.length()) <= 2
                        && mWords.getFrequency(i) >= MIN_COMPLETION_FREQUENCY
                        && hasTwoMistakes(i, rows)) {
                    addCorrection(i, PENALTY_TWO_MISTAKES, extraPenalty,
                            mKey.length() >= MIN_LENGTH_TO_CORRECT_TWO_MISTAKES);
                }
            }
        }

        /** @return true if at most two letters are missing, extra, wrong or swapped. */
        private boolean hasTwoMistakes(final int index, final int[][] rows) {
            final int length = mKey.length();
            int[] beforePrevious = rows[0];
            int[] previous = rows[1];
            int[] current = rows[2];
            for (int j = 0; j <= length; j++) {
                previous[j] = j;
            }
            final int wordLength = mWords.getKeyLength(index);
            for (int i = 1; i <= wordLength; i++) {
                final char c = mWords.getKeyChar(index, i - 1);
                current[0] = i;
                int smallest = i;
                for (int j = 1; j <= length; j++) {
                    int distance = Math.min(Math.min(previous[j], current[j - 1]) + 1,
                            previous[j - 1] + (mKey.charAt(j - 1) == c ? 0 : 1));
                    if (i > 1 && j > 1 && mKey.charAt(j - 2) == c
                            && mKey.charAt(j - 1) == mWords.getKeyChar(index, i - 2)) {
                        distance = Math.min(distance, beforePrevious[j - 2] + 1);
                    }
                    current[j] = distance;
                    smallest = Math.min(smallest, distance);
                }
                if (smallest > 2) {
                    return false;
                }
                final int[] oldest = beforePrevious;
                beforePrevious = previous;
                previous = current;
                current = oldest;
            }
            return previous[length] <= 2;
        }

        /** @return the word to put in place of the typed one without asking, or null. */
        private String getSafeCorrection() {
            if (mKey.length() < MIN_LENGTH_TO_CORRECT) {
                return null;
            }
            String best = null;
            int bestScore = 0;
            int secondScore = 0;
            for (final Map.Entry<String, Integer> entry : mCorrections.entrySet()) {
                final int score = entry.getValue();
                if (score > bestScore) {
                    secondScore = bestScore;
                    bestScore = score;
                    best = entry.getKey();
                } else {
                    secondScore = Math.max(secondScore, score);
                }
            }
            // A capital letter may be a name.
            final int minScore = !mIsSentenceStart && Character.isUpperCase(mTyped.charAt(0))
                    ? MIN_SCORE_TO_CORRECT_NAME : MIN_SCORE_TO_CORRECT;
            return bestScore >= minScore && bestScore - secondScore >= MIN_LEAD_TO_CORRECT
                    ? best : null;
        }
    }

    private static boolean isNear(final char a, final char b) {
        for (int row = 0; row < KEY_ROWS.length; row++) {
            final int column = KEY_ROWS[row].indexOf(a);
            if (column < 0) {
                continue;
            }
            for (int otherRow = 0; otherRow < KEY_ROWS.length; otherRow++) {
                final int otherColumn = KEY_ROWS[otherRow].indexOf(b);
                if (otherColumn >= 0) {
                    // Every row is half a key further to the right than the one above.
                    final float distance = column + row / 2f - otherColumn - otherRow / 2f;
                    return Math.abs(row - otherRow) <= 1 && Math.abs(distance) <= 1;
                }
            }
        }
        return false;
    }
}
