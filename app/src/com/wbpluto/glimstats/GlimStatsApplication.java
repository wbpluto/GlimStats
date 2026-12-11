package com.wbpluto.glimstats;

public final class GlimStatsApplication extends android.app.Application {
 @Override public void onCreate(){super.onCreate();AccessibilityRecovery.start(this);}
}
