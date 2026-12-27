package com.enoogo.imnotstudying;

import android.content.Context;
import android.content.SharedPreferences;

/** Small, synchronous preference surface. Overlay settings are read only when the service starts. */
final class AppPrefs {
    static final String PREFS = "ins";
    static final String ACTION_OPEN = "open";
    static final String ACTION_PHOTO = "photo";
    static SharedPreferences get(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    static int color(Context c) {
        String hex = get(c).getString("color_hex", "#6750A4");
        try { return android.graphics.Color.parseColor(hex); } catch (Exception e) { return 0xff6750a4; }
    }
    static boolean isSystemColor(Context c) { return get(c).getBoolean("color_system", true); }
}
