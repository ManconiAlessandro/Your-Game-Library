package com.your_game_library;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.robolectric.Shadows.shadowOf;

import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.ChipGroup;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;

import retrofit2.Call;
import retrofit2.Response;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ExploreSelectionTest {

    private GameDatabaseHelper db;
    private final List<String> requests = new ArrayList<>();
    private boolean offline = false;

    @Before
    public void setUp() throws Exception {
        // A closed local port keeps the requests of the real screen offline.
        System.setProperty("https.proxyHost", "127.0.0.1");
        System.setProperty("https.proxyPort", "9");
        resetSingleton();
        db = GameDatabaseHelper.getInstance(RuntimeEnvironment.getApplication());
        com.your_game_library.Config.save(RuntimeEnvironment.getApplication(), "id", "secret", "");
    }

    @After
    public void tearDown() throws Exception {
        System.clearProperty("https.proxyHost");
        System.clearProperty("https.proxyPort");
        db.close();
        resetSingleton();
    }

    private static void resetSingleton() throws Exception {
        Field instance = GameDatabaseHelper.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, null);
    }

    static IgdbGame igdb(int id, String name) {
        IgdbGame game = new IgdbGame();
        game.id = id;
        game.name = name;
        game.total_rating = 80;
        return game;
    }

    /** Knows the games 101, 102 and 103. */
    private IgdbApiService fakeApi() {
        return (IgdbApiService) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IgdbApiService.class}, (proxy, method, args) -> {
                    String query = (String) args[2];
                    requests.add(method.getName());
                    List<Object> answer = new ArrayList<>();
                    switch (method.getName()) {
                        case "getGames":
                            for (int id = 101; id <= 103; id++) {
                                if (query.contains(String.valueOf(id))) answer.add(igdb(id, "Game " + id));
                            }
                            break;
                        case "getTimeToBeat":
                            IgdbTimeToBeat times = new IgdbTimeToBeat();
                            times.game_id = 101;
                            times.hastily = 7200;
                            answer.add(times);
                            break;
                        case "getCollections":
                            IgdbGame.IgdbSeries series = new IgdbGame.IgdbSeries();
                            series.name = "Saga";
                            series.games = new ArrayList<>();
                            for (int id : new int[]{102, 900}) {
                                IgdbGame.GameInCollection member = new IgdbGame.GameInCollection();
                                member.id = id;
                                member.name = "Game " + id;
                                series.games.add(member);
                            }
                            answer.add(series);
                            break;
                        default:
                            fail("Unexpected request " + method.getName());
                    }
                    return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Call.class},
                            (call, m, a) -> {
                                // The list asks for its next page by itself: leave it waiting.
                                if (m.getName().equals("enqueue")) return null;
                                if (!m.getName().equals("execute")) throw new UnsupportedOperationException(m.getName());
                                if (offline) throw new IOException("offline");
                                return Response.success(answer);
                            });
                });
    }

    private BulkAdder adder() {
        return new BulkAdder(db, fakeApi(), "id", "token");
    }

    @Test
    public void addsAllTheGamesWithOneRequestForTheirData() throws Exception {
        BulkAdder.Result result = adder().add(Arrays.asList(101, 102, 103), g -> g.setCategory("planned"), null);

        assertEquals(3, result.added);
        assertEquals(3, db.getGamesByCategoryObject("planned").size());
        assertEquals("2h|-|-", db.getGameByIdObject(101).getHltb());
        assertEquals("Saga", db.getGameByIdObject(102).getCollection());
        assertEquals(Collections.singletonList("Game 900|900"), db.getGameByIdObject(102).getSeriesGames());
        assertEquals(Arrays.asList("getGames", "getTimeToBeat", "getCollections"), requests);
    }

    @Test
    public void gamesInTheLibraryKeepTheirStatus() throws Exception {
        Game mine = StoppedGamesTest.game("Game 101", "completed", 12f);
        mine.setId(101);
        db.addGame(mine);
        // Same game, saved by hand or by Steam with another id.
        db.addGame(StoppedGamesTest.game("Game 102", "playing", 3f));

        BulkAdder.Result result = adder().add(Arrays.asList(101, 102, 103), g -> g.setCategory("planned"), null);

        assertEquals(1, result.added);
        assertEquals(2, result.alreadyThere);
        assertEquals("completed", db.getGameByIdObject(101).getCategory());
        assertEquals(12f, db.getGameByIdObject(101).getTime(), 0f);
        assertEquals("playing", db.getGameByName("Game 102").getCategory());
    }

    @Test
    public void unknownGamesAreReported() throws Exception {
        BulkAdder.Result result = adder().add(Arrays.asList(101, 555), g -> g.setCategory("planned"), null);
        assertEquals(1, result.added);
        assertEquals(Collections.singleton(555), result.failedIds);
    }

    @Test
    public void nothingIsSavedWhenIgdbIsUnreachable() {
        offline = true;
        try {
            adder().add(Arrays.asList(101, 102), g -> g.setCategory("planned"), null);
            fail("The error must reach the caller");
        } catch (IOException expected) {
            assertTrue(db.getAllGames().isEmpty());
        }
    }

    @Test
    public void collectionGetsNewAndLibraryGames() throws Exception {
        Game mine = StoppedGamesTest.game("Game 101", "completed", 12f);
        mine.setId(101);
        db.addGame(mine);
        int collection = (int) db.addCollection("Favourites", null, 0, 1);

        BulkAdder.Result first = adder().add(Arrays.asList(101, 102), g -> g.setCategory("planned"), collection);
        BulkAdder.Result second = adder().add(Arrays.asList(101, 102), g -> g.setCategory("planned"), collection);

        assertEquals(2, first.added);
        assertEquals(0, second.added);
        assertEquals(2, second.alreadyThere);
        assertEquals(2, db.getGamesInCollection(collection).size());
        assertEquals("completed", db.getGameByIdObject(101).getCategory());
        assertEquals("planned", db.getGameByIdObject(102).getCategory());
    }

    // --- Screen ---

    private static Field field(String name) throws Exception {
        Field field = ExploreActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private void fill(ExploreActivity activity) throws Exception {
        field("igdbApi").set(activity, fakeApi());
        field("accessToken").set(activity, "token");
        @SuppressWarnings("unchecked")
        List<IgdbGame> games = (List<IgdbGame>) field("games").get(activity);
        for (int id = 101; id <= 103; id++) games.add(igdb(id, "Game " + id));
        RecyclerView list = activity.findViewById(R.id.recyclerRawg);
        list.getAdapter().notifyDataSetChanged();
        layout(list);
    }

    private static void layout(View view) {
        shadowOf(Looper.getMainLooper()).idle();
        view.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(3000, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, 400, 3000);
    }

    private static View card(ExploreActivity activity, int position) {
        RecyclerView list = activity.findViewById(R.id.recyclerRawg);
        return list.findViewHolderForAdapterPosition(position).itemView;
    }

    private static void waitFor(BooleanSupplier condition) throws Exception {
        for (int i = 0; i < 200 && !condition.getAsBoolean(); i++) {
            Thread.sleep(25);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue("Timed out", condition.getAsBoolean());
    }

    private static void choose(ExploreActivity activity, int row) {
        activity.findViewById(R.id.btnAddSelected).performClick();
        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        dialog.getListView().performItemClick(null, row, row);
        shadowOf(Looper.getMainLooper()).idle();
    }

    @Test
    public void longPressAndTapSelectThenAddToPlanned() throws Exception {
        ExploreActivity activity = Robolectric.buildActivity(ExploreActivity.class).setup().get();
        fill(activity);
        View bar = activity.findViewById(R.id.selectionBar);
        assertEquals(View.GONE, bar.getVisibility());

        card(activity, 0).performLongClick();
        card(activity, 1).performClick();
        card(activity, 2).performClick();
        card(activity, 1).performClick();
        assertEquals(View.VISIBLE, bar.getVisibility());
        assertEquals("Selected: 2", ((TextView) activity.findViewById(R.id.tvSelectionCount)).getText().toString());
        assertTrue(card(activity, 0).isSelected());
        assertFalse(card(activity, 1).isSelected());
        assertNull("A tap must not open the game", shadowOf(activity).getNextStartedActivity());

        choose(activity, 1);
        waitFor(() -> bar.getVisibility() == View.GONE);
        assertEquals(2, db.getGamesByCategoryObject("planned").size());
        assertNull(db.getGameByIdObject(102));
    }

    @Test
    public void stoppedAsksOutcomeAndReasonOnceForAll() throws Exception {
        ExploreActivity activity = Robolectric.buildActivity(ExploreActivity.class).setup().get();
        fill(activity);
        card(activity, 0).performLongClick();
        card(activity, 1).performClick();
        choose(activity, 3);

        BottomSheetDialog sheet = (BottomSheetDialog) ShadowDialog.getLatestDialog();
        assertEquals(View.GONE, sheet.findViewById(R.id.tilStopHours).getVisibility());
        ((ChipGroup) sheet.findViewById(R.id.cgStopOutcome)).check(R.id.chipDropped);
        ((ChipGroup) sheet.findViewById(R.id.cgStopReason)).check(R.id.chipReasonBored);
        sheet.findViewById(R.id.btnSaveStoppedGame).performClick();

        waitFor(() -> db.getGamesByCategoryObject(Game.CATEGORY_STOPPED).size() == 2);
        assertTrue(db.getGameByIdObject(101).isDropped());
        assertEquals("Bored", db.getGameByIdObject(102).getStopReason());
    }

    @Test
    public void selectionStaysAfterAnErrorAndBackClosesIt() throws Exception {
        ExploreActivity activity = Robolectric.buildActivity(ExploreActivity.class).setup().get();
        fill(activity);
        offline = true;
        card(activity, 0).performLongClick();
        choose(activity, 1);
        View add = activity.findViewById(R.id.btnAddSelected);
        waitFor(add::isEnabled);
        assertEquals("Selected: 1", ((TextView) activity.findViewById(R.id.tvSelectionCount)).getText().toString());
        assertTrue(db.getAllGames().isEmpty());

        activity.getOnBackPressedDispatcher().onBackPressed();
        assertEquals(View.GONE, activity.findViewById(R.id.selectionBar).getVisibility());
        assertFalse(activity.isFinishing());
        activity.getOnBackPressedDispatcher().onBackPressed();
        assertTrue(activity.isFinishing());
    }

    /** Text of the status badge, null when hidden. */
    private static String badge(ExploreActivity activity, int position) {
        View card = card(activity, position);
        if (card.findViewById(R.id.llTimeSpentPlaying).getVisibility() != View.VISIBLE) return null;
        return ((TextView) card.findViewById(R.id.tvGameTimeSpentPlaying)).getText().toString();
    }

    private void save(int id, String name, String category, String outcome) {
        Game game = StoppedGamesTest.game(name, category, null);
        game.setId(id);
        if (outcome != null) game.markStopped(outcome, null, null, null);
        db.addGame(game);
    }

    @Test
    public void everyStatusHasItsBadge() {
        save(1, "A", "playing", null);
        save(2, "B", "planned", null);
        save(3, "C", "completed", null);
        save(4, "D", "stopped", Game.OUTCOME_PAUSED);
        save(5, "E", "stopped", Game.OUTCOME_DROPPED);
        LibraryStatuses library = db.getLibraryStatuses();
        assertEquals(LibraryStatuses.Status.PLAYING, library.find(igdb(1, "A")));
        assertEquals(LibraryStatuses.Status.PLANNED, library.find(igdb(2, "B")));
        assertEquals(LibraryStatuses.Status.BEATEN, library.find(igdb(3, "C")));
        assertEquals(LibraryStatuses.Status.PAUSED, library.find(igdb(4, "D")));
        assertEquals(LibraryStatuses.Status.DROPPED, library.find(igdb(5, "E")));
        assertNull(library.find(igdb(6, "F")));
        assertNull(library.find(igdb(7, null)));
    }

    @Test
    public void badgeShowsLibraryGamesInListAndGrid() throws Exception {
        save(101, "Another title", "completed", null);
        // Same game, saved by hand or by Steam with another id.
        save(7, "Game 102", "stopped", Game.OUTCOME_DROPPED);
        ExploreActivity activity = Robolectric.buildActivity(ExploreActivity.class).setup().get();
        fill(activity);
        for (int layout = 0; layout < 2; layout++) {
            assertEquals("Beaten", badge(activity, 0));
            assertEquals("Dropped", badge(activity, 1));
            assertNull(badge(activity, 2));
            activity.findViewById(R.id.btnToggleLayout).performClick();
            layout(activity.findViewById(R.id.recyclerRawg));
        }
    }

    @Test
    public void badgeFollowsTheChangesOfTheLibrary() throws Exception {
        ActivityController<ExploreActivity> screen = Robolectric.buildActivity(ExploreActivity.class).setup();
        ExploreActivity activity = screen.get();
        fill(activity);
        assertNull(badge(activity, 0));

        // Added from the details, then back to the list.
        screen.pause();
        save(101, "Game 101", "playing", null);
        screen.resume();
        layout(activity.findViewById(R.id.recyclerRawg));
        assertEquals("Playing", badge(activity, 0));

        // Added with the multiple selection.
        card(activity, 1).performLongClick();
        choose(activity, 1);
        waitFor(() -> activity.findViewById(R.id.selectionBar).getVisibility() == View.GONE);
        layout(activity.findViewById(R.id.recyclerRawg));
        assertEquals("Planned", badge(activity, 1));

        screen.pause();
        db.deleteGame(101);
        screen.resume();
        layout(activity.findViewById(R.id.recyclerRawg));
        assertNull(badge(activity, 0));
    }

    @Test
    public void selectionSurvivesRotation() throws Exception {
        ActivityController<ExploreActivity> first = Robolectric.buildActivity(ExploreActivity.class).setup();
        fill(first.get());
        card(first.get(), 0).performLongClick();
        Bundle state = new Bundle();
        first.saveInstanceState(state);

        ExploreActivity second = Robolectric.buildActivity(ExploreActivity.class).setup(state).get();
        assertEquals("Selected: 1", ((TextView) second.findViewById(R.id.tvSelectionCount)).getText().toString());
    }
}
