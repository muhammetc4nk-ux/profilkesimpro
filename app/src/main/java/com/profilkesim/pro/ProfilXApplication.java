package com.profilkesim.pro;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import java.util.IdentityHashMap;
import java.util.Map;

public final class ProfilXApplication extends Application {
    private final UpdateLifecycle updateLifecycle = new UpdateLifecycle();
    @Override public void onCreate() {
        super.onCreate();
        if (!BuildConfig.DEBUG) registerActivityLifecycleCallbacks(updateLifecycle);
    }

    void openUpdateFromIntent(Activity activity) {
        AndroidUpdates controller = updateLifecycle.updates.get(activity);
        if (controller != null) controller.openFromIntent();
    }

    void checkForUpdates(Activity activity) {
        AndroidUpdates controller = updateLifecycle.updates.get(activity);
        if (controller != null) controller.checkNow();
        else android.widget.Toast.makeText(activity, "Bu APK türü otomatik güncellemeyi desteklemiyor.", android.widget.Toast.LENGTH_LONG).show();
    }

    void updateNotificationPermissionGranted(Activity activity) {
        AndroidUpdates controller = updateLifecycle.updates.get(activity);
        if (controller != null) controller.notificationPermissionGranted();
    }

    private static final class UpdateLifecycle implements ActivityLifecycleCallbacks {
        private final Map<Activity, AndroidUpdates> updates = new IdentityHashMap<>();

        @Override public void onActivityCreated(Activity activity, Bundle state) {
            if (activity.getClass() == MainActivity.class) updates.put(activity, new AndroidUpdates(activity));
        }

        @Override public void onActivityResumed(Activity activity) {
            AndroidUpdates controller = updates.get(activity);
            if (controller != null) controller.resume();
        }

        @Override public void onActivityPaused(Activity activity) {
            AndroidUpdates controller = updates.get(activity);
            if (controller != null) controller.pause();
        }

        @Override public void onActivityDestroyed(Activity activity) {
            AndroidUpdates controller = updates.remove(activity);
            if (controller != null) controller.close();
        }

        @Override public void onActivityStarted(Activity activity) {}
        @Override public void onActivityStopped(Activity activity) {}
        @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
    }
}
