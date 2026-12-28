/*
 * Copyright (C) 2011 The Android Open Source Project
 * Copyright (C) 2018 Raimondas Rimkus
 * Modified by Shyam James, 2026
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

package com.projectstrings.inputmethod.latin;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

import com.projectstrings.inputmethod.R;

public final class InputView extends FrameLayout {
    public InputView(final Context context, final AttributeSet attrs) {
        super(context, attrs, 0);
    }

    @Override
    protected void onMeasure(final int widthMeasureSpec, final int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        // The strips stand on the keyboard, whose height is known only now.
        final int keyboardHeight = findViewById(R.id.keyboard_view).getMeasuredHeight();
        if (setBottomMargin(findViewById(R.id.suggestion_bar), keyboardHeight)
                | setBottomMargin(findViewById(R.id.emoji_search), keyboardHeight)) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }

    /** @return true if the margin has changed. */
    private static boolean setBottomMargin(final View view, final int margin) {
        final LayoutParams params = (LayoutParams) view.getLayoutParams();
        if (view.getVisibility() == GONE || params.bottomMargin == margin) {
            return false;
        }
        params.bottomMargin = margin;
        view.setLayoutParams(params);
        return true;
    }
}
