package com.yiselieren.flexiclist;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.view.WindowManager;

import java.util.HashSet;
import java.util.Set;

public final class FlexiCListApplication extends Application
        implements Application.ActivityLifecycleCallbacks {
    private final Set<Activity> startedActivities = new HashSet<>();
    private boolean keepScreenOn;
    private ChecklistRepository checklists;

    @Override
    public void onCreate() {
        super.onCreate();
        registerActivityLifecycleCallbacks(this);
    }

    boolean isKeepScreenOnEnabled() {
        return keepScreenOn;
    }

    synchronized ChecklistRepository checklists() {
        if (checklists == null) {
            checklists = new ChecklistRepository(this);
        }
        return checklists;
    }

    boolean toggleKeepScreenOn() {
        keepScreenOn = !keepScreenOn;
        for (Activity activity : startedActivities) {
            applyScreenOnMode(activity);
        }
        return keepScreenOn;
    }

    @Override
    public void onActivityStarted(Activity activity) {
        startedActivities.add(activity);
        applyScreenOnMode(activity);
    }

    @Override
    public void onActivityStopped(Activity activity) {
        startedActivities.remove(activity);
        activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void applyScreenOnMode(Activity activity) {
        int flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        if (keepScreenOn) {
            activity.getWindow().addFlags(flag);
        } else {
            activity.getWindow().clearFlags(flag);
        }
    }

    @Override
    public void onActivityCreated(Activity activity, Bundle state) {}

    @Override
    public void onActivityResumed(Activity activity) {}

    @Override
    public void onActivityPaused(Activity activity) {}

    @Override
    public void onActivitySaveInstanceState(Activity activity, Bundle state) {}

    @Override
    public void onActivityDestroyed(Activity activity) {}
}
