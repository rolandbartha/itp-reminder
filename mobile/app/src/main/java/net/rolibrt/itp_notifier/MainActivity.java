package net.rolibrt.itp_notifier;

import android.Manifest;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Button;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class MainActivity extends AppCompatActivity {
    private static final int SMS_PERMISSION_CODE = 1001;

    private final OkHttpClient client = new OkHttpClient();
    private DataEntryAdapter adapter;
    private Button selectAllButton;
    private Button sendAllButton;
    private SwipeRefreshLayout swipeRefreshLayout;
    private ActivityResultLauncher<Intent> settingsLauncher;
    private boolean allSelected = false;

    private final List<DataEntry> dataEntryList = new ArrayList<>();
    private final Queue<DataEntry> entryQueue = new LinkedList<>();
    private JSONArray jsonArray = new JSONArray();
    private boolean sendingSms = false;
    private boolean realRun;        // mode when the send started; a change in Settings applies to the next send
    private boolean openedSmsApp;   // the SMS app was started for the current entry
    private boolean leftForSmsApp;  // this screen was paused after that, so the next resume is the return

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        RecyclerView recyclerView = findViewById(R.id.dataEntryList);
        selectAllButton = findViewById(R.id.selectAllButton);
        sendAllButton = findViewById(R.id.sendAllButton);
        swipeRefreshLayout = findViewById(R.id.swipeRefreshLayout);

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new DataEntryAdapter(dataEntryList);
        recyclerView.setAdapter(adapter);

        swipeRefreshLayout.setOnRefreshListener(() -> {
            fetchData();
            swipeRefreshLayout.setRefreshing(false);
        });
        findViewById(R.id.button_settings).setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, SettingsActivity.class);
            startActivity(intent);
        });
        sendAllButton.setOnClickListener(v -> {
            int selectedCount = (int) dataEntryList.stream().filter(DataEntry::isSelected).count();
            if (selectedCount == 0) {
                runOnUiThread(() ->
                        Toast.makeText(MainActivity.this, R.string.select_at_least_one, Toast.LENGTH_LONG).show()
                );
                return;
            }
            String message = getResources().getQuantityString(R.plurals.send_dialog_message, selectedCount, selectedCount);
            if (!isSmsServiceOn()) {
                message += "\n\n" + getString(R.string.send_dialog_test_mode);
            }
            new AlertDialog.Builder(MainActivity.this)
                    .setTitle(R.string.send_dialog_title)
                    .setMessage(message)
                    .setPositiveButton(R.string.yes, (dialog, which) -> {
                        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
                                != PackageManager.PERMISSION_GRANTED) {
                            ActivityCompat.requestPermissions(this,
                                    new String[]{Manifest.permission.SEND_SMS}, SMS_PERMISSION_CODE);
                        } else {
                            sendSelectedSms();
                        }
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        });
        settingsLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK) {
                        fetchData();
                    }
                }
        );
        findViewById(R.id.button_settings).setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, SettingsActivity.class);
            settingsLauncher.launch(intent);
        });
        selectAllButton.setOnClickListener(v -> {
            if (dataEntryList.isEmpty()) return;
            setSelected(!allSelected, true);
        });
        fetchData();
    }

    private void setSelected(boolean value, boolean notify) {
        allSelected = value;
        for (DataEntry entry : dataEntryList) {
            entry.setSelected(allSelected);
        }
        selectAllButton.setText(allSelected ? R.string.deselect_all : R.string.select_all);
        if (notify) adapter.notifyDataSetChanged();
    }

    private void fetchData() {
        SharedPreferences prefs = getSharedPreferences(SettingsActivity.PREFS_NAME, MODE_PRIVATE);
        String apiUrl = prefs.getString(SettingsActivity.KEY_API_URL, SettingsActivity.VALUE_API_URL);
        String apiKey = prefs.getString(SettingsActivity.KEY_API_KEY, "");
        String apiHeader = prefs.getString(SettingsActivity.KEY_API_HEADER, SettingsActivity.VALUE_API_HEADER);
        Request request;
        try {
            request = new Request.Builder()
                    .url(apiUrl + "/entries")  // Replace with your actual endpoint
                    .addHeader(apiHeader, apiKey)
                    .build();
        } catch (IllegalArgumentException e) {
            // Invalid URL, header name or key in Settings: show it instead of crashing
            Log.e("API_ERROR", "Invalid API settings", e);
            runOnUiThread(() -> Toast.makeText(MainActivity.this,
                    getString(R.string.error_invalid_api_settings, e.getMessage()), Toast.LENGTH_LONG).show());
            return;
        }

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                // Runs on a background thread
                Log.e("API_ERROR", "Exception fetching data", e);
                runOnUiThread(() -> {
                    setSelected(false, true);
                    Toast.makeText(MainActivity.this, getString(R.string.error_fetch_failed, e.getMessage()),
                            Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (!response.isSuccessful()) {
                    runOnUiThread(() -> {
                        setSelected(false, true);
                        Toast.makeText(MainActivity.this, R.string.error_server, Toast.LENGTH_SHORT).show();
                    });
                    return;
                }
                String jsonString = response.body().string();
                try {
                    JSONArray jsonArray = new JSONArray(jsonString);
                    List<DataEntry> fetched = new ArrayList<>(jsonArray.length());

                    for (int i = 0; i < jsonArray.length(); i++) {
                        JSONObject obj = jsonArray.getJSONObject(i);
                        DataEntry subscription = new DataEntry(
                                obj.getLong("id"),
                                obj.getString("phone"),
                                obj.getString("tag"),
                                LocalDate.parse(obj.getString("date")),
                                LocalDate.parse(obj.getString("expiry")),
                                obj.getString("creator"),
                                obj.getBoolean("reminded"),
                                obj.getBoolean("expired"), false,
                                // isNull: optString() would turn a JSON null into the text "null";
                                // it is also true when an older server sends no "details" at all
                                obj.isNull("details") ? null : obj.getString("details")
                        );
                        fetched.add(subscription);
                    }
                    // Change the adapter's list only on the UI thread
                    runOnUiThread(() -> {
                        dataEntryList.clear();
                        dataEntryList.addAll(fetched);
                        setSelected(false, true);
                    });
                } catch (JSONException e) {
                    Log.e("TEST", "Parse error", e);
                    runOnUiThread(() ->
                            Toast.makeText(MainActivity.this, R.string.error_parse, Toast.LENGTH_SHORT).show()
                    );
                }
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == SMS_PERMISSION_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                sendSelectedSms();
            } else {
                Toast.makeText(this, R.string.sms_permission_denied, Toast.LENGTH_SHORT).show();
            }
        }
    }

    public void sendSelectedSms() {
        entryQueue.clear();
        dataEntryList.stream()
                .filter(DataEntry::isSelected)
                .forEach(entryQueue::add);
        if (entryQueue.isEmpty()) return;
        jsonArray = new JSONArray();
        realRun = isSmsServiceOn();
        openedSmsApp = false;
        leftForSmsApp = false;
        sendingSms = true;
        sendNextSms();
    }

    private void sendNextSms() {
        if (entryQueue.isEmpty()) {
            sendingSms = false;
            if (jsonArray.length() == 0) {
                // Nothing was really sent (test mode, or every entry skipped): tell the server nothing
                Toast.makeText(this, realRun ? R.string.no_sms_sent : R.string.test_mode_nothing_sent,
                        Toast.LENGTH_LONG).show();
                return;
            }
            Toast.makeText(this, R.string.all_sms_handled, Toast.LENGTH_SHORT).show();
            SharedPreferences prefs = getSharedPreferences(SettingsActivity.PREFS_NAME, MODE_PRIVATE);
            String apiUrl = prefs.getString(SettingsActivity.KEY_API_URL, SettingsActivity.VALUE_API_URL);
            String apiKey = prefs.getString(SettingsActivity.KEY_API_KEY, "");
            String apiHeader = prefs.getString(SettingsActivity.KEY_API_HEADER, SettingsActivity.VALUE_API_HEADER);
            JSONObject jsonBody = new JSONObject();
            try {
                jsonBody.put("ids", jsonArray);
            } catch (JSONException e) {
                Log.e("TEST", "Failed to convert to json", e);
                Toast.makeText(this, R.string.error_json, Toast.LENGTH_SHORT).show();
                return;
            }

            RequestBody requestBody = RequestBody.create(jsonBody.toString(),
                    MediaType.parse("application/json"));

            Request request;
            try {
                request = new Request.Builder()
                        .url(apiUrl + "/update")
                        .addHeader(apiHeader, apiKey)
                        .post(requestBody)
                        .build();
            } catch (IllegalArgumentException e) {
                Log.e("SMSUpdate", "Invalid API settings", e);
                Toast.makeText(this, getString(R.string.error_invalid_api_settings_update, e.getMessage()),
                        Toast.LENGTH_LONG).show();
                return;
            }

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    Log.e("SMSUpdate", "Failed to send update", e);
                    fetchData();
                }

                @Override
                public void onResponse(Call call, Response response) {
                    if (response.isSuccessful()) {
                        Log.d("SMSUpdate", "Server updated successfully");
                    } else {
                        Log.e("SMSUpdate", "Server error: " + response.code());
                    }
                    fetchData();
                }
            });
            return;
        }
        DataEntry entry = entryQueue.poll();
        if (entry == null || !entry.isSelected() || entry.isReminded()) {
            sendNextSms(); // skip it (for example unchecked meanwhile) and go on with the next one
            return;
        }
        SharedPreferences prefs = getSharedPreferences(SettingsActivity.PREFS_NAME, MODE_PRIVATE);
        String smsText = prefs.getString(SettingsActivity.KEY_SMS_TEXT, SettingsActivity.VALUE_SMS_TEXT);
        String message = smsText
                .replace("{TAG}", entry.getTag())
                .replace("{DATE}", Utils.smsDates(this).format(entry.getExpiry()));

        if (realRun) {
            Intent intent = new Intent(Intent.ACTION_SENDTO);
            intent.setData(Uri.parse("smsto:" + entry.getPhone()));
            intent.putExtra("sms_body", message);

            openedSmsApp = true;
            startActivity(intent);
            entry.setReminded(true);
            jsonArray.put(entry.getId());
            dataEntryList.remove(entry);
        } else {
            // Test mode: nothing is sent, so the entry stays unreminded, on the server and in the list
            Log.d("MockSMS", "Would send SMS to: " + entry.getPhone());
            Toast.makeText(this, getString(R.string.test_mode_not_sent_to, entry.getPhone()), Toast.LENGTH_SHORT).show();

            new Handler(Looper.getMainLooper()).postDelayed(this::sendNextSms, 1000);
        }
    }

    // The "SMS Sending" switch in Settings; off = test mode
    private boolean isSmsServiceOn() {
        return getSharedPreferences(SettingsActivity.PREFS_NAME, MODE_PRIVATE)
                .getBoolean(SettingsActivity.KEY_SMS_SERVICE, false);
    }

    // Make test mode obvious, so nobody believes that the reminders went out
    private void showSendMode() {
        boolean real = isSmsServiceOn();
        sendAllButton.setText(real ? R.string.send_sms : R.string.test_send);
        sendAllButton.setBackgroundTintList(ColorStateList.valueOf(
                ContextCompat.getColor(this, real ? R.color.classic_send : R.color.classic_test_send)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        showSendMode();

        // Back from the SMS app during a real send: go on with the next entry. Only then: a test send
        // drives itself, and other resumes (for example after the permission dialog) must not start
        // a second send loop.
        if (sendingSms && realRun && leftForSmsApp) {
            openedSmsApp = false;
            leftForSmsApp = false;
            // Add a slight delay to avoid racing with resume
            new Handler(Looper.getMainLooper()).postDelayed(this::sendNextSms, 500);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (openedSmsApp) {
            leftForSmsApp = true;
        }
    }
}