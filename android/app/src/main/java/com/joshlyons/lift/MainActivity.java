package com.joshlyons.lift;

import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.OnBackPressedCallback;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(LiftNativePlugin.class);
        super.onCreate(savedInstanceState);

        // Android 15+ draws apps edge to edge, and Capacitor then sizes the page around the status and
        // navigation bars only, so the on-screen keyboard covered the weight/reps fields. Shrink the page
        // above the keyboard as well, so the field being typed in can always scroll into view.
        if (Build.VERSION.SDK_INT >= 35 && bridge != null && bridge.getWebView() != null) {
            View wv = bridge.getWebView();
            ViewCompat.setOnApplyWindowInsetsListener(wv, (v, windowInsets) -> {
                Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
                Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
                mlp.leftMargin = bars.left;
                mlp.topMargin = bars.top;
                mlp.rightMargin = bars.right;
                mlp.bottomMargin = Math.max(bars.bottom, ime.bottom);
                v.setLayoutParams(mlp);
                return WindowInsetsCompat.CONSUMED;
            });
            ViewCompat.requestApplyInsets(wv);
        }

        // Hand the phone's back button to the page (it closes dialogs, goes back a screen, or minimizes Lift).
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (bridge != null) {
                    bridge.triggerWindowJSEvent("liftBack");
                } else {
                    moveTaskToBack(true);
                }
            }
        });
    }
}
