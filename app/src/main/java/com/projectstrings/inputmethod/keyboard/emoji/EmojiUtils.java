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

/**
 * Finds out how long an emoji is, so that backspace deletes a whole one. An emoji can consist of
 * many code points, and the Unicode data of old Android versions doesn't know the newer ones.
 */
public final class EmojiUtils {
    private static final int ZERO_WIDTH_JOINER = 0x200D;
    private static final int VARIATION_SELECTOR = 0xFE0F;
    private static final int KEYCAP = 0x20E3;

    private EmojiUtils() {
        // This utility class is not publicly instantiable.
    }

    /**
     * @return the number of chars of the emoji at the end of the text, or 0 if there is none.
     */
    public static int getEmojiLengthAtEnd(final CharSequence text) {
        final int end = text.length();
        if (end == 0) {
            return 0;
        }
        final int last = Character.codePointBefore(text, end);
        if (isRegionalIndicator(last)) {
            return getFlagLength(text, end);
        }
        if (last == KEYCAP) {
            return getKeycapLength(text, end);
        }
        int start = getElementStart(text, end);
        if (start < 0) {
            return 0;
        }
        // Families, professions and others are several emojis with a joiner between them.
        while (start > 1 && text.charAt(start - 1) == ZERO_WIDTH_JOINER) {
            final int previousStart = getElementStart(text, start - 1);
            if (previousStart < 0) {
                break;
            }
            start = previousStart;
        }
        return end - start;
    }

    /** @return the start of one emoji with its modifiers, or -1 if there is none. */
    private static int getElementStart(final CharSequence text, final int end) {
        int pos = end;
        while (pos > 0) {
            final int codePoint = Character.codePointBefore(text, pos);
            pos -= Character.charCount(codePoint);
            if (codePoint == VARIATION_SELECTOR || isTag(codePoint)) {
                continue;
            }
            if (isSkinTone(codePoint) && pos > 0
                    && isPictograph(Character.codePointBefore(text, pos))) {
                continue;
            }
            return isPictograph(codePoint) ? pos : -1;
        }
        return -1;
    }

    private static int getFlagLength(final CharSequence text, final int end) {
        int count = 0;
        for (int pos = end; pos > 0; pos -= 2, count++) {
            if (!isRegionalIndicator(Character.codePointBefore(text, pos))) {
                break;
            }
        }
        // Flags are pairs. An odd one at the end is not a flag yet.
        return count % 2 == 0 ? 4 : 2;
    }

    private static int getKeycapLength(final CharSequence text, final int end) {
        int pos = end - 1;
        if (pos > 0 && text.charAt(pos - 1) == VARIATION_SELECTOR) {
            pos--;
        }
        if (pos == 0) {
            return 0;
        }
        final char base = text.charAt(pos - 1);
        return (base >= '0' && base <= '9') || base == '#' || base == '*' ? end - pos + 1 : 0;
    }

    private static boolean isRegionalIndicator(final int codePoint) {
        return codePoint >= 0x1F1E6 && codePoint <= 0x1F1FF;
    }

    private static boolean isSkinTone(final int codePoint) {
        return codePoint >= 0x1F3FB && codePoint <= 0x1F3FF;
    }

    /** Tags select the flags of regions like Scotland. */
    private static boolean isTag(final int codePoint) {
        return codePoint >= 0xE0020 && codePoint <= 0xE007F;
    }

    private static boolean isPictograph(final int codePoint) {
        return (codePoint >= 0x1F000 && codePoint <= 0x1FAFF && !isRegionalIndicator(codePoint))
                || (codePoint >= 0x2190 && codePoint <= 0x2BFF)
                || codePoint == 0xA9 || codePoint == 0xAE
                || codePoint == 0x203C || codePoint == 0x2049
                || codePoint == 0x2122 || codePoint == 0x2139
                || codePoint == 0x3030 || codePoint == 0x303D
                || codePoint == 0x3297 || codePoint == 0x3299;
    }
}
