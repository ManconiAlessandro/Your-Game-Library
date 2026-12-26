package com.your_game_library;

import android.util.Log;

import androidx.annotation.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import retrofit2.Call;
import retrofit2.Response;

/** Adds several IGDB games to the library with a few requests in all. Blocking: call it off the main thread. */
final class BulkAdder {

    static final class Result {
        int added;
        /** Already in the library, or already in the chosen collection: left unchanged. */
        int alreadyThere;
        final Set<Integer> failedIds = new LinkedHashSet<>();
    }

    private final GameDatabaseHelper db;
    private final IgdbApiService api;
    private final String clientId;
    private final String token;

    BulkAdder(GameDatabaseHelper db, IgdbApiService api, String clientId, String token) {
        this.db = db;
        this.api = api;
        this.clientId = clientId;
        this.token = token;
    }

    /**
     * @param setStatus    gives the status to each new game; games already in the library keep theirs
     * @param collectionId collection that also receives the games, null for none
     * @throws IOException when the game data cannot be read; nothing has been saved then
     */
    Result add(Collection<Integer> ids, Consumer<Game> setStatus, @Nullable Integer collectionId) throws IOException {
        List<Integer> missing = new ArrayList<>();
        for (int id : ids) if (db.getGameByIdObject(id) == null) missing.add(id);

        Map<Integer, Game> found = missing.isEmpty() ? new HashMap<>() : fetch(missing);
        Result result = new Result();
        for (int id : ids) {
            Game inLibrary = db.getGameByIdObject(id);
            if (inLibrary == null && !found.containsKey(id)) {
                result.failedIds.add(id);
                continue;
            }
            if (inLibrary == null) inLibrary = db.getGameByName(found.get(id).getName());

            boolean isNew = inLibrary == null;
            int libraryId;
            if (isNew) {
                Game game = found.get(id);
                setStatus.accept(game);
                libraryId = (int) db.addGame(game);
                if (libraryId == -1) {
                    result.failedIds.add(id);
                    continue;
                }
            } else {
                libraryId = inLibrary.getId();
            }

            if (collectionId != null && !db.getCollectionIdsForGame(libraryId).contains(collectionId)) {
                db.addGameToCollection(collectionId, libraryId);
                result.added++;
            } else if (isNew) {
                result.added++;
            } else {
                result.alreadyThere++;
            }
        }
        return result;
    }

    private Map<Integer, Game> fetch(List<Integer> ids) throws IOException {
        StringBuilder idList = new StringBuilder();
        for (int id : ids) idList.append(idList.length() == 0 ? "" : ",").append(id);

        Map<Integer, Game> games = new HashMap<>();
        for (IgdbGame igdb : body(api.getGames(clientId, token,
                IgdbMapper.DETAIL_FIELDS + "where id = (" + idList + "); limit 500;"))) {
            games.put(igdb.id, IgdbMapper.toGame(igdb));
        }

        // Extra data: the games are worth saving even without it.
        try {
            for (IgdbTimeToBeat times : body(api.getTimeToBeat(clientId, token,
                    "fields game_id, hastily, normally, completely; where game_id = (" + idList + "); limit 500;"))) {
                Game game = games.get(times.game_id);
                if (game != null) game.setHltb(IgdbMapper.toHltb(times));
            }
            for (IgdbGame.IgdbSeries series : body(api.getCollections(clientId, token,
                    "fields name, games.name, games.id; where games = (" + idList + "); limit 500;"))) {
                addSeries(games, series);
            }
        } catch (IOException e) {
            Log.w("BULK_ADD", "Times or series not available", e);
        }
        return games;
    }

    private static void addSeries(Map<Integer, Game> games, IgdbGame.IgdbSeries series) {
        if (series.games == null) return;
        for (IgdbGame.GameInCollection member : series.games) {
            Game game = games.get(member.id);
            if (game == null || !game.getSeriesGames().isEmpty()) continue;
            List<String> others = new ArrayList<>();
            for (IgdbGame.GameInCollection other : series.games) {
                if (other.id != member.id) others.add(other.name + "|" + other.id);
            }
            game.setCollection(series.name);
            game.setSeriesGames(others);
        }
    }

    private static <T> List<T> body(Call<List<T>> call) throws IOException {
        Response<List<T>> response = call.execute();
        if (!response.isSuccessful() || response.body() == null) {
            throw new IOException("IGDB answered HTTP " + response.code());
        }
        return response.body();
    }
}
