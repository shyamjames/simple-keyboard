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
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.media.ExifInterface;
import android.net.Uri;
import android.util.Log;
import android.view.View;

import com.projectstrings.inputmethod.R;
import com.projectstrings.inputmethod.compat.PreferenceManagerCompat;
import com.projectstrings.inputmethod.keyboard.KeyboardTheme;
import com.projectstrings.inputmethod.latin.settings.Settings;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Locale;

/**
 * The picture that lies behind the glass keys: a gradient or a photo. It reaches from the strip
 * above the keyboard to the bottom of the screen.
 *
 * The background is saved as a text: the name of a preset, "plain", "gradient:" and two colors, or
 * "photo:", the number of the photo and its position in percent.
 */
public final class GlassBackdrop {
    private static final String TAG = GlassBackdrop.class.getSimpleName();

    public static final String PLAIN = "plain";
    public static final String DEFAULT = "lagoon";
    private static final String GRADIENT = "gradient:";
    private static final String PHOTO = "photo:";
    public static final int DEFAULT_PHOTO_POSITION = 50;

    public static final String[] PRESETS = {"lagoon", "sunset", "orchid", "meadow", "ember"};
    public static final int[] PRESET_NAMES = {
        R.string.glass_background_lagoon, R.string.glass_background_sunset,
        R.string.glass_background_orchid, R.string.glass_background_meadow,
        R.string.glass_background_ember,
    };
    private static final int[][] LIGHT_COLORS = {
        {0xFF9BE3F2, 0xFF6FA8F7, 0xFFB9A6FA, 0xFFF7B7D6},
        {0xFFFFD89B, 0xFFFF9E8A, 0xFFF58BB5, 0xFFB79CF5},
        {0xFFE7C2FF, 0xFFB99AF8, 0xFF8FB4FF, 0xFFA6EEF0},
        {0xFFE6F59A, 0xFF8FDDA0, 0xFF6CCFC5, 0xFF8CC0F5},
        {0xFFFFE3C2, 0xFFFFB07C, 0xFFF28B82, 0xFFE8B4C8},
    };
    private static final int[][] DARK_COLORS = {
        {0xFF0E6E8C, 0xFF1E3FA8, 0xFF4A2A9C, 0xFF8A2C6F},
        {0xFFA8501E, 0xFFA02C4C, 0xFF6C2280, 0xFF2A1F6B},
        {0xFF6A1FA0, 0xFF3D2BB0, 0xFF1C4FA6, 0xFF0F6C78},
        {0xFF4E7A17, 0xFF14704A, 0xFF0C5F70, 0xFF1D3F86},
        {0xFF8C3A12, 0xFF7A1B1B, 0xFF4A1230, 0xFF1F1428},
    };

    // The glass gets as much color as the labels need to be readable, at least this much.
    private static final float MIN_TINT_LIGHT = 0.10f;
    private static final float MIN_TINT_DARK = 0.12f;
    // The gray values that have a contrast of 4.5:1 to the labels of both themes.
    private static final float MIN_GRAY_LIGHT = 0.51f;
    private static final float MAX_GRAY_DARK = 0.43f;

    private static final int MAX_PHOTO_SIZE = 2048;
    private static final String PHOTO_FILE_PREFIX = "glass_photo_";

    /** The backdrop of the keyboard that is in use, for the strips beside it. */
    private static GlassBackdrop sCurrent;
    // The photo that was read last.
    private static String sPhotoNumber;
    private static Bitmap sPhoto;

    final Bitmap mBitmap;
    /** Height of the part above the keyboard. */
    final int mHeadroom;
    /** The color of the glass, with its opacity. */
    final int mTint;

    private GlassBackdrop(final Bitmap bitmap, final int headroom, final boolean isDark) {
        mBitmap = bitmap;
        mHeadroom = headroom;
        mTint = getTint(bitmap, isDark);
    }

    // Descriptions of backgrounds

    public static String read(final SharedPreferences prefs) {
        return prefs.getString(Settings.PREF_GLASS_BACKGROUND, DEFAULT);
    }

    public static String createGradient(final int first, final int second) {
        return GRADIENT + toHex(first) + "," + toHex(second);
    }

    private static String toHex(final int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
    }

    /** @return the two colors of a gradient of the user, or null for another background. */
    public static int[] getGradientColors(final String background) {
        if (!background.startsWith(GRADIENT)) {
            return null;
        }
        final String[] parts = background.substring(GRADIENT.length()).split(",");
        try {
            return new int[] {Color.parseColor(parts[0]), Color.parseColor(parts[1])};
        } catch (final IllegalArgumentException | IndexOutOfBoundsException e) {
            Log.w(TAG, "Illegal gradient: " + background);
            return null;
        }
    }

    public static boolean isPhoto(final String background) {
        return background.startsWith(PHOTO);
    }

    private static String getPhotoNumber(final String background) {
        return background.substring(PHOTO.length()).split(",")[0];
    }

    public static int getPhotoPosition(final String background) {
        try {
            return Math.max(0, Math.min(100, Integer.parseInt(
                    background.substring(background.indexOf(',') + 1))));
        } catch (final NumberFormatException e) {
            return DEFAULT_PHOTO_POSITION;
        }
    }

    public static String setPhotoPosition(final String background, final int position) {
        return PHOTO + getPhotoNumber(background) + "," + position;
    }

    /** @return the colors from the top left to the bottom right, for the settings. */
    public static int[] getPresetColors(final int preset, final boolean isDark) {
        return (isDark ? DARK_COLORS : LIGHT_COLORS)[preset];
    }

    private static int[] getColors(final String background, final boolean isDark) {
        final int[] gradient = getGradientColors(background);
        if (gradient != null) {
            return new int[] {gradient[0], mix(gradient[0], gradient[1], 0.5f), gradient[1]};
        }
        // Falls back to the first preset, also if the photo is missing.
        return getPresetColors(
                Math.max(0, Arrays.asList(PRESETS).indexOf(background)), isDark);
    }

    // Photos

    private static File getPhotoFile(final Context context, final String number) {
        // The keyboard is needed before the device is unlocked for the first time.
        return new File(PreferenceManagerCompat.getDeviceContext(context).getFilesDir(),
                PHOTO_FILE_PREFIX + number + ".jpg");
    }

    /**
     * Copies a photo, so that the keyboard doesn't need access to the original. Takes a while.
     * @return the description of the background.
     */
    public static String savePhoto(final Context context, final Uri uri) throws IOException {
        final BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream stream = open(context, uri)) {
            BitmapFactory.decodeStream(stream, null, options);
        }
        final int size = Math.max(options.outWidth, options.outHeight);
        if (size <= 0) {
            throw new IOException("Not a picture");
        }
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (size / (options.inSampleSize * 2) >= MAX_PHOTO_SIZE) {
            options.inSampleSize *= 2;
        }
        final Bitmap original;
        try (InputStream stream = open(context, uri)) {
            original = BitmapFactory.decodeStream(stream, null, options);
        }
        if (original == null) {
            throw new IOException("Can't decode the picture");
        }
        final Matrix matrix = readOrientation(context, uri);
        final float scale = Math.min(1.0f, (float) MAX_PHOTO_SIZE
                / Math.max(original.getWidth(), original.getHeight()));
        matrix.postScale(scale, scale);
        final Bitmap photo = Bitmap.createBitmap(
                original, 0, 0, original.getWidth(), original.getHeight(), matrix, true);
        final String number = Long.toString(System.currentTimeMillis());
        final File file = getPhotoFile(context, number);
        try (FileOutputStream stream = new FileOutputStream(file)) {
            if (!photo.compress(Bitmap.CompressFormat.JPEG, 92, stream)) {
                throw new IOException("Can't save the picture");
            }
        } catch (final IOException e) {
            file.delete();
            throw e;
        }
        return PHOTO + number + "," + DEFAULT_PHOTO_POSITION;
    }

    private static InputStream open(final Context context, final Uri uri) throws IOException {
        final InputStream stream = context.getContentResolver().openInputStream(uri);
        if (stream == null) {
            throw new IOException("Can't open the picture");
        }
        return stream;
    }

    private static Matrix readOrientation(final Context context, final Uri uri) {
        final Matrix matrix = new Matrix();
        try (InputStream stream = open(context, uri)) {
            switch (new ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.setScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.setRotate(180);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.setScale(1, -1);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.setRotate(90);
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.setRotate(90);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.setRotate(-90);
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.setRotate(-90);
                break;
            default:
                break;
            }
        } catch (final IOException e) {
            // Many pictures have no such data.
            Log.i(TAG, "No orientation: " + e.getMessage());
        }
        return matrix;
    }

    /** Deletes the photos that the background doesn't use. */
    public static void deleteOtherPhotos(final Context context, final String background) {
        final String usedName = isPhoto(background)
                ? getPhotoFile(context, getPhotoNumber(background)).getName() : null;
        final File[] files = PreferenceManagerCompat.getDeviceContext(context).getFilesDir()
                .listFiles((dir, name) -> name.startsWith(PHOTO_FILE_PREFIX)
                        && !name.equals(usedName));
        if (files != null) {
            for (final File file : files) {
                file.delete();
            }
        }
    }

    private static synchronized Bitmap getPhoto(final Context context, final String background) {
        final String number = getPhotoNumber(background);
        if (!number.equals(sPhotoNumber)) {
            sPhoto = BitmapFactory.decodeFile(getPhotoFile(context, number).getPath());
            sPhotoNumber = sPhoto == null ? null : number;
        }
        return sPhoto;
    }

    static synchronized void releasePhoto() {
        sPhoto = null;
        sPhotoNumber = null;
    }

    // Drawing

    /** @param height the height of the keyboard, without the part above it. */
    static GlassBackdrop create(final Context context, final String background,
            final boolean isDark, final int width, final int height) {
        final int headroom = context.getResources().getDimensionPixelSize(
                R.dimen.glass_backdrop_headroom);
        final Bitmap bitmap = Bitmap.createBitmap(
                width, height + headroom, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        final Bitmap photo = isPhoto(background) ? getPhoto(context, background) : null;
        if (photo == null) {
            drawGradient(canvas, getColors(background, isDark), width, height + headroom);
        } else {
            drawPhoto(canvas, photo, getPhotoPosition(background) / 100.0f,
                    width, height + headroom);
        }
        return new GlassBackdrop(bitmap, headroom, isDark);
    }

    private static void drawPhoto(final Canvas canvas, final Bitmap photo, final float position,
            final int width, final int height) {
        final float scale = Math.max((float) width / photo.getWidth(),
                (float) height / photo.getHeight());
        final Matrix matrix = new Matrix();
        matrix.setScale(scale, scale);
        matrix.postTranslate((width - photo.getWidth() * scale) * 0.5f,
                (height - photo.getHeight() * scale) * position);
        canvas.drawColor(Color.BLACK);
        canvas.drawBitmap(photo, matrix, new Paint(Paint.FILTER_BITMAP_FLAG));
    }

    /** A gradient with folds, because glass is only visible where it bends an edge. */
    private static void drawGradient(final Canvas canvas, final int[] colors, final int width,
            final int height) {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        paint.setShader(new LinearGradient(0, 0, width, height, colors, null,
                Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, paint);
        final int folds = 5;
        final Path path = new Path();
        for (int i = 0; i < folds; i++) {
            final float start = height * (0.02f + 0.21f * i);
            final float rise = height * (i % 2 == 0 ? 0.30f : -0.24f);
            path.rewind();
            path.moveTo(0, start + rise * 0.5f);
            path.cubicTo(width * 0.30f, start + rise * 1.3f, width * 0.55f, start - rise * 0.9f,
                    width, start + rise * 0.3f);
            path.lineTo(width, height);
            path.lineTo(0, height);
            path.close();
            final int color = colors[(i + 1) % colors.length];
            final int edge = mix(color, i % 2 == 0 ? Color.WHITE : Color.BLACK,
                    i % 2 == 0 ? 0.22f : 0.10f);
            paint.setShader(new LinearGradient(0, start - height * 0.1f, 0, start + height * 0.5f,
                    (edge & 0xFFFFFF) | 0xD8000000, color & 0xFFFFFF, Shader.TileMode.CLAMP));
            canvas.drawPath(path, paint);
        }
    }

    private static int mix(final int from, final int to, final float share) {
        return Color.rgb(
                Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * share),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * share),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * share));
    }

    private static int getTint(final Bitmap bitmap, final boolean isDark) {
        final int width = 40;
        final int height = 30;
        final Bitmap small = Bitmap.createScaledBitmap(bitmap, width, height, true);
        final int[] pixels = new int[width * height];
        small.getPixels(pixels, 0, width, 0, 0, width, height);
        final float[] grays = new float[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            // The gray with the same luminance.
            grays[i] = (float) Math.pow(Color.luminance(pixels[i]), 1 / 2.2);
        }
        Arrays.sort(grays);
        final float opacity;
        if (isDark) {
            final float gray = grays[grays.length * 95 / 100];
            opacity = Math.max(MIN_TINT_DARK, gray <= 0 ? 0 : (gray - MAX_GRAY_DARK) / gray);
        } else {
            final float gray = grays[grays.length * 5 / 100];
            opacity = Math.max(MIN_TINT_LIGHT, gray >= 1 ? 0 : (MIN_GRAY_LIGHT - gray) / (1 - gray));
        }
        return (Math.round(255 * opacity) << 24) | (isDark ? 0x05070A : 0xFFFFFF);
    }

    // The strips beside the keyboard

    static void setCurrent(final GlassBackdrop backdrop) {
        sCurrent = backdrop;
    }

    private static boolean isInUse(final Context context) {
        final SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(context);
        return KeyboardTheme.getKeyboardTheme(prefs).isGlass() && !PLAIN.equals(read(prefs));
    }

    /**
     * Continues the background of the keyboard on a view that covers it or stands on it.
     * @param color the color for the themes without such a background.
     */
    public static void setBackground(final View view, final int color, final boolean isCovering) {
        if (isInUse(view.getContext())) {
            view.setBackground(new StripDrawable(color, isCovering));
        } else {
            view.setBackgroundColor(color);
        }
    }

    /** @return the color for the navigation bar, if it has one of its own. */
    public static int getNavigationBarColor(final Context context, final int color) {
        final GlassBackdrop backdrop = sCurrent;
        if (backdrop == null || !isInUse(context)) {
            return color;
        }
        final Bitmap bitmap = backdrop.mBitmap;
        return mix(bitmap.getPixel(bitmap.getWidth() / 2, bitmap.getHeight() - 1),
                backdrop.mTint | 0xFF000000, Color.alpha(backdrop.mTint) / 255.0f);
    }

    private static final class StripDrawable extends Drawable {
        private final int mColor;
        private final boolean mIsCovering;
        private final Paint mPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint mTintPaint = new Paint();
        private final Matrix mMatrix = new Matrix();

        StripDrawable(final int color, final boolean isCovering) {
            mColor = color;
            mIsCovering = isCovering;
        }

        @Override
        public void draw(final Canvas canvas) {
            final Rect bounds = getBounds();
            final GlassBackdrop backdrop = sCurrent;
            if (backdrop == null) {
                canvas.drawColor(mColor);
                return;
            }
            final int end = mIsCovering ? backdrop.mBitmap.getHeight() : backdrop.mHeadroom;
            // A strip that is higher than the picture continues with its mirror image.
            final BitmapShader shader = new BitmapShader(
                    backdrop.mBitmap, Shader.TileMode.CLAMP, Shader.TileMode.MIRROR);
            mMatrix.setTranslate(bounds.left, bounds.bottom - end);
            shader.setLocalMatrix(mMatrix);
            mPaint.setShader(shader);
            canvas.drawRect(bounds, mPaint);
            final int tint = backdrop.mTint;
            // Above the keyboard, the color fades out so that there is no visible border.
            mTintPaint.setShader(mIsCovering ? null : new LinearGradient(
                    0, bounds.bottom - bounds.height() * 0.3f, 0, bounds.bottom,
                    tint, tint & 0xFFFFFF, Shader.TileMode.CLAMP));
            mTintPaint.setColor(mIsCovering ? tint : Color.BLACK);
            canvas.drawRect(bounds, mTintPaint);
        }

        @Override
        public void setAlpha(final int alpha) {}

        @Override
        public void setColorFilter(final ColorFilter colorFilter) {}

        @Override
        public int getOpacity() {
            return PixelFormat.OPAQUE;
        }
    }
}
