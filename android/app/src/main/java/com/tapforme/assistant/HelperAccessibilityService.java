package com.tapforme.assistant;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

/**
 * Observes the screen for the assistant. It never does anything by itself: all tapping/typing is
 * driven by the foreground FloatingDotService after the model's step has passed PolicyEngine.
 */
public class HelperAccessibilityService extends AccessibilityService {
    private static final String TAG = "TapForMe";
    private static volatile HelperAccessibilityService instance;
    private volatile String lastPackage = "";
    private volatile String lastClass = "";

    public static HelperAccessibilityService get() {
        return instance;
    }

    public String getLastPackage() { return lastPackage; }
    public String getLastClass() { return lastClass; }

    @Override
    public void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        try {
            AccessibilityServiceInfo info = getServiceInfo();
            if (info != null) {
                info.flags |= AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                        | AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                        | AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
                setServiceInfo(info);
            }
        } catch (Exception e) {
            Log.w(TAG, "update service info failed: " + e.getClass().getSimpleName());
        }
        Log.i(TAG, "Accessibility service connected");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        int type = event.getEventType();
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || type == AccessibilityEvent.TYPE_WINDOWS_CHANGED
                || type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            if (event.getPackageName() != null) lastPackage = event.getPackageName().toString();
            if (event.getClassName() != null) lastClass = event.getClassName().toString();
        }
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public boolean onUnbind(Intent intent) {
        if (instance == this) instance = null;
        Log.i(TAG, "Accessibility service unbound");
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    /** True when the user has switched our service on in system accessibility settings. */
    public static boolean isEnabledInSettings(Context c) {
        try {
            String enabled = Settings.Secure.getString(c.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (enabled == null) return false;
            String full = new ComponentName(c, HelperAccessibilityService.class).flattenToString();
            String shortName = new ComponentName(c, HelperAccessibilityService.class).flattenToShortString();
            for (String s : enabled.split(":")) {
                if (s.equalsIgnoreCase(full) || s.equalsIgnoreCase(shortName)) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }
}
