package com.your_game_library;

import android.database.Cursor;

import androidx.annotation.ColorRes;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import java.util.HashMap;
import java.util.Map;

/** Snapshot of the status of every game in the library, to look up many IGDB games without a query each. */
final class LibraryStatuses {

    enum Status {
        PLAYING(R.string.nav_playing, R.color.status_playing),
        PLANNED(R.string.nav_planned, R.color.status_planned),
        BEATEN(R.string.nav_completed, R.color.status_completed),
        PAUSED(R.string.stopped_paused, R.color.status_paused),
        DROPPED(R.string.stopped_dropped, R.color.status_dropped);

        @StringRes final int label;
        @ColorRes final int color;

        Status(@StringRes int label, @ColorRes int color) {
            this.label = label;
            this.color = color;
        }

        @Nullable
        static Status of(@Nullable String category, @Nullable String stopOutcome) {
            if ("playing".equalsIgnoreCase(category)) return PLAYING;
            if ("planned".equalsIgnoreCase(category)) return PLANNED;
            if ("completed".equalsIgnoreCase(category)) return BEATEN;
            if (Game.CATEGORY_STOPPED.equalsIgnoreCase(category)) {
                return Game.OUTCOME_DROPPED.equals(stopOutcome) ? DROPPED : PAUSED;
            }
            return null;
        }
    }

    private final Map<Integer, Status> byId = new HashMap<>();
    private final Map<String, Status> byName = new HashMap<>();

    /** @param games rows with the columns id, name, category, stopOutcome */
    LibraryStatuses(Cursor games) {
        while (games.moveToNext()) {
            Status status = Status.of(games.getString(2), games.getString(3));
            if (status == null) continue;
            byId.put(games.getInt(0), status);
            if (games.getString(1) != null) byName.putIfAbsent(games.getString(1), status);
        }
    }

    /** By id, then by name: games added by hand or by Steam do not have the IGDB id. Null when not in the library. */
    @Nullable
    Status find(IgdbGame game) {
        Status status = byId.get(game.id);
        return status != null ? status : byName.get(game.name);
    }
}
