package com.your_game_library;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

/** Where the user types their own IGDB and Steam keys. */
public class ApiKeysActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_api_keys);
        getWindow().setStatusBarColor(Color.parseColor("#121212"));

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        toolbar.setNavigationOnClickListener(v -> finish());

        EditText igdbId = findViewById(R.id.etIgdbClientId);
        EditText igdbSecret = findViewById(R.id.etIgdbClientSecret);
        EditText steamKey = findViewById(R.id.etSteamApiKey);
        if (savedInstanceState == null) {
            igdbId.setText(Config.getIgdbClientId(this));
            igdbSecret.setText(Config.getIgdbClientSecret(this));
            steamKey.setText(Config.getSteamApiKey(this));
        }

        findViewById(R.id.btnSaveKeys).setOnClickListener(v -> {
            Config.save(this, igdbId.getText().toString(), igdbSecret.getText().toString(),
                    steamKey.getText().toString());
            Toast.makeText(this, R.string.keys_saved, Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    /**
     * Tells the user that a key is missing and leads to this screen.
     *
     * @param closeScreen true for screens that have nothing to show without the key
     */
    static void ask(Activity activity, int message, boolean closeScreen) {
        AlertDialog dialog = new AlertDialog.Builder(activity, R.style.MyDialogTheme)
                .setTitle(R.string.keys_missing_title)
                .setMessage(message)
                .setPositiveButton(R.string.keys_open, (d, which) -> {
                    activity.startActivity(new Intent(activity, ApiKeysActivity.class));
                    if (closeScreen) activity.finish();
                })
                .setNegativeButton(R.string.keys_not_now, (d, which) -> {
                    if (closeScreen) activity.finish();
                })
                .setOnCancelListener(d -> {
                    if (closeScreen) activity.finish();
                })
                .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#58A870"));
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.WHITE);
    }
}