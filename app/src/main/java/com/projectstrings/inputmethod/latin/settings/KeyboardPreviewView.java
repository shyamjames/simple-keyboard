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

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.util.Log;
import android.util.LruCache;
import android.view.View;
import android.view.ViewOutlineProvider;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.compat.PreferenceManagerCompat;
import com.projectstrings.inputmethod.keyboard.KeyboardPreview;
import com.projectstrings.inputmethod.keyboard.KeyboardTheme;
import com.projectstrings.inputmethod.keyboard.internal.GlassBackdrop;
import com.projectstrings.inputmethod.latin.RichInputMethodManager;
import com.projectstrings.inputmethod.latin.utils.LocaleResourceUtils;
import com.projectstrings.inputmethod.latin.utils.ResourceUtils;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Shows a picture of the keyboard, which is drawn in the background. */
public final class KeyboardPreviewView extends View {
    private static final String TAG = KeyboardPreviewView.class.getSimpleName();
    private static final int CACHE_BYTES = 12 * 1024 * 1024;
    private static final long FADE_MILLIS = 180;
    private static final float MAX_RADIUS_DP = 14;
    private static final float RADIUS_RATIO = 0.045f;

    private static final ExecutorService sExecutor = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "KeyboardPreview");
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });
    private static final LruCache<String, Bitmap> sCache =
            new LruCache<String, Bitmap>(CACHE_BYTES) {
                @Override
                protected int sizeOf(final String key, final Bitmap bitmap) {
                    return bitmap.getByteCount();
                }
            };

    /** Height that the layout adds for a fifth row, in proportion to the keyboard height. */
    private static float sExtraHeightRatio;

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint mBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect mDestination = new Rect();
    private KeyboardPreview.Params mParams;
    private Bitmap mBitmap;
    /** The picture that should be shown, and the one that is being drawn or null. */
    private String mWantedKey;
    private String mDrawingKey;

    public KeyboardPreviewView(final Context context) {
        this(context, null);
    }

    public KeyboardPreviewView(final Context context, final AttributeSet attrs) {
        super(context, attrs);
        // Separates the keyboard from a background of about the same color.
        mBorderPaint.setStyle(Paint.Style.STROKE);
        mBorderPaint.setStrokeWidth(2 * getResources().getDisplayMetrics().density);
        mBorderPaint.setColor(context.getColor(R.color.settings_outline));
        mBorderPaint.setAlpha(110);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(final View view, final Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), getRadius());
            }
        });
        setClipToOutline(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** @return a radius that is small enough to not cut the keys in the corners. */
    private float getRadius() {
        return Math.min(MAX_RADIUS_DP * getResources().getDisplayMetrics().density,
                getWidth() * RADIUS_RATIO);
    }

    /** Creates the description of a keyboard in the given theme with the user's keys. */
    static KeyboardPreview.Params createParams(final Context context, final int themeId) {
        RichInputMethodManager.init(context);
        final RichInputMethodManager richImm = RichInputMethodManager.getInstance();
        final SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(context);
        final Resources res = context.getResources();
        final KeyboardPreview.Params params = new KeyboardPreview.Params();
        params.mThemeId = themeId;
        params.mColor = getDefaultColor(res, themeId);
        params.mGlassBackground = GlassBackdrop.read(prefs);
        params.mSubtype = richImm.getCurrentSubtype();
        params.mLanguageName = richImm.hasMultipleEnabledSubtypes()
                ? LocaleResourceUtils.getLanguageDisplayNameInLocale(params.mSubtype.getLocale())
                : null;
        params.mWidth = res.getDisplayMetrics().widthPixels;
        params.mHeight = ResourceUtils.getDefaultKeyboardHeight(context, res);
        params.mShowNumberRow = Settings.readShowNumberRow(prefs);
        params.mShowSpecialChars = Settings.readShowSpecialChars(prefs);
        params.mShowLanguageSwitchKey = Settings.readShowLanguageSwitchKey(prefs)
                && (richImm.hasMultipleEnabledSubtypes() || Settings.readEnableImeSwitch(prefs));
        return params;
    }

    /** Creates the description of the keyboard as the user has set it up. */
    static KeyboardPreview.Params createCurrentParams(final Context context) {
        final SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(context);
        final KeyboardPreview.Params params =
                createParams(context, KeyboardTheme.getKeyboardTheme(prefs).mThemeId);
        params.mColor = Settings.readKeyboardColor(prefs, context);
        params.mHeight = Math.round(params.mHeight * Settings.readKeyboardHeight(prefs, 1));
        if (context.getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_PORTRAIT) {
            params.mBottomOffset = Settings.readBottomOffsetPortrait(prefs);
        }
        return params;
    }

    static int getDefaultColor(final Resources res, final int themeId) {
        final int[] ids = res.getIntArray(R.array.keyboard_theme_ids);
        final int[] colors = res.getIntArray(R.array.keyboard_theme_colors);
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] == themeId) {
                return colors[i];
            }
        }
        return 0;
    }

    static void clearCache() {
        sCache.evictAll();
    }

    void setParams(final KeyboardPreview.Params params) {
        mParams = params;
        requestLayout();
        update();
    }

    @Override
    protected void onMeasure(final int widthMeasureSpec, final int heightMeasureSpec) {
        final int width = MeasureSpec.getSize(widthMeasureSpec);
        final int height = (mParams == null) ? 0 : Math.round(width * (mParams.mHeight
                * (1 + sExtraHeightRatio) + mParams.mBottomOffset) / mParams.mWidth);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onSizeChanged(final int width, final int height, final int oldWidth,
            final int oldHeight) {
        if (width != oldWidth) {
            update();
        }
        invalidateOutline();
    }

    private String getKey(final KeyboardPreview.Params p, final int width) {
        final Resources res = getResources();
        final Configuration config = res.getConfiguration();
        final boolean isGlass = p.mThemeId == KeyboardTheme.THEME_ID_GLASS_DROPS
                || p.mThemeId == KeyboardTheme.THEME_ID_GLASS_DROPS_DARK;
        return p.mThemeId + "/" + p.mColor + "/" + (isGlass ? p.mGlassBackground : "") + "/" + p.mSubtype + "/" + p.mLanguageName + "/"
                + p.mWidth + "x" + p.mHeight + "+" + p.mBottomOffset + "/" + p.mShowNumberRow
                + p.mShowSpecialChars + p.mShowLanguageSwitchKey + "/" + width + "/"
                + config.uiMode + "/" + config.densityDpi + "/" + config.fontScale + "/"
                // The colors of the system themes change with the wallpaper.
                + getContext().getColor(R.color.key_text_color_lxx_system);
    }

    private void update() {
        final int width = getWidth();
        if (mParams == null || width == 0) {
            return;
        }
        mWantedKey = getKey(mParams, width);
        final Bitmap cached = sCache.get(mWantedKey);
        if (cached != null) {
            show(cached);
            return;
        }
        if (mBitmap == null) {
            setAlpha(0);
        }
        if (mDrawingKey != null) {
            // The picture that is wanted by then is drawn when the current one is ready.
            return;
        }
        final String key = mWantedKey;
        final KeyboardPreview.Params params = mParams;
        mDrawingKey = key;
        final Context context = getContext().createConfigurationContext(
                getResources().getConfiguration());
        sExecutor.execute(() -> {
            Bitmap bitmap = null;
            try {
                bitmap = KeyboardPreview.draw(context, params, width);
            } catch (final RuntimeException e) {
                Log.e(TAG, "Can't draw the preview of theme " + params.mThemeId, e);
            }
            final Bitmap result = bitmap;
            mHandler.post(() -> onDrawn(key, params, result));
        });
    }

    private void onDrawn(final String key, final KeyboardPreview.Params params,
            final Bitmap bitmap) {
        mDrawingKey = null;
        if (bitmap != null) {
            final float height = (float) params.mWidth * bitmap.getHeight() / bitmap.getWidth();
            final float extra = (height - params.mBottomOffset) / params.mHeight - 1;
            // Ignores rounding differences.
            sExtraHeightRatio = extra < 0.02f ? 0 : extra;
            requestLayout();
            sCache.put(key, bitmap);
            show(bitmap);
        }
        if (!key.equals(mWantedKey)) {
            update();
        }
    }

    private void show(final Bitmap bitmap) {
        final boolean isFirst = mBitmap == null;
        mBitmap = bitmap;
        invalidate();
        if (isFirst && getAlpha() < 1) {
            animate().alpha(1).setDuration(FADE_MILLIS);
        } else {
            setAlpha(1);
        }
    }

    @Override
    protected void onDraw(final Canvas canvas) {
        if (mBitmap != null) {
            // While the size changes, the previous picture stays at the bottom.
            final int height =
                    Math.round((float) getWidth() * mBitmap.getHeight() / mBitmap.getWidth());
            mDestination.set(0, getHeight() - height, getWidth(), getHeight());
            canvas.drawBitmap(mBitmap, null, mDestination, mPaint);
            // The outer half of the line is clipped.
            canvas.drawRoundRect(0, 0, getWidth(), getHeight(), getRadius(), getRadius(),
                    mBorderPaint);
        }
    }
}
