package com.your_game_library;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
import android.os.Looper;
import android.view.View;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.ChipGroup;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowDialog;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, shadows = StoppedGamesTest.KeysWithoutNativeLibrary.class)
public class StoppedGamesTest {

    /** The native library with the API keys only loads on Android: here the keys are fake. */
    @Implements(com.your_game_library.Config.class)
    public static class KeysWithoutNativeLibrary {
        @Implementation
        protected static void __staticInitializer__() {
        }

        @Implementation
        protected static String getIgdbClientId() {
            return "test";
        }

        @Implementation
        protected static String getIgdbClientSecret() {
            return "test";
        }

        @Implementation
        protected static String getSteamAPIKEY() {
            return "test";
        }
    }

    private Context context;
    private GameDatabaseHelper db;

    @Before
    public void setUp() throws Exception {
        context = RuntimeEnvironment.getApplication();
        resetSingleton();
    }

    @After
    public void tearDown() throws Exception {
        if (db != null) db.close();
        resetSingleton();
    }

    private void resetSingleton() throws Exception {
        Field instance = GameDatabaseHelper.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, null);
    }

    static Game game(String name, String category, Float time, String... genres) {
        return new Game(0, name, category, "", 0f, null, new ArrayList<>(), Arrays.asList(genres),
                new ArrayList<>(), "", "", "", new ArrayList<>(), new ArrayList<>(), "", new ArrayList<>(),
                0f, "", "", "Main Game", "", "", "", new ArrayList<>(), "", null, null, null, null, null,
                null, null, null, null, time, new ArrayList<>());
    }

    private static Game stopped(String name, String outcome, Float hours, String... genres) {
        Game game = game(name, "playing", null, genres);
        game.markStopped(outcome, "01.02.2026", "Bored", hours);
        return game;
    }

    private static void waitFor(BooleanSupplier condition) throws Exception {
        for (int i = 0; i < 200 && !condition.getAsBoolean(); i++) {
            Thread.sleep(25);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue("Timed out", condition.getAsBoolean());
    }

    @Test
    public void upgradeFrom18KeepsTheGames() {
        java.io.File file = context.getDatabasePath("games.db");
        assertTrue(file.getParentFile().isDirectory() || file.getParentFile().mkdirs());
        // Build a real version 18 file: today's tables without the three new columns.
        db = new GameDatabaseHelper(context);
        SQLiteDatabase current = db.getWritableDatabase();
        String createGames = android.database.DatabaseUtils.stringForQuery(current,
                "SELECT sql FROM sqlite_master WHERE name='games'", null);
        db.close();
        assertTrue(context.deleteDatabase("games.db"));
        SQLiteDatabase old = SQLiteDatabase.openOrCreateDatabase(file, null);
        String oldSql = createGames.replace(",stopOutcome TEXT,dateStopped TEXT,stopReason TEXT", "");
        assertFalse(oldSql.contains("stopOutcome"));
        old.execSQL(oldSql);
        old.execSQL("INSERT INTO games (name, category, time, dateEndCompleted) VALUES ('Old', 'completed', 12.5, '03.04.2025')");
        old.setVersion(18);
        old.close();

        db = new GameDatabaseHelper(context);
        Game game = db.getGameByName("Old");
        assertEquals("completed", game.getCategory());
        assertEquals(12.5f, game.getTime(), 0f);
        assertEquals("03.04.2025", game.getDateEndCompleted());
        assertNull(game.getStopOutcome());

        game.markStopped(Game.OUTCOME_DROPPED, "05.05.2026", "Too hard", 13f);
        db.updateGame(game);
        assertTrue(db.getGameByName("Old").isDropped());
        assertEquals(19, db.getReadableDatabase().getVersion());
    }

    @Test
    public void sharedDatabaseStaysOpenForTheOtherScreens() {
        db = GameDatabaseHelper.getInstance(context);
        SQLiteDatabase usedByAnotherScreen = db.getReadableDatabase();
        db.addGame(game("A", "planned", null));
        Game game = db.getGameByName("A");
        db.updateGame(game);
        db.isGameExists("A");
        db.getCategoryByGameName("A");
        int collection = (int) db.addCollection("C", null, 0, 1);
        db.addGameToCollection(collection, game.getId());
        db.removeGameFromCollection(collection, game.getId());
        db.deleteCollection(collection);
        db.deleteGame(game.getId());
        assertTrue(usedByAnotherScreen.isOpen());
    }

    @Test
    public void copyOfTheOpenDatabaseFileHasTheLatestGames() throws Exception {
        db = GameDatabaseHelper.getInstance(context);
        db.addGame(game("Just added", "planned", null));
        java.io.File copy = new java.io.File(context.getCacheDir(), "backup.db");
        java.nio.file.Files.copy(context.getDatabasePath("games.db").toPath(), copy.toPath());
        try (SQLiteDatabase backup = SQLiteDatabase.openDatabase(copy.getPath(), null, SQLiteDatabase.OPEN_READONLY)) {
            assertEquals(1, android.database.DatabaseUtils.queryNumEntries(backup, "games"));
        }
    }
    @Test
    public void stopDataIsSavedAndCounted() {
        db = GameDatabaseHelper.getInstance(context);
        assertTrue(db.addGame(stopped("Dropped one", Game.OUTCOME_DROPPED, 3f)) != -1);
        assertTrue(db.addGame(stopped("Paused one", Game.OUTCOME_PAUSED, null)) != -1);

        Game read = db.getGameByName("Dropped one");
        assertTrue(read.isDropped());
        assertFalse(read.isPaused());
        assertEquals("01.02.2026", read.getDateStopped());
        assertEquals("Bored", read.getStopReason());
        assertTrue(db.getGameByName("Paused one").isPaused());
        assertEquals(2, db.getGamesByCategoryObject(Game.CATEGORY_STOPPED).size());
        assertEquals(2, db.getStatsForWidget().stopped);
        assertEquals(0, db.getStatsForWidget().completed);
    }

    @Test
    public void hoursComeFromTheLogbookWhenHigher() {
        Game game = game("Logs", "playing", 2f);
        game.setPlaytimeLogs(new ArrayList<>(Arrays.asList("01.01.2026|1.5", "02.01.2026|7.5", "broken")));
        assertEquals(7.5f, game.getHoursPlayed(), 0f);
    }

    @Test
    public void steamImportPutsPlayedGamesInPaused() {
        Game played = game("Played", "planned", null);
        SteamSyncService.setImportedStatus(played, 4f, "10.10.2025", "26.12.2026");
        assertTrue(played.isPaused());
        assertEquals("10.10.2025", played.getDateStopped());
        assertEquals(4f, played.getTime(), 0f);

        Game untouched = game("Untouched", "planned", null);
        SteamSyncService.setImportedStatus(untouched, 0f, null, "26.12.2026");
        assertEquals("planned", untouched.getCategory());
        assertEquals("26.12.2026", untouched.getDateAddedPlanned());
    }

    @Test
    public void steamImportSavesANewGame() throws Exception {
        db = GameDatabaseHelper.getInstance(context);
        SteamSyncService service = Robolectric.buildService(SteamSyncService.class).get();
        Field helper = SteamSyncService.class.getDeclaredField("dbHelper");
        helper.setAccessible(true);
        helper.set(service, db);
        SteamResponse.SteamGame steam = new SteamResponse.SteamGame();
        steam.name = "From Steam";
        java.lang.reflect.Method save = SteamSyncService.class.getDeclaredMethod("saveGameAsFallback",
                SteamResponse.SteamGame.class, Float.class, String.class, String.class);
        save.setAccessible(true);
        save.invoke(service, steam, 6f, "10.10.2025", "26.12.2026");

        Game saved = db.getGameByName("From Steam");
        assertNotNull(saved);
        assertTrue(saved.isPaused());
    }

    @Test
    public void sheetReturnsTheChoicesAndPrefills() {
        AddGameActivity activity = Robolectric.buildActivity(AddGameActivity.class).setup().get();
        List<Object> result = new ArrayList<>();
        BottomSheetDialog sheet = StoppedSheet.show(activity, stopped("X", Game.OUTCOME_DROPPED, 3f),
                (outcome, date, reason, hours) -> result.addAll(Arrays.asList(outcome, date, reason, hours)), null);
        ChipGroup outcome = sheet.findViewById(R.id.cgStopOutcome);
        assertEquals(R.id.chipDropped, outcome.getCheckedChipId());
        assertEquals(R.id.chipReasonBored, ((ChipGroup) sheet.findViewById(R.id.cgStopReason)).getCheckedChipId());

        outcome.check(R.id.chipPaused);
        ((ChipGroup) sheet.findViewById(R.id.cgStopReason)).check(R.id.chipReasonTime);
        ((EditText) sheet.findViewById(R.id.etStopHours)).setText("4,5");
        sheet.findViewById(R.id.btnSaveStoppedGame).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(Arrays.asList(Game.OUTCOME_PAUSED, "01.02.2026", "No time", 4.5f), result);
        assertFalse(sheet.isShowing());
    }

    @Test
    public void editingAStoppedGameKeepsItsStopData() {
        db = GameDatabaseHelper.getInstance(context);
        db.addGame(stopped("Edit me", Game.OUTCOME_DROPPED, 3f));
        int id = db.getGameByName("Edit me").getId();
        AddGameActivity activity = Robolectric.buildActivity(AddGameActivity.class,
                new Intent(context, AddGameActivity.class).putExtra("gameId", id)).setup().get();
        assertEquals(Game.CATEGORY_STOPPED, ((Spinner) activity.findViewById(R.id.spCategory)).getSelectedItem());
        activity.findViewById(R.id.buttonAddGame).performClick();

        Game read = db.getGameByIdObject(id);
        assertTrue(read.isDropped());
        assertEquals("Bored", read.getStopReason());
        assertEquals(3f, read.getTime(), 0f);
    }

    @Test
    public void addingANewGameByHandAsStopped() {
        db = GameDatabaseHelper.getInstance(context);
        AddGameActivity activity = Robolectric.buildActivity(AddGameActivity.class).setup().get();
        ((EditText) activity.findViewById(R.id.etName)).setText("By hand");
        ((Spinner) activity.findViewById(R.id.spCategory)).setSelection(3);
        shadowOf(Looper.getMainLooper()).idle();
        BottomSheetDialog sheet = (BottomSheetDialog) ShadowDialog.getLatestDialog();
        ((ChipGroup) sheet.findViewById(R.id.cgStopOutcome)).check(R.id.chipDropped);
        ((EditText) sheet.findViewById(R.id.etStopHours)).setText("2");
        sheet.findViewById(R.id.btnSaveStoppedGame).performClick();
        activity.findViewById(R.id.buttonAddGame).performClick();

        Game read = db.getGameByName("By hand");
        assertTrue(read.isDropped());
        assertEquals(2f, read.getTime(), 0f);
    }

    @Test
    public void detailsShowTheOutcomeAndLongPressEditsIt() throws Exception {
        db = GameDatabaseHelper.getInstance(context);
        db.addGame(stopped("Details", Game.OUTCOME_DROPPED, 3f));
        int id = db.getGameByName("Details").getId();
        MyGameDetailsActivity activity = Robolectric.buildActivity(MyGameDetailsActivity.class,
                new Intent(context, MyGameDetailsActivity.class).putExtra("gameId", id)).setup().get();
        View box = activity.findViewById(R.id.userStatsStoppedContainer);
        waitFor(() -> box.getVisibility() == View.VISIBLE);
        assertEquals("Bored", ((TextView) activity.findViewById(R.id.tvUserStopReason)).getText().toString());
        assertEquals("3.0h", ((TextView) activity.findViewById(R.id.tvUserStopTime)).getText().toString());

        box.performLongClick();
        BottomSheetDialog sheet = (BottomSheetDialog) ShadowDialog.getLatestDialog();
        ((ChipGroup) sheet.findViewById(R.id.cgStopOutcome)).check(R.id.chipPaused);
        sheet.findViewById(R.id.btnSaveStoppedGame).performClick();
        waitFor(() -> db.getGameByIdObject(id).isPaused());
    }

    @Test
    public void statisticsShowDroppedGenres() throws Exception {
        db = GameDatabaseHelper.getInstance(context);
        db.addGame(stopped("A", Game.OUTCOME_DROPPED, 3f, "RPG"));
        db.addGame(stopped("B", Game.OUTCOME_PAUSED, 3f, "Puzzle"));
        StatisticsActivity activity = Robolectric.buildActivity(StatisticsActivity.class).setup().get();
        android.widget.LinearLayout dropped = activity.findViewById(R.id.llDroppedGenresContainer);
        waitFor(() -> dropped.getChildCount() == 1);
        assertEquals(View.VISIBLE, activity.findViewById(R.id.cardDroppedGenres).getVisibility());
    }

    @Test
    public void wheelOffersPausedButNotDroppedGames() throws Exception {
        db = GameDatabaseHelper.getInstance(context);
        db.addGame(stopped("Dropped", Game.OUTCOME_DROPPED, 3f));
        db.addGame(stopped("Paused", Game.OUTCOME_PAUSED, 3f));
        RandomPickerActivity activity = Robolectric.buildActivity(RandomPickerActivity.class).setup().get();
        Spinner source = activity.findViewById(R.id.spinnerSource);
        assertEquals("Paused Games", source.getItemAtPosition(4));
        source.setSelection(4);
        androidx.recyclerview.widget.RecyclerView list = activity.findViewById(R.id.recyclerWheelGames);
        waitFor(() -> list.getAdapter() != null);
        assertEquals(1, list.getAdapter().getItemCount());
    }

    @Test
    public void searchResultCanBeSavedAsStopped() throws Exception {
        db = GameDatabaseHelper.getInstance(context);
        // The screen asks IGDB for the game: a closed local port keeps the test offline.
        System.setProperty("https.proxyHost", "127.0.0.1");
        System.setProperty("https.proxyPort", "9");
        try {
            GameDetailsActivity activity = Robolectric.buildActivity(GameDetailsActivity.class,
                    new Intent(context, GameDetailsActivity.class).putExtra("game_name", "Found")).setup().get();
            Field shown = GameDetailsActivity.class.getDeclaredField("game");
            shown.setAccessible(true);
            shown.set(activity, game("Found", "", null, "RPG"));
            activity.findViewById(R.id.btnAddStopped).performClick();
            BottomSheetDialog sheet = (BottomSheetDialog) ShadowDialog.getLatestDialog();
            ((ChipGroup) sheet.findViewById(R.id.cgStopOutcome)).check(R.id.chipDropped);
            ((ChipGroup) sheet.findViewById(R.id.cgStopReason)).check(R.id.chipReasonHard);
            ((EditText) sheet.findViewById(R.id.etStopHours)).setText("6");
            sheet.findViewById(R.id.btnSaveStoppedGame).performClick();
            waitFor(() -> db.getGameByName("Found") != null);
        } finally {
            System.clearProperty("https.proxyHost");
            System.clearProperty("https.proxyPort");
        }
        Game read = db.getGameByName("Found");
        assertTrue(read.isDropped());
        assertEquals("Too hard", read.getStopReason());
        assertEquals(6f, read.getTime(), 0f);
    }

    @Test
    public void mainScreenHasTheStoppedTab() throws Exception {
        db = GameDatabaseHelper.getInstance(context);
        db.addGame(stopped("Dropped", Game.OUTCOME_DROPPED, 3f));
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        activity.findViewById(R.id.buttonStopped).performClick();
        TextView count = activity.findViewById(R.id.tvStoppedCount);
        waitFor(() -> count.getVisibility() == View.VISIBLE && "1".contentEquals(count.getText()));
        assertEquals(View.GONE, activity.findViewById(R.id.tvPlayingCount).getVisibility());
    }
}