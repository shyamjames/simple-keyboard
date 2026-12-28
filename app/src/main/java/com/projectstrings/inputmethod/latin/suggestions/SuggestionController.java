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
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.UserManager;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.latin.RichInputConnection;
import com.projectstrings.inputmethod.latin.common.Constants;
import com.projectstrings.inputmethod.latin.settings.SettingsValues;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Keeps the suggestion bar up to date while the user types, and puts the words into the text. */
public final class SuggestionController implements SuggestionBarView.OnSuggestionListener {
    public interface Host {
        void commitSuggestion(int lengthToReplace, String text);
        void onSuggestionPressed();
        void launchSettings();
        void launchAppearanceSettings();
    }

    private static final String TAG = SuggestionController.class.getSimpleName();
    /** The only language with a word list so far. */
    private static final String LANGUAGE = "en";
    private static final String WORD_ENDS = " \n.,!?;:)\"";
    private static final String WORD_ENDS_THAT_CORRECT = " .,!?;:)\"";
    private static final String PUNCTUATION_WITHOUT_SPACE = ".,!?;:)";
    private static final int MIN_LENGTH_TO_LEARN = 2;
    private static final int MAX_LENGTH_TO_LEARN = 30;

    private final Context mContext;
    private final RichInputConnection mConnection;
    private final Host mHost;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService mExecutor = Executors.newSingleThreadExecutor();

    private SuggestionBarView mBarView;
    private volatile WordList mWords;
    private volatile Suggester mSuggester;
    private volatile LearnedWords mLearnedWords;
    private volatile int mGeneration;

    private boolean mIsActive;
    private boolean mCanCorrect;
    private boolean mCanLearn;
    private boolean mCanAddSpace;

    private Suggester.Result mResult = Suggester.Result.EMPTY;
    private List<String> mShownWords = Collections.emptyList();
    /** Words that the user brought back after a correction. They stay as they are. */
    private final Set<String> mKeptWords = new HashSet<>();

    // What the last key did. It is over when the cursor is somewhere else.
    private int mMarkedPosition;
    private boolean mHasAddedSpace;
    private String mTextBeforeCorrection;
    private String mTextAfterCorrection;

    public SuggestionController(final Context context, final RichInputConnection connection,
            final Host host) {
        mContext = context;
        mConnection = connection;
        mHost = host;
    }

    public void setBarView(final SuggestionBarView barView) {
        mBarView = barView;
        barView.setListener(this);
    }

    /** Call this when another text field, language or setting may be in use. */
    public void onStartInput(final SettingsValues settings, final EditorInfo editorInfo,
            final Locale locale, final boolean isKeyboardVisible, final int backgroundColor,
            final Typeface typeface) {
        mIsActive = isKeyboardVisible && settings.mShowSuggestions
                && settings.mInputAttributes.mShouldShowSuggestions
                && LANGUAGE.equals(locale.getLanguage());
        mCanCorrect = mIsActive && settings.mAutoCorrect
                && !settings.mInputAttributes.mInputTypeNoAutoCorrect;
        mCanLearn = mIsActive && settings.mLearnWords && editorInfo != null
                && (editorInfo.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) == 0;
        mCanAddSpace = settings.mInputAttributes.mShouldInsertSpacesAutomatically;
        clearMark();
        if (mBarView == null) {
            return;
        }
        mBarView.setVisibility(mIsActive ? View.VISIBLE : View.GONE);
        if (mIsActive) {
            mBarView.setStyle(backgroundColor, typeface);
            show(Suggester.Result.EMPTY);
            if (mSuggester == null || mLearnedWords == null) {
                mExecutor.execute(this::load);
            }
            update();
        }
    }

    public void onFinishInput() {
        mGeneration++;
        final LearnedWords learnedWords = mLearnedWords;
        if (learnedWords != null) {
            mExecutor.execute(learnedWords::save);
        }
    }

    public void onDestroy() {
        onFinishInput();
        mExecutor.shutdown();
    }

    /** @return the height that the bar adds to the keyboard. */
    public int getBarHeight() {
        return mBarView != null && mBarView.getVisibility() == View.VISIBLE
                ? mBarView.getHeight() : 0;
    }

    private void load() {
        if (mWords == null) {
            try (InputStream stream = mContext.getResources().openRawResource(R.raw.words_en)) {
                mWords = new WordList(stream);
            } catch (final IOException e) {
                Log.e(TAG, "Can't read the word list", e);
                return;
            }
        }
        // The learned words can't be read until the device was unlocked after a restart.
        if (mLearnedWords == null
                && mContext.getSystemService(UserManager.class).isUserUnlocked()) {
            mLearnedWords = LearnedWords.getInstance(mContext);
        }
        mSuggester = new Suggester(mWords, mLearnedWords);
        mMainHandler.post(this::update);
    }

    /** Call this after the text before the cursor has changed. */
    public void update() {
        final Suggester suggester = mSuggester;
        if (!mIsActive || suggester == null) {
            return;
        }
        final String word = mConnection.getWordAtCursor();
        final boolean isSentenceStart = mConnection.isSentenceStart(word);
        final int generation = ++mGeneration;
        if (word.isEmpty()) {
            show(Suggester.Result.EMPTY);
            return;
        }
        if (word.equals(mResult.mTyped)) {
            return;
        }
        mExecutor.execute(() -> {
            if (generation != mGeneration) {
                return;
            }
            final Suggester.Result result = suggester.suggest(word, isSentenceStart);
            mMainHandler.post(() -> {
                if (generation == mGeneration) {
                    show(result);
                }
            });
        });
    }

    private void show(final Suggester.Result result) {
        mResult = result;
        final boolean isCorrected = getCorrection(result) != null;
        final List<String> words = new ArrayList<>(result.mSuggestions);
        if (isCorrected) {
            // The typed word has to be there too, for keeping it.
            words.add(Math.min(1, words.size()), result.mTyped);
        }
        mShownWords = words.subList(0, Math.min(words.size(), Suggester.MAX_SUGGESTIONS));
        final List<String> labels = new ArrayList<>(mShownWords);
        if (isCorrected) {
            labels.set(1, "“" + result.mTyped + "”");
        }
        mBarView.showWords(labels, isCorrected);
    }

    /** @return the word that the space key puts in, or null. */
    private String getCorrection(final Suggester.Result result) {
        return mCanCorrect && !mKeptWords.contains(result.mTyped) ? result.mCorrection : null;
    }

    @Override
    public void onSuggestionClick(final int index) {
        final String typed = mConnection.getWordAtCursor();
        if (index >= mShownWords.size() || !typed.equals(mResult.mTyped)) {
            // The text has changed in the meantime.
            return;
        }
        final String word = mShownWords.get(index);
        if (word.equals(typed)) {
            keep(typed);
        } else if (mCanLearn && mLearnedWords != null && !mSuggester.isInWordList(word)) {
            mLearnedWords.add(word, 1);
        }
        mHost.onSuggestionPressed();
        final boolean addsSpace = mCanAddSpace && !mConnection.isSpaceAfterCursor();
        mHost.commitSuggestion(typed.length(), addsSpace ? word + " " : word);
        clearMark();
        mHasAddedSpace = addsSpace;
        mMarkedPosition = mConnection.getExpectedSelectionEnd();
    }

    @Override
    public void onSettingsClick() {
        mHost.onSuggestionPressed();
        mHost.launchSettings();
    }

    @Override
    public void onAppearanceClick() {
        mHost.onSuggestionPressed();
        mHost.launchAppearanceSettings();
    }

    private void keep(final String word) {
        mKeptWords.add(word);
        if (mCanLearn && mLearnedWords != null) {
            mLearnedWords.add(word, LearnedWords.MIN_COUNT);
        }
    }

    private void clearMark() {
        mHasAddedSpace = false;
        mTextBeforeCorrection = null;
        mTextAfterCorrection = null;
    }

    /**
     * Call this before a key does its work.
     * @return true if there is nothing left to do for the key.
     */
    public boolean onKey(final int code, final boolean isKeyRepeat) {
        if (!mIsActive) {
            return false;
        }
        final boolean isAtMark = !mConnection.hasSelection()
                && mConnection.getExpectedSelectionEnd() == mMarkedPosition;
        final boolean hasAddedSpace = isAtMark && mHasAddedSpace && mConnection.endsWith(" ");
        final String textBefore = mTextBeforeCorrection;
        final String textAfter = mTextAfterCorrection;
        if (code == Constants.CODE_SHIFT || code == Constants.CODE_SWITCH_ALPHA_SYMBOL) {
            // The user is on the way to a punctuation mark.
            return false;
        }
        clearMark();
        if (hasAddedSpace) {
            if (code == Constants.CODE_SPACE && !isKeyRepeat) {
                return true;
            }
            if (PUNCTUATION_WITHOUT_SPACE.indexOf(code) >= 0) {
                mConnection.deleteTextBeforeCursor(1);
                return false;
            }
        }
        if (code == Constants.CODE_DELETE && !isKeyRepeat && isAtMark && textAfter != null
                && mConnection.endsWith(textAfter)) {
            // Bring back what was typed. It counts as a word from now on.
            keep(textBefore.substring(0, textBefore.length() - 1));
            mHost.commitSuggestion(textAfter.length(), textBefore);
            return true;
        }
        if (WORD_ENDS.indexOf(code) >= 0) {
            onWordEnd((char) code);
        }
        return false;
    }

    private void onWordEnd(final char end) {
        final String word = mConnection.getWordAtCursor();
        final Suggester suggester = mSuggester;
        if (word.isEmpty() || suggester == null) {
            return;
        }
        final Suggester.Result result =
                word.equals(mResult.mTyped) ? mResult
                        : suggester.suggest(word, mConnection.isSentenceStart(word));
        final String correction = getCorrection(result);
        if (correction != null && WORD_ENDS_THAT_CORRECT.indexOf(end) >= 0) {
            mHost.commitSuggestion(word.length(), correction);
            mTextBeforeCorrection = word + end;
            mTextAfterCorrection = correction + end;
            mMarkedPosition = mConnection.getExpectedSelectionEnd()
                    + (mConnection.hasCursorPosition() ? 1 : 0);
            return;
        }
        if (mCanLearn && mLearnedWords != null && word.length() >= MIN_LENGTH_TO_LEARN
                && word.length() <= MAX_LENGTH_TO_LEARN && !suggester.isInWordList(word)
                // What looks like a mistake is not worth keeping.
                && result.mCorrection == null) {
            mLearnedWords.add(word, 1);
        }
    }
}
