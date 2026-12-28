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

package com.projectstrings.inputmethod.keyboard.internal;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.SoundPool;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.compat.PreferenceManagerCompat;
import com.projectstrings.inputmethod.latin.AudioAndHapticFeedbackManager;
import com.projectstrings.inputmethod.latin.common.Constants;
import com.projectstrings.inputmethod.latin.settings.Settings;

import java.util.Random;

/**
 * Sounds of the typewriter themes. They have their own switch on the keyboard, which is
 * independent of the "Sound on keypress" setting. Like all key sounds, they are silent while the
 * phone is in silent or vibration mode.
 */
public final class TypewriterSounds {
    private static final int[] KEY_SOUNDS = {
        R.raw.typewriter_key_1, R.raw.typewriter_key_2,
        R.raw.typewriter_key_3, R.raw.typewriter_key_4,
        R.raw.typewriter_key_5, R.raw.typewriter_key_6,
    };
    /** The type falls back into its place. */
    private static final int[] RELEASE_SOUNDS = {
        R.raw.typewriter_release_1, R.raw.typewriter_release_2, R.raw.typewriter_release_3,
    };
    /** Volume of all the sounds, relative to the system sounds of the phone. */
    private static final float VOLUME = 0.5f;
    private static final int MAX_STREAMS = 6;

    private final Context mContext;
    private final SharedPreferences mPrefs;
    private final Random mRandom = new Random();
    private final int[] mKeyIds = new int[KEY_SOUNDS.length];
    private SoundPool mSoundPool;
    private int mSpaceId;
    private int mDeleteId;
    private int mShiftId;
    private int mEnterId;
    private final int[] mReleaseIds = new int[RELEASE_SOUNDS.length];
    private int mLastKey;
    private boolean mEnabled;

    public TypewriterSounds(final Context context) {
        mContext = context;
        mPrefs = PreferenceManagerCompat.getDeviceSharedPreferences(context);
        mEnabled = mPrefs.getBoolean(Settings.PREF_TYPEWRITER_SOUND, true);
    }

    public void load() {
        if (mSoundPool != null) {
            return;
        }
        mSoundPool = new SoundPool.Builder()
                .setMaxStreams(MAX_STREAMS)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();
        for (int i = 0; i < KEY_SOUNDS.length; i++) {
            mKeyIds[i] = mSoundPool.load(mContext, KEY_SOUNDS[i], 1);
        }
        mSpaceId = mSoundPool.load(mContext, R.raw.typewriter_space, 1);
        mDeleteId = mSoundPool.load(mContext, R.raw.typewriter_delete, 1);
        mShiftId = mSoundPool.load(mContext, R.raw.typewriter_shift, 1);
        mEnterId = mSoundPool.load(mContext, R.raw.typewriter_enter, 1);
        for (int i = 0; i < RELEASE_SOUNDS.length; i++) {
            mReleaseIds[i] = mSoundPool.load(mContext, RELEASE_SOUNDS[i], 1);
        }
    }

    public void release() {
        if (mSoundPool != null) {
            mSoundPool.release();
            mSoundPool = null;
        }
    }

    public boolean isEnabled() {
        return mEnabled;
    }

    /** Turns the sounds on or off, and remembers it. */
    public void toggle() {
        mEnabled = !mEnabled;
        mPrefs.edit().putBoolean(Settings.PREF_TYPEWRITER_SOUND, mEnabled).apply();
        // Let the user hear what was turned on.
        onKeyPressed(Constants.CODE_UNSPECIFIED);
    }

    public void onKeyPressed(final int code) {
        switch (code) {
        case Constants.CODE_SPACE:
            play(mSpaceId, 1.0f);
            break;
        case Constants.CODE_DELETE:
            play(mDeleteId, 0.9f);
            break;
        case Constants.CODE_ENTER:
            play(mEnterId, 0.9f);
            break;
        case Constants.CODE_SHIFT:
        case Constants.CODE_SWITCH_ALPHA_SYMBOL:
        case Constants.CODE_EMOJI:
            play(mShiftId, 0.9f);
            break;
        default:
            // Never play the same recording twice in a row, it would sound like a machine gun.
            mLastKey = (mLastKey + 1 + mRandom.nextInt(mKeyIds.length - 1)) % mKeyIds.length;
            play(mKeyIds[mLastKey], 0.85f + mRandom.nextFloat() * 0.15f);
            break;
        }
    }

    public void onKeyReleased() {
        play(mReleaseIds[mRandom.nextInt(mReleaseIds.length)],
                0.8f + mRandom.nextFloat() * 0.2f);
    }

    private void play(final int soundId, final float relativeVolume) {
        if (!mEnabled || mSoundPool == null
                || !AudioAndHapticFeedbackManager.getInstance().isRingerModeNormal()) {
            return;
        }
        final float volume = relativeVolume * VOLUME;
        final float rate = 0.96f + mRandom.nextFloat() * 0.08f;
        mSoundPool.play(soundId, volume, volume, 1, 0, rate);
    }
}
