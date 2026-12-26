package com.your_game_library;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SearchView;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textfield.TextInputEditText;
import com.google.gson.Gson;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class SteamSyncActivity extends AppCompatActivity {

    private TextInputEditText etSteamId;
    private Spinner spinnerCountry;
    private Button btnFetchPreview, btnStartSync, btnSelectAll;
    private LinearLayout llInputContainer, llPreviewContainer;
    private TextView tvPreviewGames;
    private RecyclerView rvSteamGames;
    private SearchView svSteamGames;

    private SteamApiService steamApi;
    private List<SteamResponse.SteamGame> fetchedSteamGames = new ArrayList<>();
    /** The fetched games without those left out by the "never played" checkbox. */
    private final List<SteamResponse.SteamGame> shownSteamGames = new ArrayList<>();
    private List<SteamResponse.SteamGame> selectedGamesToSync = new ArrayList<>();
    private CheckBox cbNeverPlayed;
    private SteamPreviewAdapter adapter;
    private boolean isAllSelected = true;

    private static final String PREF_NAME = "app_settings";
    private static final String KEY_STEAM_ID = "saved_steam_id";
    private static final String KEY_STEAM_COUNTRY = "steam_country_code";
    private static final String KEY_STEAM_NEVER_PLAYED = "steam_import_never_played";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_steam_sync);
        getWindow().setStatusBarColor(Color.parseColor("#121212"));

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        toolbar.setNavigationOnClickListener(v -> finish());

        Retrofit steamRetrofit = new Retrofit.Builder()
                .baseUrl("https://api.steampowered.com/")
                .addConverterFactory(GsonConverterFactory.create())
                .build();
        steamApi = steamRetrofit.create(SteamApiService.class);

        etSteamId = findViewById(R.id.etSteamId);
        spinnerCountry = findViewById(R.id.spinnerCountry);
        btnFetchPreview = findViewById(R.id.btnFetchPreview);
        btnStartSync = findViewById(R.id.btnStartSync);
        btnSelectAll = findViewById(R.id.btnSelectAll);
        llInputContainer = findViewById(R.id.llInputContainer);
        llPreviewContainer = findViewById(R.id.llPreviewContainer);
        tvPreviewGames = findViewById(R.id.tvPreviewGames);
        rvSteamGames = findViewById(R.id.rvSteamGames);
        svSteamGames = findViewById(R.id.svSteamGames);

        cbNeverPlayed = findViewById(R.id.cbNeverPlayed);

        rvSteamGames.setLayoutManager(new LinearLayoutManager(this));

        // 1. ЗБЕРЕЖЕНИЙ STEAM ID
        SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        String savedSteamId = prefs.getString(KEY_STEAM_ID, "");
        if (!savedSteamId.isEmpty()) {
            etSteamId.setText(savedSteamId);
            etSteamId.setSelection(savedSteamId.length());
        }

        cbNeverPlayed.setChecked(prefs.getBoolean(KEY_STEAM_NEVER_PLAYED, true));
        cbNeverPlayed.setOnCheckedChangeListener((button, include) -> {
            prefs.edit().putBoolean(KEY_STEAM_NEVER_PLAYED, include).apply();
            // The choices already made on the played games stay as they are.
            for (SteamResponse.SteamGame game : fetchedSteamGames) {
                if (!isNeverPlayed(game)) continue;
                selectedGamesToSync.remove(game);
                if (include && isAllSelected) selectedGamesToSync.add(game);
            }
            updateShownGames();
        });

        // 2. ДИНАМІЧНИЙ СПИСОК КРАЇН
        List<String> countryList = new ArrayList<>();
        String[] isoCodes = Locale.getISOCountries();
        for (String code : isoCodes) {
            Locale loc = new Locale("", code);
            countryList.add(code + " - " + loc.getDisplayCountry(Locale.ENGLISH));
        }
        Collections.sort(countryList);

        // Налаштування адаптера для Spinner
        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, countryList);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerCountry.setAdapter(spinnerAdapter);

        // Вибір збереженої країни або країни за замовчуванням
        String savedCountry = prefs.getString(KEY_STEAM_COUNTRY, Locale.getDefault().getCountry());
        for (int i = 0; i < countryList.size(); i++) {
            if (countryList.get(i).startsWith(savedCountry.toUpperCase())) {
                spinnerCountry.setSelection(i);
                break;
            }
        }

        btnFetchPreview.setOnClickListener(v -> {
            String steamId = etSteamId.getText().toString().trim();
            if (steamId.length() != 17) {
                etSteamId.setError("Valid 17-digit SteamID64 required");
                return;
            }

            // Отримуємо вибрану країну зі спінера (перші 2 літери)
            String selectedCountryString = spinnerCountry.getSelectedItem().toString();
            String countryCode = selectedCountryString.substring(0, 2).toLowerCase();

            // Зберігаємо SteamID та код країни в пам'ять
            getSharedPreferences(PREF_NAME, MODE_PRIVATE)
                    .edit()
                    .putString(KEY_STEAM_ID, steamId)
                    .putString(KEY_STEAM_COUNTRY, countryCode)
                    .apply();

            // The import also reads the data of the games from IGDB.
            if (!Config.hasSteamKey(this) || !Config.hasIgdbKeys(this)) {
                ApiKeysActivity.ask(this, R.string.keys_missing_steam, false);
                return;
            }
            fetchSteamLibraryPreview(steamId);
        });

        btnSelectAll.setOnClickListener(v -> {
            isAllSelected = !isAllSelected;
            selectedGamesToSync.clear();
            if (isAllSelected) {
                selectedGamesToSync.addAll(shownSteamGames);
            }
            if (adapter != null) adapter.notifyDataSetChanged();
        });

        if (svSteamGames != null) {
            svSteamGames.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                @Override public boolean onQueryTextSubmit(String query) {
                    if (adapter != null) adapter.filter(query);
                    return true;
                }
                @Override public boolean onQueryTextChange(String newText) {
                    if (adapter != null) adapter.filter(newText);
                    return true;
                }
            });
        }

        btnStartSync.setOnClickListener(v -> {
            if (selectedGamesToSync.isEmpty()) {
                Toast.makeText(this, "Select at least 1 game", Toast.LENGTH_SHORT).show();
                return;
            }

            String gamesJson = new Gson().toJson(selectedGamesToSync);

            Intent serviceIntent = new Intent(this, SteamSyncService.class);
            serviceIntent.putExtra("GAMES_JSON", gamesJson);

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }

            Toast.makeText(this, "Sync started in background! You can close the app.", Toast.LENGTH_LONG).show();
            finish();
        });
    }

    private static boolean isNeverPlayed(SteamResponse.SteamGame game) {
        return game.playtime_forever == 0;
    }

    private void showLibrary(List<SteamResponse.SteamGame> games) {
        fetchedSteamGames = games;
        int neverPlayed = 0;
        for (SteamResponse.SteamGame game : games) if (isNeverPlayed(game)) neverPlayed++;
        cbNeverPlayed.setText(getString(R.string.steam_never_played, neverPlayed));

        updateShownGames();
        isAllSelected = true;
        selectedGamesToSync.clear();
        selectedGamesToSync.addAll(shownSteamGames);

        llInputContainer.setVisibility(View.GONE);
        llPreviewContainer.setVisibility(View.VISIBLE);
    }

    private void updateShownGames() {
        shownSteamGames.clear();
        for (SteamResponse.SteamGame game : fetchedSteamGames) {
            if (cbNeverPlayed.isChecked() || !isNeverPlayed(game)) shownSteamGames.add(game);
        }
        tvPreviewGames.setText(getString(R.string.steam_games_shown, shownSteamGames.size(), fetchedSteamGames.size()));
        adapter = new SteamPreviewAdapter(shownSteamGames, selectedGamesToSync);
        adapter.filter(svSteamGames.getQuery().toString());
        rvSteamGames.setAdapter(adapter);
    }

    private void fetchSteamLibraryPreview(String steamId) {
        btnFetchPreview.setEnabled(false);
        btnFetchPreview.setText("Fetching...");

        steamApi.getOwnedGames(Config.getSteamApiKey(this), steamId, true, "json").enqueue(new Callback<SteamResponse>() {
            @Override
            public void onResponse(Call<SteamResponse> call, Response<SteamResponse> response) {
                btnFetchPreview.setEnabled(true);
                btnFetchPreview.setText("FETCH LIBRARY");

                if (response.isSuccessful() && response.body() != null && response.body().response.games != null) {
                    List<SteamResponse.SteamGame> games = response.body().response.games;

                    if (games.isEmpty()) {
                        Toast.makeText(SteamSyncActivity.this, "Profile is private or empty.", Toast.LENGTH_LONG).show();
                        return;
                    }

                    showLibrary(games);
                } else if (response.code() == 401 || response.code() == 403) {
                    Toast.makeText(SteamSyncActivity.this, R.string.keys_refused_steam, Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(SteamSyncActivity.this, "Error fetching data.", Toast.LENGTH_LONG).show();
                }
            }

            @Override public void onFailure(Call<SteamResponse> call, Throwable t) {
                btnFetchPreview.setEnabled(true);
                btnFetchPreview.setText("FETCH LIBRARY");
                Toast.makeText(SteamSyncActivity.this, "Network Error", Toast.LENGTH_SHORT).show();
            }
        });
    }
}