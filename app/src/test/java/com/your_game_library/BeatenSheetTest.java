package com.your_game_library;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.widget.EditText;
import android.widget.Spinner;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;

/** The Beaten sheet, opened from the details of a game and from the Edit screen. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, shadows = StoppedGamesTest.KeysWithoutNativeLibrary.class)
public class BeatenSheetTest {

    private Context context;
    private GameDatabaseHelper db;

    @Before
    public void setUp() throws Exception {
        context = RuntimeEnvironment.getApplication();
        resetSingleton();
        db = GameDatabaseHelper.getInstance(context);
    }

    @After
    public void tearDown() throws Exception {
        db.close();
        resetSingleton();
    }

    private static void resetSingleton() throws Exception {
        Field instance = GameDatabaseHelper.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, null);
    }

    /** Saved like the Steam import does: 740 minutes, no finish date. */
    private int fromSteam() {
        Game game = StoppedGamesTest.game("Steam game", "planned", null);
        SteamSyncService.setImportedStatus(game, 740 / 60f, "10.10.2025", "26.12.2026");
        db.addGame(game);
        return db.getGameByName("Steam game").getId();
    }

    private BottomSheetDialog sheetInDetails(int id) throws Exception {
        Activity activity = Robolectric.buildActivity(MyGameDetailsActivity.class,
                new Intent(context, MyGameDetailsActivity.class).putExtra("gameId", id)).setup().get();
        Method show = MyGameDetailsActivity.class.getDeclaredMethod("showCompletedBottomSheet");
        show.setAccessible(true);
        show.invoke(activity);
        return (BottomSheetDialog) ShadowDialog.getLatestDialog();
    }

    private AddGameActivity edit(int id) {
        return Robolectric.buildActivity(AddGameActivity.class,
                new Intent(context, AddGameActivity.class).putExtra("gameId", id)).setup().get();
    }

    private static BottomSheetDialog chooseBeaten(AddGameActivity activity) {
        ((Spinner) activity.findViewById(R.id.spCategory)).setSelection(2);
        shadowOf(Looper.getMainLooper()).idle();
        return (BottomSheetDialog) ShadowDialog.getLatestDialog();
    }

    private static EditText hours(BottomSheetDialog sheet) {
        return sheet.findViewById(R.id.etTimeSpent);
    }

    private void waitUntilBeaten(int id) throws Exception {
        for (int i = 0; i < 200 && !"completed".equals(db.getGameByIdObject(id).getCategory()); i++) {
            Thread.sleep(25);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertEquals("completed", db.getGameByIdObject(id).getCategory());
    }

    @Test
    public void detailsSheetShowsAndKeepsTheSteamHours() throws Exception {
        int id = fromSteam();
        BottomSheetDialog sheet = sheetInDetails(id);
        assertEquals("12.33", hours(sheet).getText().toString());

        sheet.findViewById(R.id.btnSaveCompletedStats).performClick();
        waitUntilBeaten(id);
        assertEquals(12.33f, db.getGameByIdObject(id).getTime(), 0.001f);
    }

    @Test
    public void detailsSheetUsesTheLogbookWhenHigher() throws Exception {
        int id = fromSteam();
        Game game = db.getGameByIdObject(id);
        game.setPlaytimeLogs(Arrays.asList("01.01.2026|5", "02.01.2026|20.5"));
        db.updateGame(game);
        assertEquals("20.5", hours(sheetInDetails(id)).getText().toString());
    }

    @Test
    public void unknownHoursStayEmpty() throws Exception {
        db.addGame(StoppedGamesTest.game("No hours", "planned", null));
        int id = db.getGameByName("No hours").getId();
        assertEquals("", hours(sheetInDetails(id)).getText().toString());
        assertEquals("", hours(chooseBeaten(edit(id))).getText().toString());
    }

    @Test
    public void editSheetShowsAndKeepsTheSteamHours() {
        int id = fromSteam();
        AddGameActivity activity = edit(id);
        BottomSheetDialog sheet = chooseBeaten(activity);
        assertEquals("12.33", hours(sheet).getText().toString());

        sheet.findViewById(R.id.btnSaveCompletedStats).performClick();
        activity.findViewById(R.id.buttonAddGame).performClick();
        Game saved = db.getGameByIdObject(id);
        assertEquals("completed", saved.getCategory());
        assertEquals(12.33f, saved.getTime(), 0.001f);
        assertTrue(saved.getDescription().contains("Time Spent: 12.33 hours"));
    }

    @Test
    public void hoursChangedInTheEditSheetAreSaved() {
        int id = fromSteam();
        AddGameActivity activity = edit(id);
        BottomSheetDialog sheet = chooseBeaten(activity);
        hours(sheet).setText("15");
        sheet.findViewById(R.id.btnSaveCompletedStats).performClick();
        activity.findViewById(R.id.buttonAddGame).performClick();
        assertEquals(15f, db.getGameByIdObject(id).getTime(), 0f);
    }

    @Test
    public void hoursClearedInTheEditSheetAreRemoved() {
        int id = fromSteam();
        AddGameActivity activity = edit(id);
        BottomSheetDialog sheet = chooseBeaten(activity);
        hours(sheet).setText("");
        sheet.findViewById(R.id.btnSaveCompletedStats).performClick();
        activity.findViewById(R.id.buttonAddGame).performClick();
        assertNull(db.getGameByIdObject(id).getTime());
    }
}