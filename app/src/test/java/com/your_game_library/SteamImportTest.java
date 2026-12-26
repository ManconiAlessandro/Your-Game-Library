package com.your_game_library;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Intent;
import android.view.View;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.appcompat.widget.SearchView;
import androidx.recyclerview.widget.RecyclerView;

import com.google.gson.Gson;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, shadows = StoppedGamesTest.KeysWithoutNativeLibrary.class)
public class SteamImportTest {

    private static SteamResponse.SteamGame steam(int id, String name, int minutes) {
        SteamResponse.SteamGame game = new SteamResponse.SteamGame();
        game.appid = id;
        game.name = name;
        game.playtime_forever = minutes;
        return game;
    }

    /** Two played games and two never played. */
    static SteamSyncActivity open() throws Exception {
        SteamSyncActivity activity = Robolectric.buildActivity(SteamSyncActivity.class).setup().get();
        Method show = SteamSyncActivity.class.getDeclaredMethod("showLibrary", List.class);
        show.setAccessible(true);
        show.invoke(activity, new ArrayList<>(Arrays.asList(steam(1, "Portal", 600), steam(2, "Unopened", 0),
                steam(3, "Hades", 1), steam(4, "Port Royale", 0))));
        return activity;
    }

    private static CheckBox neverPlayed(SteamSyncActivity activity) {
        return activity.findViewById(R.id.cbNeverPlayed);
    }

    private static int rows(SteamSyncActivity activity) {
        return ((RecyclerView) activity.findViewById(R.id.rvSteamGames)).getAdapter().getItemCount();
    }

    private static void tapRow(SteamSyncActivity activity, int position) {
        RecyclerView list = activity.findViewById(R.id.rvSteamGames);
        list.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY));
        list.layout(0, 0, 400, 2000);
        list.findViewHolderForAdapterPosition(position).itemView.performClick();
    }

    /** Presses the import button; names sent to the import service, sorted. */
    private static List<String> imported(SteamSyncActivity activity) {
        activity.findViewById(R.id.btnStartSync).performClick();
        Intent service = shadowOf(activity).getNextStartedService();
        if (service == null) return null;
        List<String> names = new ArrayList<>();
        for (SteamResponse.SteamGame game : new Gson().fromJson(service.getStringExtra("GAMES_JSON"),
                SteamResponse.SteamGame[].class)) names.add(game.name);
        Collections.sort(names);
        return names;
    }

    @Test
    public void everythingIsImportedByDefault() throws Exception {
        SteamSyncActivity activity = open();
        assertTrue(neverPlayed(activity).isChecked());
        assertEquals("Import never played games (2)", neverPlayed(activity).getText().toString());
        assertEquals(4, rows(activity));
        assertEquals(Arrays.asList("Hades", "Port Royale", "Portal", "Unopened"), imported(activity));
    }

    @Test
    public void neverPlayedGamesCanBeLeftOutAndTheChoiceIsRemembered() throws Exception {
        SteamSyncActivity activity = open();
        neverPlayed(activity).performClick();
        assertEquals(2, rows(activity));
        assertEquals("Games: 2 of 4", ((TextView) activity.findViewById(R.id.tvPreviewGames)).getText().toString());
        assertEquals(Arrays.asList("Hades", "Portal"), imported(activity));

        SteamSyncActivity next = open();
        assertFalse(neverPlayed(next).isChecked());
        assertEquals(2, rows(next));
        assertEquals(Arrays.asList("Hades", "Portal"), imported(next));
    }

    @Test
    public void choicesOnPlayedGamesStay() throws Exception {
        SteamSyncActivity activity = open();
        tapRow(activity, 0); // Portal is not wanted
        neverPlayed(activity).performClick();
        neverPlayed(activity).performClick();
        assertEquals(4, rows(activity));
        assertEquals(Arrays.asList("Hades", "Port Royale", "Unopened"), imported(activity));
    }

    @Test
    public void toggleAllNeverBringsBackHiddenGames() throws Exception {
        SteamSyncActivity activity = open();
        neverPlayed(activity).performClick();
        activity.findViewById(R.id.btnSelectAll).performClick();
        assertNull("Nothing selected", imported(activity));
        activity.findViewById(R.id.btnSelectAll).performClick();
        assertEquals(Arrays.asList("Hades", "Portal"), imported(activity));
    }

    @Test
    public void searchStaysActive() throws Exception {
        SteamSyncActivity activity = open();
        ((SearchView) activity.findViewById(R.id.svSteamGames)).setQuery("port", false);
        assertEquals(2, rows(activity));
        neverPlayed(activity).performClick();
        assertEquals(1, rows(activity));
    }
}