package com.your_game_library;

import android.content.Context;
import android.content.SharedPreferences;

/** The API keys typed by the user. None is shipped with the app; the file is left out of Android backups. */
public final class Config {

    private static final String PREFS_NAME = "api_keys";
    private static final String IGDB_ID = "igdb_client_id";
    private static final String IGDB_SECRET = "igdb_client_secret";
    private static final String STEAM = "steam_api_key";

    private Config() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    static String getIgdbClientId(Context context) {
        return prefs(context).getString(IGDB_ID, "");
    }

    static String getIgdbClientSecret(Context context) {
        return prefs(context).getString(IGDB_SECRET, "");
    }

    static String getSteamApiKey(Context context) {
        return prefs(context).getString(STEAM, "");
    }

    static boolean hasIgdbKeys(Context context) {
        return !getIgdbClientId(context).isEmpty() && !getIgdbClientSecret(context).isEmpty();
    }

    static boolean hasSteamKey(Context context) {
        return !getSteamApiKey(context).isEmpty();
    }

    static void save(Context context, String igdbId, String igdbSecret, String steamKey) {
        prefs(context).edit()
                .putString(IGDB_ID, igdbId.trim())
                .putString(IGDB_SECRET, igdbSecret.trim())
                .putString(STEAM, steamKey.trim())
                .apply();
    }
}