package net.rolibrt.itp_notifier;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;

import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class SettingsActivity extends AppCompatActivity {

    private EditText editApiUrl, editApiHeader, editApiKey, editSmsText;
    private CompoundButton toggleSms, designSwitch;
    private MaterialButtonToggleGroup themeToggle;
    private View connectionFields, connectionChevron;
    private TextView connectionSummary, languageValue;
    private AppLanguage selectedLanguage;

    private SharedPreferences prefs;

    private static final String STATE_LANGUAGE = "language";

    public static final String PREFS_NAME = "app_settings";
    public static final String KEY_API_URL = "api_url";
    public static final String KEY_API_KEY = "api_key";
    public static final String KEY_API_HEADER = "api_header";
    public static final String KEY_SMS_TEXT = "sms_text";
    public static final String KEY_SMS_SERVICE = "sms_service";
    public static final String VALUE_API_URL = "http://localhost/api";
    public static final String VALUE_API_HEADER = "X-API-KEY"; // must match the web app setting api-header-name
    public static final String VALUE_SMS_TEXT = "Buna ziua, vă aducem la cunoștință că Inspecția Tehnică Periodică (ITP) " +
            "a vehiculului dumneavoastră cu numărul de înmatriculare {TAG} expiră în data de {DATE}. \n\n" +
            "Toate cele bune, \nNumeleFirmei";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        DisplaySettings.applyDesign(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        editApiUrl = findViewById(R.id.editApiUrl);
        editApiHeader = findViewById(R.id.editApiHeader);
        editApiKey = findViewById(R.id.editApiKey);
        editSmsText = findViewById(R.id.editSmsText);
        toggleSms = findViewById(R.id.toggle_sms_service);
        designSwitch = findViewById(R.id.designSwitch);
        themeToggle = findViewById(R.id.themeToggle);
        connectionFields = findViewById(R.id.connectionFields);
        connectionChevron = findViewById(R.id.connectionChevron);
        connectionSummary = findViewById(R.id.connectionSummary);
        languageValue = findViewById(R.id.languageValue);

        Button btnSaveSettings = findViewById(R.id.btnSaveSettings);
        findViewById(R.id.button_back).setOnClickListener(v -> finish());
        findViewById(R.id.connectionRow).setOnClickListener(v ->
                showConnectionFields(connectionFields.getVisibility() != View.VISIBLE));
        findViewById(R.id.languageRow).setOnClickListener(v -> chooseLanguage());
        // The language applies on Save; until then the screen remembers the choice (also on rotation)
        selectedLanguage = savedInstanceState != null
                ? AppLanguage.valueOf(savedInstanceState.getString(STATE_LANGUAGE, AppLanguage.SYSTEM.name()))
                : AppLanguage.current();
        languageValue.setText(selectedLanguage.label());

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        // Load saved settings if any
        String savedApiUrl = prefs.getString(KEY_API_URL, VALUE_API_URL);
        String savedApiHeader = prefs.getString(KEY_API_HEADER, VALUE_API_HEADER);
        String savedApiKey = prefs.getString(KEY_API_KEY, "");
        editApiUrl.setText(savedApiUrl);
        editApiHeader.setText(savedApiHeader);
        editApiKey.setText(savedApiKey);
        editSmsText.setText(prefs.getString(KEY_SMS_TEXT, VALUE_SMS_TEXT));
        toggleSms.setChecked(prefs.getBoolean(KEY_SMS_SERVICE, false));
        themeToggle.check(themeButton(DisplaySettings.theme(this)));
        designSwitch.setChecked(DisplaySettings.newDesign(this));
        connectionSummary.setText(getString(R.string.settings_connection_summary,
                Utils.serverName(savedApiUrl), savedApiHeader));
        // A new install has no API key yet: show the fields at once
        showConnectionFields(savedApiKey.isEmpty());

        btnSaveSettings.setOnClickListener(v -> {
            String apiUrl = editApiUrl.getText().toString().trim();
            String apiHeader = editApiHeader.getText().toString().trim();
            String apiKey = editApiKey.getText().toString().trim();
            String smsText = editSmsText.getText().toString().trim();
            boolean smsService = toggleSms.isChecked();
            DisplaySettings.Theme theme = selectedTheme();

            // Basic validation
            if (apiUrl.isEmpty() || apiHeader.isEmpty() || apiKey.isEmpty() || smsText.isEmpty()) {
                showConnectionFields(true);
                Toast.makeText(this, R.string.fill_all_fields, Toast.LENGTH_SHORT).show();
                return;
            }
            // OkHttp accepts only HTTP token characters in a header name. Any other character
            // makes every request throw, and the app would crash on each start.
            if (!apiHeader.matches("[!#$%&'*+.^_`|~0-9A-Za-z-]+")) {
                showConnectionFields(true);
                Toast.makeText(this, R.string.invalid_header_name, Toast.LENGTH_LONG).show();
                return;
            }

            // Only these keys change; every other key in the file stays as it is
            prefs.edit()
                    .putString(KEY_API_URL, apiUrl)
                    .putString(KEY_API_HEADER, apiHeader)
                    .putString(KEY_API_KEY, apiKey)
                    .putString(KEY_SMS_TEXT, smsText)
                    .putBoolean(KEY_SMS_SERVICE, smsService)
                    .putString(DisplaySettings.KEY_THEME, theme.value())
                    .putBoolean(DisplaySettings.KEY_NEW_DESIGN, designSwitch.isChecked())
                    .apply();
            Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show();
            setResult(RESULT_OK);
            finish();
            // After finish(): AppCompat recreates the open screens in the new colours and language
            AppCompatDelegate.setDefaultNightMode(theme.nightMode());
            if (selectedLanguage != AppLanguage.current()) {
                selectedLanguage.apply();
            }
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_LANGUAGE, selectedLanguage.name());
    }

    private void chooseLanguage() {
        AppLanguage[] languages = AppLanguage.values();
        CharSequence[] labels = new CharSequence[languages.length];
        for (int i = 0; i < languages.length; i++) {
            labels[i] = getString(languages[i].label());
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.settings_language)
                .setSingleChoiceItems(labels, selectedLanguage.ordinal(), (dialog, which) -> {
                    selectedLanguage = languages[which];
                    languageValue.setText(selectedLanguage.label());
                    dialog.dismiss();
                })
                .show();
    }

    private void showConnectionFields(boolean show) {
        connectionFields.setVisibility(show ? View.VISIBLE : View.GONE);
        connectionChevron.setRotation(show ? 90 : 0);
    }

    private static int themeButton(DisplaySettings.Theme theme) {
        switch (theme) {
            case LIGHT:
                return R.id.themeLight;
            case DARK:
                return R.id.themeDark;
            default:
                return R.id.themeSystem;
        }
    }

    private DisplaySettings.Theme selectedTheme() {
        int checked = themeToggle.getCheckedButtonId();
        if (checked == R.id.themeLight) {
            return DisplaySettings.Theme.LIGHT;
        }
        if (checked == R.id.themeDark) {
            return DisplaySettings.Theme.DARK;
        }
        return DisplaySettings.Theme.SYSTEM;
    }
}
