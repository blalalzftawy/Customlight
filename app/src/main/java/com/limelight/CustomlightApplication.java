package com.limelight;

import android.app.Activity;
import android.app.Application;

import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.DynamicColorsOptions;

public class CustomlightApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();

        DynamicColorsOptions options = new DynamicColorsOptions.Builder()
                .setPrecondition(new DynamicColors.Precondition() {
                    @Override
                    public boolean shouldApplyDynamicColors(Activity activity, int theme) {
                        // Keep the streaming surface activity untouched with its black/transparent theme
                        return !(activity instanceof Game);
                    }
                })
                .build();

        DynamicColors.applyToActivitiesIfAvailable(this, options);
    }
}
