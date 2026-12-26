package com.your_game_library;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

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

import java.lang.reflect.Field;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ApiKeysTest {

    private Context context;

    @Before
    public void setUp() throws Exception {
        // A closed local port keeps the requests of the real screens offline.
        System.setProperty("https.proxyHost", "127.0.0.1");
        System.setProperty("https.proxyPort", "9");
        context = RuntimeEnvironment.getApplication();
        resetSingleton();
    }

    @After
    public void tearDown() throws Exception {
        System.clearProperty("https.proxyHost");
        System.clearProperty("https.proxyPort");
        GameDatabaseHelper.getInstance(context).close();
        resetSingleton();
    }

    private static void resetSingleton() throws Exception {
        Field instance = GameDatabaseHelper.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, null);
    }

    private static void saveKeys(Context context, String id, String secret, String steam) {
        com.your_game_library.Config.save(context, id, secret, steam);
    }

    private static void type(Activity activity, int id, String text) {
        ((EditText) activity.findViewById(id)).setText(text);
    }

    private static String typed(Activity activity, int id) {
        return ((EditText) activity.findViewById(id)).getText().toString();
    }

    private static void press(int button) {
        ((AlertDialog) ShadowDialog.getLatestDialog()).getButton(button).performClick();
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static boolean opensKeys(Activity activity) {
        Intent next = shadowOf(activity).getNextStartedActivity();
        return next != null && ApiKeysActivity.class.getName().equals(next.getComponent().getClassName());
    }

    @Test
    public void theAppStartsWithoutKeys() {
        assertFalse(com.your_game_library.Config.hasIgdbKeys(context));
        assertFalse(com.your_game_library.Config.hasSteamKey(context));
    }

    @Test
    public void typedKeysAreSavedTrimmedAndShownAgain() {
        ApiKeysActivity screen = Robolectric.buildActivity(ApiKeysActivity.class).setup().get();
        type(screen, R.id.etIgdbClientId, " my id ");
        type(screen, R.id.etIgdbClientSecret, "my secret\n");
        type(screen, R.id.etSteamApiKey, "my steam");
        screen.findViewById(R.id.btnSaveKeys).performClick();
        assertTrue(screen.isFinishing());
        assertTrue(com.your_game_library.Config.hasIgdbKeys(context));

        ApiKeysActivity again = Robolectric.buildActivity(ApiKeysActivity.class).setup().get();
        assertEquals("my id", typed(again, R.id.etIgdbClientId));
        assertEquals("my secret", typed(again, R.id.etIgdbClientSecret));
        assertEquals("my steam", typed(again, R.id.etSteamApiKey));
    }

    @Test
    public void exploreAsksForTheKeysAndGoesOnOnceTheyAreSaved() throws Exception {
        ActivityController<ExploreActivity> screen = Robolectric.buildActivity(ExploreActivity.class).setup();
        press(AlertDialog.BUTTON_POSITIVE);
        assertTrue(opensKeys(screen.get()));
        assertFalse(screen.get().isFinishing());

        Field waiting = ExploreActivity.class.getDeclaredField("waitingForKeys");
        waiting.setAccessible(true);
        assertTrue(waiting.getBoolean(screen.get()));
        screen.pause();
        saveKeys(context, "id", "secret", "");
        screen.resume();
        assertFalse(waiting.getBoolean(screen.get()));
    }

    @Test
    public void screensWithNothingToShowCloseThemselves() {
        Intent intent = new Intent(context, SimilarGamesActivity.class).putExtra("GAME_ID", 1);
        SimilarGamesActivity screen = Robolectric.buildActivity(SimilarGamesActivity.class, intent).setup().get();
        press(AlertDialog.BUTTON_NEGATIVE);
        assertTrue(screen.isFinishing());
    }

    @Test
    public void steamNeedsBothKeys() {
        saveKeys(context, "", "", "steam");
        SteamSyncActivity screen = Robolectric.buildActivity(SteamSyncActivity.class).setup().get();
        assertNull(ShadowDialog.getLatestDialog());
        type(screen, R.id.etSteamId, "12345678901234567");
        screen.findViewById(R.id.btnFetchPreview).performClick();
        assertNotNull(ShadowDialog.getLatestDialog());
        press(AlertDialog.BUTTON_POSITIVE);
        assertTrue(opensKeys(screen));
        assertTrue(screen.findViewById(R.id.btnFetchPreview).isEnabled());
    }

    @Test
    public void settingsOpenTheKeysAndCreditTheOriginal() {
        SettingsActivity screen = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        screen.findViewById(R.id.btnApiKeys).performClick();
        assertTrue(opensKeys(screen));
        String license = ((TextView) screen.findViewById(R.id.tvLicense)).getText().toString();
        assertTrue(license.contains("modified version of Your Game Library by Vagabond1314"));
        assertTrue(license.contains("GNU General Public License v3.0"));
    }
}
