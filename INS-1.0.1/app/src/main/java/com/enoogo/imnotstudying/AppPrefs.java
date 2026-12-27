package com.enoogo.imnotstudying;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import java.util.Locale;

final class AppPrefs {
  static SharedPreferences get(Context c) {
    return c.getSharedPreferences("ins", Context.MODE_PRIVATE);
  }

  static boolean photo(Context c) {
    return "photo".equals(get(c).getString("action", "open"));
  }

  static boolean permitted(Context c) {
    return c.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
  }

  static Context localized(Context base) {
    String lang = get(base).getString("language", "system");
    if ("system".equals(lang)) return base;
    Configuration config = new Configuration(base.getResources().getConfiguration());
    config.setLocale("en".equals(lang) ? Locale.US : Locale.SIMPLIFIED_CHINESE);
    return base.createConfigurationContext(config);
  }

  static int color(Context c) {
    if (!get(c).getBoolean("color_system", true)) {
      try {
        return Color.parseColor(get(c).getString("color_hex", "#6750A4"));
      } catch (IllegalArgumentException ignored) {
        return 0xff6750a4;
      }
    }
    return c.getColor(
        c.getResources().getConfiguration().isNightModeActive()
            ? android.R.color.system_primary_dark
            : android.R.color.system_primary_light);
  }

  static String hex(int color) {
    return String.format(Locale.US, "#%06X", color & 0xffffff);
  }
}
