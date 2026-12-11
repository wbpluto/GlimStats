package com.wbpluto.glimstats;

import android.content.SharedPreferences;

/** A fixed physical-pixel outline; retain only the user's on/off preference. */
final class DisplaySettings {
 static final int OUTLINE_PX=3;
 static void migrate(SharedPreferences prefs) {
  if(prefs.contains("outline_width")||prefs.contains("outline_width_v2"))
   prefs.edit().remove("outline_width").remove("outline_width_v2").apply();
 }
 private DisplaySettings(){}
}
