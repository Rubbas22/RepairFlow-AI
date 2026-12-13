package com.rubbas.repairflow.activities;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.EditText;
import android.widget.ScrollView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/** Insets shrink the actual scroll viewport, not just the drawn area. */
final class AuthKeyboard {
    private AuthKeyboard() {}
    static void attach(View root, ScrollView scroll, View hero) {
        final boolean[] keyboard = {false};
        final boolean[] pending = {false};
        Runnable reveal = () -> {
            View focus = scroll.findFocus();
            if (!keyboard[0] || !(focus instanceof EditText)) return;
            Rect r = new Rect();
            focus.getDrawingRect(r);
            focus.requestRectangleOnScreen(r, true);
        };
        Runnable afterLayout = () -> {
            if (pending[0]) return;
            pending[0] = true;
            root.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override public void onGlobalLayout() {
                    root.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                    pending[0] = false;
                    reveal.run();
                }
            });
        };
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            boolean shown = insets.isVisible(WindowInsetsCompat.Type.ime());
            boolean changed = shown != keyboard[0] || v.getPaddingBottom() != safe.bottom;
            keyboard[0] = shown;
            if (v.getPaddingLeft() != safe.left || v.getPaddingTop() != safe.top
                    || v.getPaddingRight() != safe.right || v.getPaddingBottom() != safe.bottom) {
                v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            }
            int visibility = shown ? View.GONE : View.VISIBLE;
            if (hero.getVisibility() != visibility) hero.setVisibility(visibility);
            if (shown && changed) { afterLayout.run(); root.requestLayout(); }
            return WindowInsetsCompat.CONSUMED;
        });
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((before, now) -> {
            if (keyboard[0] && now instanceof EditText) {
                scroll.post(reveal);
            }
        });
        ViewCompat.requestApplyInsets(root);
    }
}
