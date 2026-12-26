package com.your_game_library;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.viewpager2.widget.ViewPager2;

import com.bumptech.glide.Glide;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.gson.JsonObject;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.converter.scalars.ScalarsConverterFactory;

public class GameDetailsActivity extends AppCompatActivity {

    // UI Елементи
    private ImageView mainImage;
    private TextView title, released, rating, description, category, detailsHltb;
    private TextView detailsAggregatedRating, detailsStoryline, detailsGameCategory, collectionHeader;
    private View storylineHeader, collectionScroll, hltbDivider;
    private ChipGroup platformsChipGroup, languagesChipGroup, similarGamesChipGroup, collectionChipGroup;
    private ChipGroup genresChipGroup, tagsChipGroup;
    private ViewPager2 screenshotsViewPager;
    private Button btnPlanned, btnPlaying, btnCompleted, btnStopped, btnOpenIgdb, btnOpenSteam;

    // Price UI
    private LinearLayout steamPriceContainer;
    private TextView tvSteamDiscount, tvSteamOriginalPrice, tvSteamFinalPrice;


    private Game game;
    private int gameId = -1;
    private String gameNameFromIntent;
    private GameDatabaseHelper db;
    private IgdbApiService igdbApi;
    private boolean isTagsExpanded = false;
    private boolean isSimilarExpanded = false;
    private boolean isSeriesExpanded = false;
    private boolean isPlatformsExpanded = false;
    private boolean isLanguagesExpanded = false;
    private boolean isStorylineExpanded = false;
    private boolean isSummaryLineExpanded = false;

    private final int CHIPS_LIMIT = 5;
    private String mainImageUrl = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        db = GameDatabaseHelper.getInstance(this);

        gameId = getIntent().getIntExtra("game_id", -1);
        gameNameFromIntent = getIntent().getStringExtra("game_name");

        if (gameId == -1 && (gameNameFromIntent == null || gameNameFromIntent.isEmpty())) {
            Toast.makeText(this, "Game data missing", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        Game existingGame = null;
        if (gameId != -1) {
            existingGame = db.getGameByIdObject(gameId);
        }

        if (existingGame == null && gameNameFromIntent != null) {
            if (db.isGameExists(gameNameFromIntent)) {
                List<Game> allGames = db.getAllGames();
                for(Game g : allGames) {
                    if(g.getName().equalsIgnoreCase(gameNameFromIntent)) {
                        existingGame = g;
                        break;
                    }
                }
            }
        }

        if (existingGame != null) {
            Intent intent = new Intent(this, MyGameDetailsActivity.class);
            intent.putExtra("gameId", existingGame.getId());
            startActivity(intent);
            finish();
            return;
        }

        setContentView(R.layout.activity_game_details);
        initViews();
        initRetrofit();
        setupButtons();
        loadGameDetails();
    }

    private void initViews() {
        mainImage = findViewById(R.id.detailsImage);
        title = findViewById(R.id.detailsTitle);
        released = findViewById(R.id.detailsReleased);
        rating = findViewById(R.id.detailsRating);
        description = findViewById(R.id.detailsDescription);
        category = findViewById(R.id.detailsCategory);

        genresChipGroup = findViewById(R.id.genresChipGroup);
        tagsChipGroup = findViewById(R.id.tagsChipGroup);
        platformsChipGroup = findViewById(R.id.platformsChipGroup);
        languagesChipGroup = findViewById(R.id.languagesChipGroup);

        screenshotsViewPager = findViewById(R.id.screenshotsViewPager);

        btnPlanned = findViewById(R.id.btnAddPlanned);
        btnPlaying = findViewById(R.id.btnAddPlaying);
        btnCompleted = findViewById(R.id.btnAddCompleted);
        btnStopped = findViewById(R.id.btnAddStopped);
        btnOpenIgdb = findViewById(R.id.btnOpenIgdb);
        detailsAggregatedRating = findViewById(R.id.detailsAggregatedRating);
        detailsStoryline = findViewById(R.id.detailsStoryline);
        storylineHeader = findViewById(R.id.storylineHeader);
        detailsGameCategory = findViewById(R.id.detailsGameCategory);

        // Price UI Views
        steamPriceContainer = findViewById(R.id.steamPriceContainer);
        tvSteamDiscount = findViewById(R.id.tvSteamDiscount);
        tvSteamOriginalPrice = findViewById(R.id.tvSteamOriginalPrice);
        tvSteamFinalPrice = findViewById(R.id.tvSteamFinalPrice);
    }

    private void initRetrofit() {
        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl("https://api.igdb.com/")
                .addConverterFactory(ScalarsConverterFactory.create())
                .addConverterFactory(GsonConverterFactory.create())
                .build();
        igdbApi = retrofit.create(IgdbApiService.class);
    }

    private void setupButtons() {
        btnPlanned.setOnClickListener(v -> showPlannedBottomSheet());
        btnPlaying.setOnClickListener(v -> showPlayingBottomSheet());
        btnCompleted.setOnClickListener(v -> showCompletedBottomSheet());
        btnStopped.setOnClickListener(v -> StoppedSheet.show(this, null, (outcome, date, reason, hours) -> {
            if (game == null) return;
            game.markStopped(outcome, date, reason, hours);
            saveGameToCategory(Game.CATEGORY_STOPPED, null, null, null, null, null,
                    null, null, null, null, hours, null);
        }, null));

        btnOpenIgdb.setOnClickListener(v -> {
            if (game != null) {
                String url = "";
                String savedUrl = game.getIgdbUrl();
                String slug = game.getRawgSlug();

                if (savedUrl != null && savedUrl.startsWith("http")) {
                    url = savedUrl;
                } else if (slug != null && !slug.isEmpty()) {
                    url = "https://www.igdb.com/games/" + slug;
                } else {
                    String cleanQuery = game.getName().replaceAll("[^a-zA-Z0-9 ]", " ");
                    url = "https://www.igdb.com/search?q=" + Uri.encode(cleanQuery);
                }

                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                    startActivity(intent);
                } catch (Exception e) {
                    Toast.makeText(this, "Неможливо відкрити посилання", Toast.LENGTH_SHORT).show();
                    Log.e("BROWSER_ERROR", "Error opening browser: " + e.getMessage());
                }
            }
        });

        if (btnOpenSteam != null) {
            btnOpenSteam.setOnClickListener(v -> {
                if (game != null && game.getSteamUrl() != null && !game.getSteamUrl().isEmpty()) {
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(game.getSteamUrl()));
                    startActivity(intent);
                }
            });
        }

        getWindow().setStatusBarColor(Color.parseColor("#121212"));
        getWindow().getDecorView().setSystemUiVisibility(0);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowTitleEnabled(false);
        }

        toolbar.setNavigationOnClickListener(v -> finish());

        AppBarLayout appBarLayout = findViewById(R.id.appBarLayout);
        appBarLayout.addOnOffsetChangedListener((appBarLayout1, verticalOffset) -> {
            if (Math.abs(verticalOffset) - appBarLayout1.getTotalScrollRange() == 0) {
                getSupportActionBar().setDisplayShowTitleEnabled(true);
                toolbar.setTitle(game.getName());
            } else {
                getSupportActionBar().setDisplayShowTitleEnabled(false);
            }
        });
    }

    private void loadGameDetails() {
        Game cachedGame = GameCache.getInstance().getGame(gameId);

        if (cachedGame != null) {
            Log.d("CACHE_DEBUG", "Завантажено гру з кешу: " + cachedGame.getName());
            this.game = cachedGame;

            displayGame(game);
            setupStoreButtons(game.getSteamUrl(), game.getPsUrl(), game.getXboxUrl(), game.getNintendoUrl());

            Integer catId = 0;
            if (game.getGameCategory() != null && game.getGameCategory().contains("DLC")) catId = 1;
            updateCategoryBadge(catId, game.getName());

        } else {
            Log.d("CACHE_DEBUG", "Гри немає в кеші. Завантажуємо з IGDB...");
            fetchIgdbTokenAndData();
        }
    }

    private void fetchIgdbTokenAndData() {
        if (!Config.hasIgdbKeys(this)) {
            ApiKeysActivity.ask(this, R.string.keys_missing_igdb, true);
            return;
        }
        igdbApi.getToken(clientId(), Config.getIgdbClientSecret(getApplicationContext()), "client_credentials")
                .enqueue(new Callback<TokenResponse>() {
                    @Override
                    public void onResponse(Call<TokenResponse> call, Response<TokenResponse> response) {
                        if (isFinishing() || isDestroyed()) return;
                        if (response.isSuccessful() && response.body() != null) {
                            String token = "Bearer " + response.body().access_token;
                            fetchGameFromIgdb(token);
                        } else {
                            showToast("Auth failed: " + response.code());
                        }
                    }

                    @Override
                    public void onFailure(Call<TokenResponse> call, Throwable t) {
                        if (isFinishing() || isDestroyed()) return;
                        showToast("Network error during auth");
                    }
                });
    }

    private void fetchGameFromIgdb(String token) {
        String fields = IgdbMapper.DETAIL_FIELDS;

        if (gameId != -1) {
            String query = fields + "where id = " + gameId + ";";
            executeDeepFetch(token, query);
        } else {
            String cleanName = gameNameFromIntent.replace("\"", "");
            String searchIdQuery = "fields id; search \"" + cleanName + "\"; limit 1;";

            igdbApi.getGames(clientId(), token, searchIdQuery).enqueue(new Callback<List<IgdbGame>>() {
                @Override
                public void onResponse(Call<List<IgdbGame>> call, Response<List<IgdbGame>> response) {
                    if (response.isSuccessful() && response.body() != null && !response.body().isEmpty()) {
                        int realId = response.body().get(0).id;
                        executeDeepFetch(token, fields + "where id = " + realId + ";");
                    } else {
                        Log.e("IGDB_STEP", "ID не знайдено через пошук.");
                    }
                }
                @Override
                public void onFailure(Call<List<IgdbGame>> call, Throwable t) {
                    Log.e("IGDB_STEP", "Помилка мережі при пошуку ID.");
                }
            });
        }
    }

    private void fetchSeriesData(String token, int gameId) {
        String query = "fields name, games.name, games.id; where games = (" + gameId + ");";

        igdbApi.getCollections(clientId(), token, query).enqueue(new Callback<List<IgdbGame.IgdbSeries>>() {
            @Override
            public void onResponse(Call<List<IgdbGame.IgdbSeries>> call, Response<List<IgdbGame.IgdbSeries>> response) {
                if (response.isSuccessful() && response.body() != null && !response.body().isEmpty()) {
                    IgdbGame.IgdbSeries foundSeries = response.body().get(0);

                    List<String> sGames = new ArrayList<>();
                    if (foundSeries.games != null) {
                        for (IgdbGame.GameInCollection gc : foundSeries.games) {
                            if (gc.id != gameId) {
                                sGames.add(gc.name + "|" + gc.id);
                            }
                        }
                    }

                    game.setCollection(foundSeries.name);
                    game.setSeriesGames(sGames);

                    if (game.getCategory() != null && !game.getCategory().isEmpty()) {
                        new Thread(() -> db.updateGame(game)).start();
                    }

                    runOnUiThread(() -> {
                        View btnSeries = findViewById(R.id.btnSeries);
                        TextView tvSeriesTitle = findViewById(R.id.tvSeriesTitle);

                        if (btnSeries != null) {
                            btnSeries.setVisibility(View.VISIBLE);
                            if (tvSeriesTitle != null) {
                                tvSeriesTitle.setText(foundSeries.name + " Series");
                            }

                            btnSeries.setOnClickListener(v -> {
                                Intent intent = new Intent(GameDetailsActivity.this, SeriesActivity.class);
                                intent.putExtra("GAME_ID", gameId);
                                intent.putExtra("GAME_NAME", game.getName());
                                startActivity(intent);
                            });
                        }
                    });
                }
            }

            @Override
            public void onFailure(Call<List<IgdbGame.IgdbSeries>> call, Throwable t) {
                Log.e("IGDB_SERIES", "Error: " + t.getMessage());
            }
        });
    }

    private void executeDeepFetch(String token, String query) {
        igdbApi.getGames(clientId(), token, query).enqueue(new Callback<List<IgdbGame>>() {
            @Override
            public void onResponse(Call<List<IgdbGame>> call, Response<List<IgdbGame>> response) {
                if (response.isSuccessful() && response.body() != null && !response.body().isEmpty()) {
                    mapIgdbToGame(response.body().get(0), token);
                }
            }
            @Override
            public void onFailure(Call<List<IgdbGame>> call, Throwable t) {
                Log.e("IGDB_ERROR", "Deep fetch failed: " + t.getMessage());
            }
        });
    }

    private void fetchTimeToBeatData(String token, int igdbId) {
        String query = "fields hastily, normally, completely; where game_id = " + igdbId + ";";

        igdbApi.getTimeToBeat(clientId(), token, query).enqueue(new Callback<List<IgdbTimeToBeat>>() {
            @Override
            public void onResponse(Call<List<IgdbTimeToBeat>> call, Response<List<IgdbTimeToBeat>> response) {
                if (response.isSuccessful() && response.body() != null && !response.body().isEmpty()) {
                    IgdbTimeToBeat ttb = response.body().get(0);

                    String hltbResult = IgdbMapper.toHltb(ttb);
                    String[] times = hltbResult.split("\\|");
                    if (game != null) game.setHltb(hltbResult);

                    runOnUiThread(() -> {
                        View container = findViewById(R.id.hltbContainer);
                        TextView tvMain = findViewById(R.id.tvHltbMain);
                        TextView tvExtras = findViewById(R.id.tvHltbExtras);
                        TextView tvComplete = findViewById(R.id.tvHltbComplete);

                        if (container != null) {
                            container.setVisibility(View.VISIBLE);
                            if (tvMain != null) tvMain.setText(times[0]);
                            if (tvExtras != null) tvExtras.setText(times[1]);
                            if (tvComplete != null) tvComplete.setText(times[2]);
                        }
                    });
                }
            }

            @Override
            public void onFailure(Call<List<IgdbTimeToBeat>> call, Throwable t) {
                Log.e("IGDB_TTB", "Error: " + t.getMessage());
            }
        });
    }

    private void mapIgdbToGame(IgdbGame igdb, String token) {
        Game existingGame = db.getGameByIdObject(igdb.id);

        game = IgdbMapper.toGame(igdb);
        mainImageUrl = game.getImageUrl();

        if (existingGame != null) {
            game.setCategory(existingGame.getCategory());
            if (existingGame.getImagePath() != null) game.setImagePath(existingGame.getImagePath());
            if (existingGame.getDescription() != null && !existingGame.getDescription().isEmpty()) {
                game.setDescription(existingGame.getDescription());
            }
            if (existingGame.getName() != null && !existingGame.getName().isEmpty()) {
                game.setName(existingGame.getName());
            }
            if (existingGame.getStoryline() != null && !existingGame.getStoryline().isEmpty()) {
                game.setStoryline(existingGame.getStoryline());
            }
            if (existingGame.getRating() != null && existingGame.getRating() > 0) {
                game.setRating(existingGame.getRating());
            }
        }

        runOnUiThread(() -> {
            displayGame(game);
            setupStoreButtons(game.getSteamUrl(), game.getPsUrl(), game.getXboxUrl(), game.getNintendoUrl());
            updateCategoryBadge(igdb.category, igdb.name);
        });

        View btnSeries = findViewById(R.id.btnSeries);
        if (btnSeries != null) btnSeries.setVisibility(View.GONE);

        fetchTimeToBeatData(token, igdb.id);
        fetchSeriesData(token, igdb.id);
        GameCache.getInstance().putGame(igdb.id, game);
    }

    private void setupStoreButtons(String steam, String ps, String xbox, String nintendo) {
        View btnSteam = findViewById(R.id.btnOpenSteam);
        View btnPs = findViewById(R.id.btnPlayStation);
        View btnXbox = findViewById(R.id.btnXbox);
        View btnNintendo = findViewById(R.id.btnNintendo);

        handleUrlButton(btnSteam, steam);
        handleUrlButton(btnPs, ps);
        handleUrlButton(btnXbox, xbox);
        handleUrlButton(btnNintendo, nintendo);
    }

    private void handleUrlButton(View button, String url) {
        if (url != null && !url.isEmpty()) {
            button.setVisibility(View.VISIBLE);
            button.setOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                startActivity(intent);
            });
        } else {
            button.setVisibility(View.GONE);
        }
    }

    private void updateCategoryBadge(Integer categoryId, String gameName) {
        if (detailsGameCategory == null) return;

        String name = IgdbMapper.getCategoryName(categoryId, gameName);

        if (name == null || name.isEmpty()) {
            detailsGameCategory.setVisibility(View.GONE);
        } else {
            detailsGameCategory.setText(name);
            detailsGameCategory.setVisibility(View.VISIBLE);

            if (name.contains("Bundle") || name.contains("Edition")) {
                detailsGameCategory.setTextColor(Color.parseColor("#2D5E85"));
            } else {
                detailsGameCategory.setTextColor(Color.parseColor("#FFD700"));
            }
        }
    }

    private void displayGame(Game g) {
        if (g == null) return;

        title.setText(g.getName());
        rating.setText(String.format(Locale.getDefault(), "%.1f", g.getRating()));
        released.setText(g.getReleased());

        String cat = db.getCategoryByGameName(g.getName());
        category.setText(cat != null ? cat : "Not tracked");

        if (detailsGameCategory != null) {
            String type = g.getGameCategory();
            if (type != null && !type.isEmpty()) {
                detailsGameCategory.setText(type);
                detailsGameCategory.setVisibility(View.VISIBLE);

                if (!type.equals("Main Game")) {
                    detailsGameCategory.setTextColor(Color.parseColor("#FFD700"));
                } else {
                    detailsGameCategory.setTextColor(Color.parseColor("#58A870"));
                }
            } else {
                detailsGameCategory.setVisibility(View.GONE);
            }
        }

        TextView criticsRating = findViewById(R.id.detailsAggregatedRating);
        if (g.getAggregatedRating() > 0) {
            criticsRating.setText(String.format(Locale.getDefault(), "%.1f", g.getAggregatedRating()));
        } else {
            criticsRating.setText("N/A");
        }

        // FETCH STEAM PRICE
        if (g.getSteamUrl() != null && !g.getSteamUrl().isEmpty()) {
            String appId = extractSteamAppId(g.getSteamUrl());
            if (appId != null) {
                fetchSteamPrice(appId);
            } else if (steamPriceContainer != null) {
                steamPriceContainer.setVisibility(View.GONE);
            }
        } else if (steamPriceContainer != null) {
            steamPriceContainer.setVisibility(View.GONE);
        }

        addChipsToGroup(genresChipGroup, g.getGenres());
        if (g.getTags() != null && !g.getTags().isEmpty()) {
            addExpandableChips(tagsChipGroup, g.getTags(), 0);
        }

        if (g.getPlatforms() != null && !g.getPlatforms().isEmpty()) {
            addExpandableChips(platformsChipGroup, g.getPlatforms(), 4);
        }

        if (g.getLanguages() != null && !g.getLanguages().isEmpty()) {
            addExpandableChips(languagesChipGroup, g.getLanguages(), 3);
        }

        TextView tvSummaryClickHint = findViewById(R.id.tvSummaryClickHint);
        if (g.getDescription() != null && !g.getDescription().isEmpty()) {
            description.setVisibility(View.VISIBLE);
            description.setText(g.getDescription());

            description.setMaxLines(isSummaryLineExpanded ? Integer.MAX_VALUE : 4);
            description.setEllipsize(android.text.TextUtils.TruncateAt.END);

            description.post(() -> {
                if (description.getLineCount() >= 4) {
                    tvSummaryClickHint.setVisibility(View.VISIBLE);
                    tvSummaryClickHint.setText(isSummaryLineExpanded ? "Show less" : "Read more...");
                } else {
                    tvSummaryClickHint.setVisibility(View.GONE);
                }
            });

            View.OnClickListener toggleStory = v -> {
                isSummaryLineExpanded = !isSummaryLineExpanded;
                description.setMaxLines(isSummaryLineExpanded ? Integer.MAX_VALUE : 4);
                tvSummaryClickHint.setText(isSummaryLineExpanded ? "Show less" : "Read more...");
            };

            description.setOnClickListener(toggleStory);
            tvSummaryClickHint.setOnClickListener(toggleStory);
        } else {
            description.setVisibility(View.GONE);
            tvSummaryClickHint.setVisibility(View.GONE);
        }

        TextView tvStorylineHint = findViewById(R.id.tvStorylineClickHint);
        if (g.getStoryline() != null && !g.getStoryline().isEmpty()) {
            storylineHeader.setVisibility(View.VISIBLE);
            detailsStoryline.setVisibility(View.VISIBLE);
            detailsStoryline.setText(g.getStoryline());

            detailsStoryline.setMaxLines(isStorylineExpanded ? Integer.MAX_VALUE : 4);
            detailsStoryline.setEllipsize(android.text.TextUtils.TruncateAt.END);

            detailsStoryline.post(() -> {
                if (detailsStoryline.getLineCount() >= 4) {
                    tvStorylineHint.setVisibility(View.VISIBLE);
                    tvStorylineHint.setText(isStorylineExpanded ? "Show less" : "Read more...");
                } else {
                    tvStorylineHint.setVisibility(View.GONE);
                }
            });

            View.OnClickListener toggleStory = v -> {
                isStorylineExpanded = !isStorylineExpanded;
                detailsStoryline.setMaxLines(isStorylineExpanded ? Integer.MAX_VALUE : 4);
                tvStorylineHint.setText(isStorylineExpanded ? "Show less" : "Read more...");
            };

            detailsStoryline.setOnClickListener(toggleStory);
            tvStorylineHint.setOnClickListener(toggleStory);
        } else {
            storylineHeader.setVisibility(View.GONE);
            detailsStoryline.setVisibility(View.GONE);
            tvStorylineHint.setVisibility(View.GONE);
        }

        View btnSimilarGames = findViewById(R.id.btnSimilarGames);

        if (btnSimilarGames != null) {
            if (g.getSimilarGames() != null && !g.getSimilarGames().isEmpty()) {
                btnSimilarGames.setVisibility(View.VISIBLE);
                btnSimilarGames.setOnClickListener(v -> {
                    Intent intent = new Intent(this, SimilarGamesActivity.class);
                    intent.putExtra("GAME_ID", g.getId());
                    intent.putExtra("GAME_NAME", g.getName());
                    startActivity(intent);
                });
            } else {
                btnSimilarGames.setVisibility(View.GONE);
            }
        }

        loadMainImage();

        if (g.getScreenshots() != null && !g.getScreenshots().isEmpty()) {
            ScreenshotsAdapter adapter = new ScreenshotsAdapter(this, g.getScreenshots());
            screenshotsViewPager.setAdapter(adapter);
            screenshotsViewPager.setOffscreenPageLimit(3);
        }

        if (g.getHltb() != null && !g.getHltb().isEmpty()) {
            if (g.getHltb().contains("|")) {
                String[] parts = g.getHltb().split("\\|");
                View container = findViewById(R.id.hltbContainer);
                if (container != null && parts.length == 3) {
                    container.setVisibility(View.VISIBLE);
                    ((TextView) findViewById(R.id.tvHltbMain)).setText(parts[0]);
                    ((TextView) findViewById(R.id.tvHltbExtras)).setText(parts[1]);
                    ((TextView) findViewById(R.id.tvHltbComplete)).setText(parts[2]);
                }
            }
        }
    }

    private String extractSteamAppId(String url) {
        if (url == null || !url.contains("steampowered.com/app/")) return null;
        try {
            String[] parts = url.split("/app/");
            if (parts.length > 1) {
                return parts[1].split("/")[0];
            }
        } catch (Exception e) {
            Log.e("STEAM_PRICE", "Error extracting AppID", e);
        }
        return null;
    }

    private void fetchSteamPrice(String appId) {
        Retrofit steamRetrofit = new Retrofit.Builder()
                .baseUrl("https://store.steampowered.com/")
                .addConverterFactory(GsonConverterFactory.create())
                .build();

        SteamStoreApiService api = steamRetrofit.create(SteamStoreApiService.class);

        android.content.SharedPreferences prefs = getSharedPreferences("app_settings", MODE_PRIVATE);
        String countryCode = prefs.getString("steam_country_code", java.util.Locale.getDefault().getCountry()).toLowerCase();
        if (countryCode.isEmpty()) countryCode = "us";

        api.getGamePrice(appId, countryCode).enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        JsonObject root = response.body();
                        JsonObject gameDataNode = root.getAsJsonObject(appId);

                        if (gameDataNode != null && gameDataNode.get("success").getAsBoolean()) {
                            JsonObject data = gameDataNode.getAsJsonObject("data");

                            if (data.has("price_overview")) {
                                JsonObject price = data.getAsJsonObject("price_overview");
                                int discount = price.get("discount_percent").getAsInt();
                                String initialPrice = price.get("initial_formatted").getAsString();
                                String finalPrice = price.get("final_formatted").getAsString();

                                runOnUiThread(() -> {
                                    if (steamPriceContainer != null) {
                                        steamPriceContainer.setVisibility(View.VISIBLE);
                                        if (discount > 0) {
                                            tvSteamDiscount.setVisibility(View.VISIBLE);
                                            tvSteamOriginalPrice.setVisibility(View.VISIBLE);

                                            tvSteamDiscount.setText("-" + discount + "%");
                                            tvSteamOriginalPrice.setText(initialPrice);
                                            tvSteamFinalPrice.setText(finalPrice);

                                            tvSteamOriginalPrice.setPaintFlags(tvSteamOriginalPrice.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
                                        } else {
                                            tvSteamDiscount.setVisibility(View.GONE);
                                            tvSteamOriginalPrice.setVisibility(View.GONE);
                                            tvSteamFinalPrice.setText(finalPrice);
                                        }
                                    }
                                });
                            } else if (data.has("is_free") && data.get("is_free").getAsBoolean()) {
                                runOnUiThread(() -> {
                                    if (steamPriceContainer != null) {
                                        steamPriceContainer.setVisibility(View.VISIBLE);
                                        tvSteamDiscount.setVisibility(View.GONE);
                                        tvSteamOriginalPrice.setVisibility(View.GONE);
                                        tvSteamFinalPrice.setText("Free to Play");
                                        tvSteamFinalPrice.setTextColor(Color.parseColor("#58A870"));
                                    }
                                });
                            }
                        }
                    } catch (Exception e) {
                        Log.e("STEAM_PRICE", "JSON Parsing error", e);
                    }
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                Log.e("STEAM_PRICE", "Network error fetching price", t);
            }
        });
    }

    private void showCollectionSelector() {
        List<GameCollection> allCollections = db.getAllCollections();
        if (allCollections.isEmpty()) {
            Toast.makeText(this, "Create a collection in the Menu first!", Toast.LENGTH_SHORT).show();
            return;
        }

        List<Integer> currentIds = db.getCollectionIdsForGame(game.getId());

        String[] names = new String[allCollections.size()];
        boolean[] checked = new boolean[allCollections.size()];

        for (int i = 0; i < allCollections.size(); i++) {
            names[i] = allCollections.get(i).getName();
            if (currentIds.contains(allCollections.get(i).getId())) {
                checked[i] = true;
            }
        }
        int Color = android.graphics.Color.parseColor("#58A870");

        AlertDialog dialog = new AlertDialog.Builder(this, R.style.MyDialogTheme)
                .setTitle("Add to Collections")
                .setMultiChoiceItems(names, checked, (d, which, isChecked) -> {
                    int colId = allCollections.get(which).getId();
                    if (isChecked) {
                        db.addGameToCollection(colId, game.getId());
                    } else {
                        db.removeGameFromCollection(colId, game.getId());
                    }
                })
                .setPositiveButton("Done", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.show();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color);
    }

    private void loadMainImage() {
        if (isFinishing() || isDestroyed()) return;

        String localPath = game.getImagePath();
        String remoteUrl = game.getImageUrl();

        if (localPath != null && !localPath.startsWith("http")) {
            File file = new File(localPath);
            if (file.exists()) {
                Glide.with(this).load(file).centerCrop().into(mainImage);
                return;
            }
        }

        String urlToLoad = (remoteUrl != null && !remoteUrl.isEmpty()) ? remoteUrl : localPath;

        if (urlToLoad != null && urlToLoad.startsWith("http")) {
            String highRes = urlToLoad.replaceAll("t_\\w+", "t_1080p");
            Glide.with(this)
                    .load(highRes)
                    .placeholder(R.drawable.placeholder)
                    .centerCrop()
                    .into(mainImage);

            if (this instanceof GameDetailsActivity) {
                downloadImageToInternalStorage(highRes);
            }
        } else {
            mainImage.setImageResource(R.drawable.placeholder);
        }
    }

    private void downloadImageToInternalStorage(String imageUrl) {
        new Thread(() -> {
            String localPath = downloadAndCompressImageWithBackoff(imageUrl);

            if (localPath != null && game != null) {
                game.setImagePath(localPath);
                db.updateGame(game);
            }
        }).start();
    }

    private void addChipsToGroup(ChipGroup group, List<String> items) {
        if (group == null) return;
        group.removeAllViews();
        if (items == null || items.isEmpty()) return;

        for (String item : items) {
            Chip chip = new Chip(this);
            chip.setText(item);
            chip.setChipBackgroundColorResource(android.R.color.transparent);
            chip.setChipStrokeColor(ColorStateList.valueOf(Color.parseColor("#58A870")));
            chip.setChipStrokeWidth(2f);
            chip.setEnsureMinTouchTargetSize(false);
            chip.setChipMinHeight(0f);
            chip.setTextColor(Color.WHITE);
            group.addView(chip);
        }
    }

    private void addExpandableChips(ChipGroup group, List<String> items, int type) {
        if (group == null) return;
        if (items == null || items.isEmpty()) {
            group.setVisibility(View.GONE);
            return;
        }
        group.setVisibility(View.VISIBLE);
        group.removeAllViews();

        boolean isExpanded;
        if (type == 0) isExpanded = isTagsExpanded;
        else if (type == 1) isExpanded = isSimilarExpanded;
        else if (type == 2) isExpanded = isSeriesExpanded;
        else if (type == 3) isExpanded = isLanguagesExpanded;
        else isExpanded = isPlatformsExpanded;

        int displayCount = (isExpanded || items.size() <= CHIPS_LIMIT + 1) ? items.size() : CHIPS_LIMIT;

        for (int i = 0; i < displayCount; i++) {
            String rawItem = items.get(i);
            Chip chip = new Chip(this);
            chip.setEnsureMinTouchTargetSize(false);
            chip.setTextColor(Color.WHITE);
            chip.setChipBackgroundColorResource(android.R.color.transparent);

            if (type == 1 || type == 2) {
                String[] parts = rawItem.split("\\|");
                if (parts.length < 2) continue;
                chip.setText(parts[0]);
                chip.setChipIconResource(android.R.drawable.ic_menu_send);
                chip.setChipIconTint(ColorStateList.valueOf(Color.parseColor("#58A870")));
                chip.setChipStrokeColor(ColorStateList.valueOf(Color.parseColor("#58A870")));
                chip.setChipStrokeWidth(4f);
                chip.setOnClickListener(v -> {
                    Intent intent = new Intent(this, GameDetailsActivity.class);
                    intent.putExtra("game_id", Integer.parseInt(parts[1]));
                    intent.putExtra("game_name", parts[0]);
                    startActivity(intent);
                });
            } else if (type == 0) {
                chip.setText(rawItem);
                chip.setChipStrokeColor(ColorStateList.valueOf(Color.parseColor("#444444")));
                chip.setChipStrokeWidth(1f);
                chip.setTextColor(Color.LTGRAY);
            } else {
                chip.setText(rawItem);
                chip.setChipStrokeColor(ColorStateList.valueOf(Color.parseColor("#58A870")));
                chip.setChipStrokeWidth(2f);
            }
            group.addView(chip);
        }

        if (items.size() > CHIPS_LIMIT + 1) {
            Chip toggleChip = new Chip(this);
            toggleChip.setText(isExpanded ? "Show less" : "+ " + (items.size() - CHIPS_LIMIT) + " more");
            toggleChip.setTextColor(Color.parseColor("#58A870"));
            toggleChip.setChipStrokeColor(ColorStateList.valueOf(Color.parseColor("#58A870")));
            toggleChip.setChipStrokeWidth(2f);
            toggleChip.setChipBackgroundColorResource(android.R.color.transparent);
            toggleChip.setEnsureMinTouchTargetSize(false);

            toggleChip.setOnClickListener(v -> {
                if (type == 0) isTagsExpanded = !isTagsExpanded;
                else if (type == 1) isSimilarExpanded = !isSimilarExpanded;
                else if (type == 2) isSeriesExpanded = !isSeriesExpanded;
                else if (type == 3) isLanguagesExpanded = !isLanguagesExpanded;
                else if (type == 4) isPlatformsExpanded = !isPlatformsExpanded;
                addExpandableChips(group, items, type);
            });
            group.addView(toggleChip);
        }
    }

    private void showCompletedBottomSheet() {
        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(this, R.style.BottomSheetDialogTheme);
        View view = getLayoutInflater().inflate(R.layout.layout_completed_sheet, null);

        LinearLayout llRatingContainer = view.findViewById(R.id.llRatingContainer);
        com.google.android.material.textfield.TextInputEditText etTime = view.findViewById(R.id.etTimeSpent);
        com.google.android.material.textfield.TextInputEditText etPlays = view.findViewById(R.id.etPlayCount);
        com.google.android.material.textfield.TextInputEditText etStart = view.findViewById(R.id.etStartDate);
        com.google.android.material.textfield.TextInputEditText etEnd = view.findViewById(R.id.etEndDate);
        com.google.android.material.textfield.TextInputEditText etReview = view.findViewById(R.id.etReview);
        Spinner spinnerType = view.findViewById(R.id.spinnerCompletionType);
        Button btnSave = view.findViewById(R.id.btnSaveCompletedStats);

        etStart.setFocusable(false);
        etStart.setFocusableInTouchMode(false);
        etEnd.setFocusable(false);
        etEnd.setFocusableInTouchMode(false);

        String[] types = {"Main Story", "Main + Extras", "100% Completion"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, types);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerType.setAdapter(adapter);

        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
        String today = sdf.format(new Date());
        etEnd.setText(today);

        etStart.setOnClickListener(v -> {
            final java.util.Calendar c = java.util.Calendar.getInstance();
            try {
                String currentStart = etStart.getText().toString();
                if (!currentStart.isEmpty()) c.setTime(sdf.parse(currentStart));
            } catch (Exception ignored) {}
            new android.app.DatePickerDialog(GameDetailsActivity.this, R.style.MyDialogTheme,
                    (view1, y, m, d) -> etStart.setText(String.format(Locale.getDefault(), "%02d.%02d.%04d", d, m + 1, y)),
                    c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH)).show();
        });

        etEnd.setOnClickListener(v -> {
            final java.util.Calendar c = java.util.Calendar.getInstance();
            try {
                String currentEnd = etEnd.getText().toString();
                if (!currentEnd.isEmpty()) c.setTime(sdf.parse(currentEnd));
            } catch (Exception ignored) {}
            new android.app.DatePickerDialog(GameDetailsActivity.this, R.style.MyDialogTheme,
                    (view1, y, m, d) -> etEnd.setText(String.format(Locale.getDefault(), "%02d.%02d.%04d", d, m + 1, y)),
                    c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH)).show();
        });

        String[] ratingValues = {"None", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10"};
        final float[] selectedRating = {0f};
        List<TextView> ratingViews = new ArrayList<>();
        for (int i = 0; i < ratingValues.length; i++) {
            String val = ratingValues[i];
            TextView tv = new TextView(this);
            int sizePx = (int) (50 * getResources().getDisplayMetrics().density);
            int marginPx = (int) (8 * getResources().getDisplayMetrics().density);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(sizePx, sizePx);
            params.setMargins(0, 0, marginPx, 0);
            tv.setLayoutParams(params);
            tv.setText(val);
            tv.setGravity(android.view.Gravity.CENTER);
            tv.setTextSize(16f);
            tv.setTypeface(null, android.graphics.Typeface.BOLD);
            android.graphics.drawable.GradientDrawable unselectedBg = new android.graphics.drawable.GradientDrawable();
            unselectedBg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            unselectedBg.setColor(Color.parseColor("#262626"));
            android.graphics.drawable.GradientDrawable selectedBg = new android.graphics.drawable.GradientDrawable();
            selectedBg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            selectedBg.setColor(Color.parseColor("#FFC107"));
            if (i == 0) {
                tv.setBackground(selectedBg);
                tv.setTextColor(Color.BLACK);
            } else {
                tv.setBackground(unselectedBg);
                tv.setTextColor(Color.WHITE);
            }
            tv.setOnClickListener(v -> {
                for (TextView otherTv : ratingViews) {
                    otherTv.setBackground(unselectedBg);
                    otherTv.setTextColor(Color.WHITE);
                }
                tv.setBackground(selectedBg);
                tv.setTextColor(Color.BLACK);
                selectedRating[0] = val.equals("None") ? 0f : Float.parseFloat(val);
            });
            ratingViews.add(tv);
            llRatingContainer.addView(tv);
        }

        btnSave.setOnClickListener(v -> {
            String startD = etStart.getText().toString().trim();
            String endD = etEnd.getText().toString().trim();

            if (endD.isEmpty()) endD = today;

            if (!startD.isEmpty() && !endD.isEmpty()) {
                try {
                    Date startDate = sdf.parse(startD);
                    Date endDate = sdf.parse(endD);
                    if (startDate != null && endDate != null && startDate.after(endDate)) {
                        Toast.makeText(this, "Start date cannot be after end date!", Toast.LENGTH_LONG).show();
                        etStart.setError("Invalid date");
                        return;
                    }
                } catch (Exception e) { return; }
            }

            Integer userRatingInt = selectedRating[0] > 0 ? Math.round(selectedRating[0]) : null;

            Float timeInt = null;
            try {
                String tStr = etTime.getText().toString().trim();
                if (!tStr.isEmpty()) timeInt = Float.parseFloat(tStr);
            } catch (Exception ignored) {}

            Integer playsInt = null;
            try {
                String pStr = etPlays.getText().toString().trim();
                if (!pStr.isEmpty()) playsInt = Integer.parseInt(pStr);
            } catch (Exception ignored) {}

            String reviewText = etReview.getText().toString().trim();
            String type = spinnerType.getSelectedItem().toString();

            sheet.dismiss();

            List<String> playtimeLogs = null;

            saveGameToCategory("completed", userRatingInt, startD, endD, null, null,
                    reviewText.isEmpty() ? null : reviewText, null, type, playsInt, timeInt, playtimeLogs);
        });

        sheet.setContentView(view);
        sheet.show();
    }

    private void showPlannedBottomSheet() {
        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(this, R.style.BottomSheetDialogTheme);
        View view = getLayoutInflater().inflate(R.layout.layout_planned_sheet, null);

        LinearLayout llRatingContainer = view.findViewById(R.id.PriorityContainer);
        Button btnSave = view.findViewById(R.id.btnSavePlannedGames);

        String[] ratingValues = {"None", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10"};
        final float[] selectedRating = {0f};
        List<TextView> ratingViews = new ArrayList<>();
        for (int i = 0; i < ratingValues.length; i++) {
            String val = ratingValues[i];
            TextView tv = new TextView(this);
            int sizePx = (int) (50 * getResources().getDisplayMetrics().density);
            int marginPx = (int) (8 * getResources().getDisplayMetrics().density);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(sizePx, sizePx);
            params.setMargins(0, 0, marginPx, 0);
            tv.setLayoutParams(params);
            tv.setText(val);
            tv.setGravity(android.view.Gravity.CENTER);
            tv.setTextSize(16f);
            tv.setTypeface(null, android.graphics.Typeface.BOLD);
            android.graphics.drawable.GradientDrawable unselectedBg = new android.graphics.drawable.GradientDrawable();
            unselectedBg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            unselectedBg.setColor(Color.parseColor("#262626"));
            android.graphics.drawable.GradientDrawable selectedBg = new android.graphics.drawable.GradientDrawable();
            selectedBg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            selectedBg.setColor(Color.parseColor("#2D5E85"));
            if (i == 0) {
                tv.setBackground(selectedBg);
                tv.setTextColor(Color.BLACK);
            } else {
                tv.setBackground(unselectedBg);
                tv.setTextColor(Color.WHITE);
            }
            tv.setOnClickListener(v -> {
                for (TextView otherTv : ratingViews) {
                    otherTv.setBackground(unselectedBg);
                    otherTv.setTextColor(Color.WHITE);
                }
                tv.setBackground(selectedBg);
                tv.setTextColor(Color.BLACK);
                selectedRating[0] = val.equals("None") ? 0f : Float.parseFloat(val);
            });
            ratingViews.add(tv);
            llRatingContainer.addView(tv);
        }

        String today = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date());

        btnSave.setOnClickListener(v -> {
            Integer priorityInt = selectedRating[0] > 0 ? Math.round(selectedRating[0]) : null;

            sheet.dismiss();

            saveGameToCategory("planned", null, null, null, today, null,
                    null, priorityInt, null, null, null, null);
        });

        sheet.setContentView(view);
        sheet.show();
    }

    private void showPlayingBottomSheet() {
        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(this, R.style.BottomSheetDialogTheme);
        View view = getLayoutInflater().inflate(R.layout.layout_playing_sheet, null);

        com.google.android.material.textfield.TextInputEditText etStart = view.findViewById(R.id.etStartDate);
        Button btnSave = view.findViewById(R.id.btnSavePlayingGames);

        etStart.setFocusable(false);
        etStart.setFocusableInTouchMode(false);

        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
        String today = sdf.format(new Date());
        etStart.setText(today);

        etStart.setOnClickListener(v -> {
            final java.util.Calendar c = java.util.Calendar.getInstance();
            try {
                c.setTime(sdf.parse(etStart.getText().toString()));
            } catch (Exception ignored) {}
            new android.app.DatePickerDialog(GameDetailsActivity.this, R.style.MyDialogTheme,
                    (view1, y, m, d) -> etStart.setText(String.format(Locale.getDefault(), "%02d.%02d.%04d", d, m + 1, y)),
                    c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH)).show();
        });

        btnSave.setOnClickListener(v -> {
            String startDate = etStart.getText().toString().trim();
            if (startDate.isEmpty()) startDate = today;

            sheet.dismiss();

            saveGameToCategory("playing", null, null, null, null, startDate,
                    null, null, null, null, null, null);
        });

        sheet.setContentView(view);
        sheet.show();
    }

    private void saveGameToCategory(
            String catName,
            Integer userRating,
            String dateStartCompleted,
            String dateEndCompleted,
            String dateAddedPlanned,
            String dateStartPlaying,
            String review,
            Integer priority,
            String type,
            Integer plays,
            Float time,
            List<String> playtimeLogs
    ) {
        if (game == null) return;

        btnPlanned.setEnabled(false);
        btnPlaying.setEnabled(false);
        btnCompleted.setEnabled(false);
        btnStopped.setEnabled(false);

        String finalDesc = game.getDescription() != null ? game.getDescription() : "";
        final float finalRating = (userRating != null && userRating > 0) ? (float) userRating : game.getRating();

        new Thread(() -> {
            String localImagePath = game.getImagePath();
            if (localImagePath != null && localImagePath.startsWith("http")) {
                localImagePath = downloadAndCompressImageWithBackoff(localImagePath);
            }

            Game finalGame = new Game(
                    game.getId(),
                    game.getName(),
                    catName,
                    finalDesc,
                    finalRating,
                    localImagePath,
                    game.getTags(),
                    game.getGenres(),
                    game.getScreenshots(),
                    game.getReleased(),
                    game.getHltb(),
                    game.getSteamUrl(),
                    game.getLanguages(),
                    game.getSimilarGames(),
                    game.getCollection(),
                    game.getPlatforms(),
                    game.getAggregatedRating(),
                    game.getStoryline(),
                    game.getIgdbUrl(),
                    game.getGameCategory(),
                    game.getXboxUrl(),
                    game.getPsUrl(),
                    game.getNintendoUrl(),
                    game.getSeriesGames(),
                    mainImageUrl,
                    userRating,
                    dateStartCompleted,
                    dateEndCompleted,
                    dateAddedPlanned,
                    dateStartPlaying,
                    review,
                    priority,
                    type,
                    plays,
                    time,
                    playtimeLogs
            );

            finalGame.setRawgSlug(game.getRawgSlug());
            finalGame.setStopOutcome(game.getStopOutcome());
            finalGame.setDateStopped(game.getDateStopped());
            finalGame.setStopReason(game.getStopReason());

            long newDbId = db.addGame(finalGame);
            boolean success = newDbId != -1;

            runOnUiThread(() -> {
                if (success) {
                    Intent intent = new Intent(GameDetailsActivity.this, MyGameDetailsActivity.class);
                    intent.putExtra("gameId", game.getId());
                    intent.addFlags(Intent.FLAG_ACTIVITY_FORWARD_RESULT);
                    startActivity(intent);
                    finish();
                } else {
                    Toast.makeText(this, "Error saving game", Toast.LENGTH_SHORT).show();
                    btnPlanned.setEnabled(true);
                    btnPlaying.setEnabled(true);
                    btnCompleted.setEnabled(true);
                    btnStopped.setEnabled(true);
                }
            });
        }).start();
    }

    private String downloadAndCompressImageWithBackoff(String imageUrl) {
        File dir = new File(getFilesDir(), "game_images");
        if (!dir.exists()) dir.mkdirs();

        int maxAttempts = 3;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                Bitmap bitmap = Glide.with(this).asBitmap().load(imageUrl).submit().get();
                if (bitmap == null) continue;

                File file = new File(dir, "img_" + System.currentTimeMillis() + ".webp");
                try (FileOutputStream out = new FileOutputStream(file)) {
                    bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 70, out);
                }
                return file.getAbsolutePath();
            } catch (Exception e) {
                try { Thread.sleep(500); } catch (InterruptedException ignored) {}
            }
        }
        return null;
    }

    private void showToast(String message) {
        runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_SHORT).show());
    }

    private String clientId() {
        return Config.getIgdbClientId(this);
    }
}
