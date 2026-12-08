package com.joshlyons.lift;

import android.os.Bundle;

import androidx.activity.OnBackPressedCallback;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(LiftNativePlugin.class);
        super.onCreate(savedInstanceState);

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
