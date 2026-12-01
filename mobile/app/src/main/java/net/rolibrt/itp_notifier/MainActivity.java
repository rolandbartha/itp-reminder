package net.rolibrt.itp_notifier;


import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.os.ConfigurationCompat;
import androidx.core.os.LocaleListCompat;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.snackbar.Snackbar;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class MainActivity extends AppCompatActivity {

    private static final int SHEET_MAX_ROWS = 5;
    /** How long the result of a send stays when it says something to act on (nothing sent, vehicles taken out). */
    private static final int SEND_RESULT_MILLIS = 6000;
    /** How long a plain result stays ("all SMS handed to the SMS app"). */
    private static final int SHORT_RESULT_MILLIS = 2500;
    /** The checked vehicles and their server, kept when Android rebuilds the screen (a turn of the phone). */
    private static final String STATE_SELECTED = "selected_ids", STATE_SELECTED_SERVER = "selected_server";

    /** The wait between the return from the SMS app and the next vehicle, to not race with the resume. */
    static final long RETURN_DELAY_MILLIS = 500;
    /** Device tests make it longer, to leave the screen before the next SMS app opens. */
    @VisibleForTesting
    static long returnDelayMillis = RETURN_DELAY_MILLIS;
    private static final long TEST_SEND_DELAY_MILLIS = 1000;

    static final String SMS_URI_SCHEME = "smsto";
    /** Device tests set a scheme that no app handles, to act as a phone without an SMS app. */
    @VisibleForTesting
    static String smsUriScheme = SMS_URI_SCHEME;

    private final OkHttpClient client = new OkHttpClient();
    private RecyclerView.Adapter<?> adapter;
    private Button selectAllButton;
    private Button sendAllButton;
    private SwipeRefreshLayout swipeRefreshLayout;
    private ActivityResultLauncher<Intent> settingsLauncher;
    private boolean settingsOpening; // Settings was started and this screen did not come back yet
    private boolean allSelected = false;

    private boolean newDesign;      // the look this screen was created with
    private LocaleListCompat layoutLocales; // the languages the layout was inflated with
    private DueDates.Filter filter = DueDates.Filter.ALL; // only the new design changes it
    private TextView titleCount, emptyText;
    private Chip filterAll, filterToday, filterWeek;

    private final List<DataEntry> dataEntryList = new ArrayList<>();
    private final List<DataEntry> visibleEntries = new ArrayList<>(); // dataEntryList through the filter
    // The server, address, header name and key of the load that produced dataEntryList; null: no list.
    // A send from the list goes to this server, and only while Settings still names it.
    private UpdateTarget listTarget;
    private SendSession session;      // the running send; it outlives a recreate of this screen
    private ListLoads loads;          // session.loads: only the answer of the newest load counts
    // The checks of the screen before a rebuild, for the first list of the same server; null: none
    private Set<Long> restoredSelection;
    private String restoredServer;
    private Snackbar resultBar; // the bar with the result of a send, while it shows on this screen
    private PendingMarks pendingMarks; // handed to an SMS app, not marked on the server yet
    // Every delayed step of a send; onDestroy cancels them, so none runs on a closed screen
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable realSendStep = () -> {
        if (session.steps.stepDue(getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED))) {
            sendNextSms();
        }
    };
    private final Runnable testSendStep = this::sendNextSms;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        newDesign = DisplaySettings.applyDesign(this);
        super.onCreate(savedInstanceState);
        session = new ViewModelProvider(this).get(SendSession.class);
        loads = session.loads;
        restoreSelection(savedInstanceState);
        pendingMarks = new PendingMarks(this);
        pendingMarks.migrate(currentTarget().server); // marks saved by earlier builds of release 1.2
        layoutLocales = ConfigurationCompat.getLocales(getResources().getConfiguration());
        setContentView(newDesign ? R.layout.activity_main_clarity : R.layout.activity_main);
        RecyclerView recyclerView = findViewById(R.id.dataEntryList);
        selectAllButton = findViewById(R.id.selectAllButton);
        sendAllButton = findViewById(R.id.sendAllButton);
        swipeRefreshLayout = findViewById(R.id.swipeRefreshLayout);

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        if (newDesign) {
            adapter = new ClarityEntryAdapter(visibleEntries, new ClarityEntryAdapter.Listener() {
                @Override
                public void onSelectionChanged(DataEntry entry) {
                    userSelected(entry);
                    showSelectionState();
                }

                @Override
                public void onCall(DataEntry entry) {
                    callOwner(entry);
                }
            });
            setUpNewDesignHeader();
        } else {
            adapter = new DataEntryAdapter(visibleEntries, this::userSelected);
        }
        recyclerView.setAdapter(adapter);

        swipeRefreshLayout.setOnRefreshListener(() -> {
            if (!retryPendingMarks(true)) { // the retry loads the list when it ends
                fetchData();
            }
            swipeRefreshLayout.setRefreshing(false);
        });
        sendAllButton.setOnClickListener(v -> {
            if (session.sending) return; // the button is disabled; this also covers a click queued just before
            if (!listMatchesSettings()) return; // Settings changed since the list loaded: no send
            int selectedCount = (int) dataEntryList.stream().filter(DataEntry::isSelected).count();
            if (selectedCount == 0) {
                runOnUiThread(() ->
                        Toast.makeText(MainActivity.this, R.string.select_at_least_one, Toast.LENGTH_LONG).show()
                );
                return;
            }
            if (newDesign) {
                showSendSheet();
                return;
            }
            String message = getResources().getQuantityString(R.plurals.send_dialog_message, selectedCount, selectedCount);
            if (!isSmsServiceOn()) {
                message += "\n\n" + getString(R.string.send_dialog_test_mode);
            }
            new AlertDialog.Builder(MainActivity.this)
                    .setTitle(R.string.send_dialog_title)
                    .setMessage(message)
                    .setPositiveButton(R.string.yes, (dialog, which) -> confirmSend())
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
            // A second tap before Settings covers this screen (a double tap) must not open it twice
            if (settingsOpening) return;
            settingsOpening = true;
            settingsLauncher.launch(new Intent(MainActivity.this, SettingsActivity.class));
        });
        selectAllButton.setOnClickListener(v -> {
            if (visibleEntries.isEmpty()) return;
            setSelected(!allSelected, true);
            for (DataEntry entry : visibleEntries) {
                userSelected(entry); // "Deselect all" during a send takes its vehicles out
            }
        });
        // Empty state, counts and filter labels also when the first fetch fails
        refreshVisible();
        if (session.sending && !session.realRun) {
            // Recreated during a test send: go on with it. A real send goes on after the return from
            // the SMS app (onResume).
            handler.postDelayed(testSendStep, TEST_SEND_DELAY_MILLIS);
        }
        int[] stopped = session.sending ? null : pendingMarks.takeStoppedSend();
        if (stopped != null) {
            // Android stopped the app during a real send: the vehicles after these got no SMS
            Toast.makeText(this, getResources().getQuantityString(R.plurals.send_stopped, stopped[1],
                    stopped[0], stopped[1]), Toast.LENGTH_LONG).show();
        }
        if (!retryPendingMarks(true)) {
            fetchData();
        }
        showStoredResult(); // the result of a send that ended just before a turn of the phone
    }

    /**
     * An earlier send to the server in Settings handed vehicles to an SMS app, but the server did not
     * mark them (Android stopped the app, or POST /update failed): mark them now. No SMS is sent
     * again. Never during a send, never while an update waits for its answer (no two at the same
     * time), and never in test mode (test mode sends nothing to the server; the vehicles stay hidden
     * meanwhile). Marks for another server wait until the app uses that server again.
     *
     * @param announceFailure whether a failed request shows a message
     * @return whether a request started; it loads the list again when it ends
     */
    private boolean retryPendingMarks(boolean announceFailure) {
        UpdateTarget target = currentTarget();
        if (session.sending || session.updateRunning() || !isSmsServiceOn() || pendingMarks.ids(target.server).isEmpty()) {
            return false;
        }
        postUpdate(target, new ArrayList<>(pendingMarks.ids(target.server)), announceFailure, false);
        return true;
    }

    /** The server in Settings now, with its address, header name and API key. */
    private UpdateTarget currentTarget() {
        return UpdateTarget.fromSettings(getSharedPreferences(SettingsActivity.PREFS_NAME, MODE_PRIVATE));
    }

    /** The name of the server of the list on screen, or null without a list. */
    private String listServer() {
        return listTarget == null ? null : listTarget.server;
    }

    /**
     * Whether the list on screen comes from the server in Settings now. If Settings changed since the
     * list loaded (another address, header name or key), a send from it could remind the vehicles of
     * one server and mark them on another, or remind them twice: then nothing is sent, a short message
     * says why, and the list loads again.
     */
    private boolean listMatchesSettings() {
        if (listTarget != null && listTarget.equals(currentTarget())) {
            return true;
        }
        // No list yet (or the load failed): nothing changed in Settings, the list is just missing
        Toast.makeText(this, listTarget == null ? R.string.load_list_first : R.string.settings_changed_reload,
                Toast.LENGTH_LONG).show();
        fetchData();
        return false;
    }

    /**
     * No list: a load for another server than the list on screen failed. The old list must not stay,
     * with its checkmarks, as if it came from the new server; the empty or error state shows.
     */
    private void clearList() {
        dataEntryList.clear();
        listTarget = null;
        refreshVisible();
        showSelectionState();
    }

    /**
     * The user checked or unchecked a vehicle (or "Select all" did). During a send,
     * on the list of the send's server, this takes the vehicle out of the send or puts it back. On the
     * list of another server the same id is another vehicle, so it changes nothing.
     */
    private void userSelected(DataEntry entry) {
        if (listIsFromTheSendServer()) {
            session.userSelected(entry.getId(), entry.isSelected());
        }
    }

    /** Whether a send runs and the list on screen comes from its server. */
    private boolean listIsFromTheSendServer() {
        return session.sending && session.server != null && session.server.equals(listServer());
    }

    /**
     * Selects or clears the vehicles on screen; with a filter, hidden vehicles stay unselected. A
     * vehicle without a phone number cannot get an SMS, so it is never selected.
     */
    private void setSelected(boolean value, boolean notify) {
        for (DataEntry entry : visibleEntries) {
            entry.setSelected(value && Utils.hasPhone(entry.getPhone()));
        }
        if (notify) adapter.notifyDataSetChanged();
        // The same rule as after a tap: with only phone-less vehicles on screen nothing is selected,
        // so the button keeps "Select all"
        showSelectionState();
    }

    /**
     * After a tap on one vehicle (or "Select all"): the "select all" text and the count on the send
     * button. "All selected" counts only the vehicles that can be selected (with a phone number).
     */
    private void showSelectionState() {
        List<DataEntry> selectable = new ArrayList<>();
        for (DataEntry entry : visibleEntries) {
            if (Utils.hasPhone(entry.getPhone())) selectable.add(entry);
        }
        allSelected = !selectable.isEmpty() && selectable.stream().allMatch(DataEntry::isSelected);
        selectAllButton.setText(allSelected ? R.string.deselect_all : R.string.select_all);
        showSendMode();
    }

    private void setUpNewDesignHeader() {
        titleCount = findViewById(R.id.titleCount);
        emptyText = findViewById(R.id.emptyText);
        filterAll = findViewById(R.id.filterAll);
        filterToday = findViewById(R.id.filterToday);
        filterWeek = findViewById(R.id.filterWeek);
        ChipGroup filterGroup = findViewById(R.id.filterGroup);
        filterGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int checked = checkedIds.isEmpty() ? R.id.filterAll : checkedIds.get(0);
            applyFilter(checked == R.id.filterToday ? DueDates.Filter.TODAY
                    : checked == R.id.filterWeek ? DueDates.Filter.THIS_WEEK
                    : DueDates.Filter.ALL);
        });
    }

    private void applyFilter(DueDates.Filter newFilter) {
        filter = newFilter;
        // Never send to a vehicle that is not on screen (also not in a running send)
        LocalDate today = LocalDate.now();
        for (DataEntry entry : dataEntryList) {
            if (!filter.matches(DueDates.daysLeft(entry.getExpiry(), today))) {
                entry.setSelected(false);
            }
        }
        refreshVisible();
        takeOutHiddenVehicles();
        showSelectionState();
    }

    /**
     * During a send, on the list of its server: the vehicles of the send that the list does not show
     * (hidden by the filter, or no longer in the list), and the vehicles whose phone number is gone or
     * changed there, get no SMS. Runs when the filter changes and when the list of the send's server
     * loads (the filter may have changed while the screen showed no list or the list of another
     * server, for example after a recreate).
     */
    private void takeOutHiddenVehicles() {
        if (!listIsFromTheSendServer()) {
            return;
        }
        Set<Long> visible = new HashSet<>();
        for (DataEntry entry : visibleEntries) {
            visible.add(entry.getId());
        }
        session.takeOutAllBut(visible);
        session.takeOutChangedPhones(dataEntryList);
    }

    /** Rebuilds the list on screen from dataEntryList and the filter, with the counts of the new design. */
    private void refreshVisible() {
        LocalDate today = LocalDate.now();
        int dueToday = 0, dueThisWeek = 0;
        visibleEntries.clear();
        for (DataEntry entry : dataEntryList) {
            long daysLeft = DueDates.daysLeft(entry.getExpiry(), today);
            if (DueDates.Filter.TODAY.matches(daysLeft)) dueToday++;
            if (DueDates.Filter.THIS_WEEK.matches(daysLeft)) dueThisWeek++;
            if (filter.matches(daysLeft)) visibleEntries.add(entry);
        }
        adapter.notifyDataSetChanged();
        if (newDesign) {
            titleCount.setText(String.valueOf(dataEntryList.size()));
            filterAll.setText(getString(R.string.filter_all, dataEntryList.size()));
            filterToday.setText(getString(R.string.filter_today, dueToday));
            filterWeek.setText(getString(R.string.filter_week, dueThisWeek));
            emptyText.setVisibility(visibleEntries.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    /** Opens the phone app with the owner's number; the user starts the call. */
    private void callOwner(DataEntry entry) {
        Intent dial = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Utils.dialNumber(entry.getPhone())));
        try {
            startActivity(dial);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.no_dialer, Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Sends to the selected vehicles. No permission is needed: the app never sends an SMS itself, it
     * opens the SMS app with the number and the text (ACTION_SENDTO), and the user sends it there.
     */
    private void confirmSend() {
        sendSelectedSms();
    }

    /** New design: a bottom sheet with the selected vehicles and what will happen. */
    private void showSendSheet() {
        List<DataEntry> selected = new ArrayList<>();
        for (DataEntry entry : dataEntryList) {
            if (entry.isSelected()) selected.add(entry);
        }
        boolean real = isSmsServiceOn();
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        View view = getLayoutInflater().inflate(R.layout.sheet_send_confirm, null);

        ((TextView) view.findViewById(R.id.sheetTitle)).setText(
                getResources().getQuantityString(R.plurals.sheet_title, selected.size(), selected.size()));
        LinearLayout list = view.findViewById(R.id.sheetList);
        for (DataEntry entry : selected.subList(0, Math.min(SHEET_MAX_ROWS, selected.size()))) {
            View row = getLayoutInflater().inflate(R.layout.item_sheet_vehicle, list, false);
            ((TextView) row.findViewById(R.id.sheetPlate)).setText(entry.getTag());
            ((TextView) row.findViewById(R.id.sheetPhone)).setText(entry.getPhone());
            list.addView(row);
        }
        if (selected.size() > SHEET_MAX_ROWS) {
            TextView more = view.findViewById(R.id.sheetMore);
            more.setText(getString(R.string.sheet_more, selected.size() - SHEET_MAX_ROWS));
            more.setVisibility(View.VISIBLE);
        }
        TextView info = view.findViewById(R.id.sheetInfo);
        info.setText(real ? R.string.sheet_info_real : R.string.sheet_info_test);
        info.setTextColor(color(real ? R.color.clarity_info : R.color.clarity_test_ink));
        info.setBackgroundTintList(ColorStateList.valueOf(color(real ? R.color.clarity_info_soft : R.color.clarity_test_soft)));

        MaterialButton confirm = view.findViewById(R.id.sheetConfirm);
        confirm.setText(getString(real ? R.string.send_sms_count : R.string.test_send_count, selected.size()));
        confirm.setTextColor(color(real ? R.color.clarity_accent_text : R.color.clarity_test_text));
        confirm.setBackgroundTintList(ColorStateList.valueOf(color(real ? R.color.clarity_accent : R.color.clarity_test)));
        confirm.setOnClickListener(v -> {
            sheet.dismiss();
            confirmSend();
        });
        view.findViewById(R.id.sheetCancel).setOnClickListener(v -> sheet.dismiss());

        sheet.setContentView(view);
        sheet.show();
    }

    private int color(int colorRes) {
        return ContextCompat.getColor(this, colorRes);
    }

    /**
     * Runs the screen part of a network answer on the UI thread, unless this screen object is gone.
     * After recreate() (a design or language change in Settings) Android gives the window to the new
     * screen: findViewById here would search the new layout, which can lack this screen's views (the
     * classic one has no title), and the app crashed. The new screen loads its own list.
     */
    private void runOnScreen(Runnable work) {
        runOnUiThread(() -> {
            if (!isDestroyed()) {
                work.run();
            }
        });
    }

    /** Loads the list again and keeps the user's selection. */
    private void fetchData() {
        fetchData(true);
    }

    /**
     * Loads the list again.
     *
     * @param keepSelection false at the end of a send: then no vehicle stays selected. Otherwise the
     *                      vehicles the user selected stay selected (by id, if they are still in the
     *                      list of the same server and can get an SMS).
     */
    private void fetchData(boolean keepSelection) {
        SharedPreferences prefs = getSharedPreferences(SettingsActivity.PREFS_NAME, MODE_PRIVATE);
        String apiUrl = prefs.getString(SettingsActivity.KEY_API_URL, SettingsActivity.VALUE_API_URL);
        String apiKey = prefs.getString(SettingsActivity.KEY_API_KEY, "");
        String apiHeader = prefs.getString(SettingsActivity.KEY_API_HEADER, SettingsActivity.VALUE_API_HEADER);
        UpdateTarget target = new UpdateTarget(apiUrl, apiHeader, apiKey); // where this list comes from
        String server = target.server;
        int load = loads.start(); // an answer counts only if no newer load starts meanwhile
        Request request;
        try {
            request = new Request.Builder()
                    .url(apiUrl + "/entries")  // Replace with your actual endpoint
                    .addHeader(apiHeader, apiKey)
                    .build();
        } catch (IllegalArgumentException e) {
            // Invalid URL, header name or key in Settings: show it instead of crashing
            Log.e("API_ERROR", "Invalid API settings", e);
            runOnScreen(() -> {
                loadFailed(load, server);
                Toast.makeText(MainActivity.this,
                        getString(R.string.error_invalid_api_settings, e.getMessage()), Toast.LENGTH_LONG).show();
            });
            return;
        }

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                // Runs on a background thread
                Log.e("API_ERROR", "Exception fetching data", e);
                runOnScreen(() -> {
                    loadFailed(load, server);
                    Toast.makeText(MainActivity.this, getString(R.string.error_fetch_failed, e.getMessage()),
                            Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (!response.isSuccessful()) {
                    runOnScreen(() -> {
                        loadFailed(load, server);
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
                    runOnScreen(() -> {
                        // A newer load started after this one (for example the reload after an
                        // update): this answer may be older than the update, so it does not count
                        if (!loads.isNewest(load)) return;
                        // A vehicle of this server that was handed to an SMS app waits for its mark
                        // (for example during a send, or after a failed update): never offer it again.
                        // The ids of another server are other vehicles. The vehicles of the last
                        // update stay hidden until an answer read after that update arrives.
                        Set<Long> hidden = new HashSet<>(pendingMarks.ids(server));
                        hidden.addAll(loads.hiddenFor(load, server));
                        fetched.removeIf(entry -> hidden.contains(entry.getId()));
                        // The user's selection stays, except at the end of a send and when the list
                        // comes from another server (the same id is another vehicle there)
                        Set<Long> kept = new HashSet<>();
                        if (keepSelection && server.equals(listServer())) {
                            for (DataEntry entry : dataEntryList) {
                                if (entry.isSelected()) kept.add(entry.getId());
                            }
                        } else if (keepSelection && restoredSelection != null && server.equals(restoredServer)) {
                            kept.addAll(restoredSelection); // the first list after a turn of the phone
                        }
                        restoredSelection = null;
                        dataEntryList.clear();
                        dataEntryList.addAll(fetched);
                        listTarget = target;
                        refreshVisible();
                        takeOutHiddenVehicles();
                        // During a send the list also shows what the send will still do: its vehicles
                        // that the user did not take out (for example after a recreate). The send uses
                        // its own copies; the list of another server shows none of them.
                        // For the vehicles of the send only the send decides (one it took out, for
                        // example after a change of phone number, shows unchecked).
                        Set<Long> queued = listIsFromTheSendServer() ? session.queuedIds() : new HashSet<>();
                        for (DataEntry entry : visibleEntries) {
                            Long id = entry.getId();
                            boolean selected = queued.contains(id) ? session.willSend(id) : kept.contains(id);
                            entry.setSelected(Utils.hasPhone(entry.getPhone()) && selected);
                        }
                        adapter.notifyDataSetChanged();
                        showSelectionState();
                    });
                } catch (JSONException e) {
                    Log.e("TEST", "Parse error", e);
                    runOnScreen(() ->
                            Toast.makeText(MainActivity.this, R.string.error_parse, Toast.LENGTH_SHORT).show()
                    );
                }
            }
        });
    }

    /**
     * A load failed. For the server of the list on screen the list stays, with the user's selection.
     * For another server the list goes, so a stale list can never be sent. The failure of an older
     * load does not count when a newer one started.
     */
    private void loadFailed(int load, String server) {
        if (!loads.isNewest(load)) {
            return;
        }
        if (server.equals(listServer())) {
            showSelectionState();
        } else {
            clearList();
        }
    }

    public void sendSelectedSms() {
        // A second send would start a new list of IDs: the vehicles of the running send that already
        // got an SMS would not be marked on the server, and could get a second SMS later
        if (session.sending) return;
        // The send goes to the server the list came from, and only while Settings still names it
        if (!listMatchesSettings()) return;
        List<DataEntry> selected = new ArrayList<>();
        for (DataEntry entry : dataEntryList) {
            if (entry.isSelected() && Utils.hasPhone(entry.getPhone())) selected.add(entry);
        }
        if (selected.isEmpty()) return;
        // The result of the last send does not show during this one (also not after a turn of the phone)
        session.result = null;
        if (resultBar != null) {
            resultBar.dismiss();
        }
        session.start(selected, isSmsServiceOn(), listTarget);
        if (session.realRun) {
            pendingMarks.sendProgress(0, session.total); // shown at the next start if Android stops the app
        }
        showSendMode();
        sendNextSms();
    }

    /**
     * Ends the send. The server marks as reminded only the vehicles that were handed to an SMS app
     * (none in test mode).
     *
     * @param showResult false when the user already got a message about why the send ended
     */
    private void finishSend(boolean showResult) {
        boolean real = session.realRun;
        UpdateTarget target = session.target;
        List<Long> handed = new ArrayList<>(session.handedIds);
        if (target != null && target.server.equals(listServer()) && !handed.isEmpty()) {
            // The vehicles that got their SMS leave the list of their server (also if the update
            // fails and no reload follows), so a second tap on Send cannot remind them again
            dataEntryList.removeIf(entry -> handed.contains(entry.getId()));
            refreshVisible();
        }
        int skipped = session.skippedCount();
        session.end();
        pendingMarks.sendEnded();
        if (!handed.isEmpty()) {
            // At the end of a real send no vehicle stays checked. Clear the checks now, not only at the
            // reload after the update: a turn of the phone before that answer would keep them. The
            // checks saved over an earlier turn (for the first list of this screen) go too.
            for (DataEntry entry : dataEntryList) {
                entry.setSelected(false);
            }
            restoredSelection = null;
            adapter.notifyDataSetChanged();
        }
        showSelectionState(); // "Select all" and the count on the send button match the checks
        if (showResult) {
            // Nothing was really sent (test mode, or every entry skipped), or the SMS went out; and
            // how many vehicles a reload took out of the send
            String result = getString(handed.isEmpty()
                    ? (real ? R.string.no_sms_sent : R.string.test_mode_nothing_sent)
                    : R.string.all_sms_handled);
            if (skipped > 0) {
                result += " " + getResources().getQuantityString(R.plurals.send_skipped, skipped, skipped);
            }
            showSendResult(result, handed.isEmpty() || skipped > 0);
        }
        if (handed.isEmpty()) {
            return; // tell the server nothing
        }
        // The server of the send, with its address, header name and key from the start of the send,
        // also when Settings changed meanwhile
        postUpdate(target, handed, true, true);
    }

    /**
     * Asks a server to mark these vehicles as reminded, then loads the list again. The ids stay in
     * PendingMarks until the server answers with success, so a failed request is repeated at a later
     * start of this screen. No SMS is sent again.
     *
     * @param target the server the vehicles belong to, with its address, header name and API key
     * @param announceFailure whether a failed request shows a message
     * @param endOfSend whether this is the update at the end of a send: the reload then clears the
     *                  selection; any other reload keeps it
     */
    private void postUpdate(UpdateTarget target, List<Long> ids, boolean announceFailure, boolean endOfSend) {
        String server = target.server;
        JSONObject jsonBody = new JSONObject();
        try {
            jsonBody.put("ids", new JSONArray(ids));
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
                    .url(target.url)
                    .addHeader(target.header, target.key)
                    .post(requestBody)
                    .build();
        } catch (IllegalArgumentException e) {
            Log.e("SMSUpdate", "Invalid API settings", e);
            Toast.makeText(this, getString(R.string.error_invalid_api_settings_update, e.getMessage()),
                    Toast.LENGTH_LONG).show();
            return;
        }

        session.updateStarted();
        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.e("SMSUpdate", "Failed to send update", e);
                runOnUiThread(() -> updateDone(server, ids, false, announceFailure, endOfSend));
            }

            @Override
            public void onResponse(Call call, Response response) {
                boolean marked = response.isSuccessful();
                if (marked) {
                    Log.d("SMSUpdate", "Server updated successfully");
                } else {
                    Log.e("SMSUpdate", "Server error: " + response.code());
                }
                response.close();
                runOnUiThread(() -> updateDone(server, ids, marked, announceFailure, endOfSend));
            }
        });
    }

    /** The answer to POST /update, on the UI thread (PendingMarks changes only there). */
    private void updateDone(String server, List<Long> ids, boolean marked, boolean announceFailure,
                            boolean endOfSend) {
        session.updateEnded();
        if (marked) {
            pendingMarks.remove(server, ids);
            loads.marked(server, ids); // an answer read before this update must not show them again
        } else if (announceFailure) {
            // Also from a screen that was rebuilt meanwhile: the new screen does not try again until
            // its next resume, so the user must hear that the marks still wait
            Toast.makeText(this, R.string.update_failed, Toast.LENGTH_LONG).show();
        }
        if (isDestroyed()) {
            // Rebuilt meanwhile (see runOnScreen): the marks above are saved, and the new screen,
            // which loads its own list, hides these vehicles through session.loads. A load started
            // here would take the newest place from the new screen's load, and its list would not show.
            return;
        }
        fetchData(!endOfSend);
    }

    private void sendNextSms() {
        // The copy made when the send started; the vehicles that the user took out are skipped. The
        // list on screen gives the send nothing, except a vehicle whose number changed in a list of the
        // send's own server and that the user checked again (SendSession): after a change of server in
        // Settings the same id there is another customer.
        DataEntry entry = session.next();
        if (entry == null) {
            finishSend(true);
            return;
        }
        if (!Utils.hasPhone(entry.getPhone())) {
            sendNextSms(); // no phone number: never handed to an SMS app, never marked
            return;
        }
        SharedPreferences prefs = getSharedPreferences(SettingsActivity.PREFS_NAME, MODE_PRIVATE);
        String smsText = prefs.getString(SettingsActivity.KEY_SMS_TEXT, SettingsActivity.VALUE_SMS_TEXT);
        String message = smsText
                .replace("{TAG}", entry.getTag())
                .replace("{DATE}", Utils.smsDates(this).format(entry.getExpiry()));

        if (session.realRun) {
            Intent intent = new Intent(Intent.ACTION_SENDTO);
            intent.setData(Uri.parse(smsUriScheme + ":" + entry.getPhone()));
            intent.putExtra("sms_body", message);

            try {
                startActivity(intent);
            } catch (ActivityNotFoundException e) {
                // No app on the phone can send an SMS. Stop the send: the next vehicles would fail the
                // same way. This vehicle stays unmarked; the server marks only the vehicles that were
                // already handed to an SMS app.
                Log.e("SMS", "No app can send an SMS", e);
                Toast.makeText(this, R.string.no_sms_app, Toast.LENGTH_LONG).show();
                finishSend(false);
                return;
            }
            session.steps.smsAppOpened(); // the pause that follows is the way to the SMS app
            session.handedIds.add(entry.getId());
            pendingMarks.add(session.server, entry.getId()); // on disk now: the mark survives a stop of the app
            pendingMarks.sendProgress(session.handedIds.size(), session.total);
            if (listIsFromTheSendServer()) {
                // By id: after a recreate the list holds other objects for the same vehicles. The
                // list of another server keeps its vehicle with this id (another customer).
                dataEntryList.removeIf(listed -> listed.getId().equals(entry.getId()));
                refreshVisible();
            }
        } else {
            // Test mode: nothing is sent, so the entry stays unreminded, on the server and in the list
            Log.d("MockSMS", "Would send SMS to: " + entry.getPhone());
            Toast.makeText(this, getString(R.string.test_mode_not_sent_to, entry.getPhone()), Toast.LENGTH_SHORT).show();

            handler.postDelayed(testSendStep, TEST_SEND_DELAY_MILLIS);
        }
    }

    // The "SMS Sending" switch in Settings; off = test mode
    private boolean isSmsServiceOn() {
        return getSharedPreferences(SettingsActivity.PREFS_NAME, MODE_PRIVATE)
                .getBoolean(SettingsActivity.KEY_SMS_SERVICE, false);
    }

    /**
     * The texts of the layout, set again together with the texts set from code. A language change
     * can reach this screen without a new screen and without a callback; then these texts follow the
     * new language at the same time as the others.
     */
    private void showLayoutTexts() {
        View settings = findViewById(R.id.button_settings);
        if (newDesign) {
            ((TextView) findViewById(R.id.titleText)).setText(R.string.clarity_title);
            emptyText.setText(R.string.clarity_empty);
            settings.setContentDescription(getString(R.string.settings));
        } else {
            ((Button) settings).setText(R.string.settings);
        }
    }

    // Make test mode obvious, so nobody believes that the reminders went out. During a send the
    // button shows the mode of that send: a change in Settings applies only to the next send.
    private void showSendMode() {
        showLayoutTexts();
        sendAllButton.setEnabled(!session.sending);
        boolean real = session.sending ? session.realRun : isSmsServiceOn();
        if (newDesign) {
            int selectedCount = (int) dataEntryList.stream().filter(DataEntry::isSelected).count();
            sendAllButton.setText(getString(real ? R.string.send_sms_count : R.string.test_send_count, selectedCount));
            tintSendButton(real ? R.color.clarity_accent : R.color.clarity_test,
                    real ? R.color.clarity_accent_text : R.color.clarity_test_text);
            return;
        }
        sendAllButton.setText(real ? R.string.send_sms : R.string.test_send);
        tintSendButton(real ? R.color.classic_send : R.color.classic_test_send, R.color.classic_on_button);
    }

    /**
     * The send button in the colours of the mode. Disabled (during a send) it is grey, as a disabled
     * Material button: the theme's text colour at the Material disabled alphas (12% for the
     * background, 38% for the text).
     */
    private void tintSendButton(int backgroundColorRes, int textColorRes) {
        int onSurface = MaterialColors.getColor(sendAllButton, com.google.android.material.R.attr.colorOnSurface);
        sendAllButton.setBackgroundTintList(enabledOrDisabled(color(backgroundColorRes), onSurface,
                com.google.android.material.R.dimen.material_emphasis_disabled_background));
        sendAllButton.setTextColor(enabledOrDisabled(color(textColorRes), onSurface,
                com.google.android.material.R.dimen.material_emphasis_disabled));
    }

    private ColorStateList enabledOrDisabled(int enabledColor, int disabledColor, int disabledAlphaRes) {
        int alpha = Math.round(255 * ResourcesCompat.getFloat(getResources(), disabledAlphaRes));
        return new ColorStateList(
                new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{ColorUtils.setAlphaComponent(disabledColor, alpha), enabledColor});
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        recreateIfLanguageChanged();
    }

    /**
     * One Save that changes the theme and the language can give this screen the new language without
     * a new screen: the texts set from code follow it, but the texts of the layout (the title) stay in
     * the old language. Then rebuild the screen (never in the middle of a send).
     *
     * @return whether the screen is rebuilt
     */
    private boolean recreateIfLanguageChanged() {
        if (session.sending || layoutLocales.equals(ConfigurationCompat.getLocales(getResources().getConfiguration()))) {
            return false;
        }
        recreate();
        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        settingsOpening = false; // back on this screen: the gear opens Settings again
        // The look was changed in Settings: rebuild the screen (never in the middle of a send)
        if (!session.sending && newDesign != DisplaySettings.newDesign(this)) {
            recreate();
            return;
        }
        if (recreateIfLanguageChanged()) {
            return;
        }
        showSendMode();

        // Back from the SMS app during a real send (or back on the screen after it was left during the
        // delay, also on a recreated screen): go on with the next entry after a short delay. Only then:
        // a test send drives itself, and other resumes (for example after a dialog) must
        // not start a second send loop.
        if (session.sending && session.realRun && session.steps.resumed()) {
            handler.postDelayed(realSendStep, returnDelayMillis);
        }
        // Back on the screen: try the waiting marks again, without a message if it fails again
        retryPendingMarks(false);
    }

    @Override
    protected void onPause() {
        super.onPause();
        // After the SMS app opened, the next resume is the return from it. A step that still waits for
        // its delay is cancelled: the next SMS app never opens from a hidden screen (it would not pause
        // this screen again, and the send would stall). The next resume schedules the step again.
        if (session.steps.paused()) {
            handler.removeCallbacks(realSendStep);
        }
    }

    /**
     * The result of a send, in a bar above the send button. A toast shows at most two lines, and the
     * number of vehicles that a reload took out did not fit.
     */
    private void showSendResult(String text, boolean important) {
        session.result = text;
        session.resultUntil = SystemClock.uptimeMillis() + (important ? SEND_RESULT_MILLIS : SHORT_RESULT_MILLIS);
        showStoredResult();
    }

    /**
     * Shows the result of the last send for the rest of its time, also on a screen that Android rebuilt
     * meanwhile (a turn of the phone). OK closes it: the bar takes the taps on the list below it.
     */
    private void showStoredResult() {
        long left = session.result == null ? 0 : session.resultUntil - SystemClock.uptimeMillis();
        if (left <= 0) {
            session.result = null;
            return;
        }
        String text = session.result;
        long until = session.resultUntil;
        Snackbar bar = Snackbar.make(findViewById(android.R.id.content), text, (int) left)
                .setAnchorView(sendAllButton)
                .setTextMaxLines(8)
                // The action closes the bar. Read: forget the result now, not only at the end of the exit
                // animation (a turn of the phone in that time showed it again)
                .setAction(R.string.ok, v -> session.resultClosed(text, until));
        bar.addCallback(new Snackbar.Callback() {
            @Override
            public void onDismissed(Snackbar dismissed, int event) {
                if (resultBar == dismissed) {
                    resultBar = null;
                }
                // Read or timed out: gone. A rebuilt screen (no callback, or MANUAL) shows it again.
                // Only this result: a newer one can be stored before this bar's exit animation ends.
                if (event == DISMISS_EVENT_ACTION || event == DISMISS_EVENT_TIMEOUT || event == DISMISS_EVENT_SWIPE) {
                    session.resultClosed(text, until);
                }
            }
        });
        resultBar = bar;
        bar.show();
    }

    /** A turn of the phone rebuilds the screen with an empty list: the first list of the same server keeps these checks. */
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (listServer() != null) {
            outState.putLongArray(STATE_SELECTED,
                    dataEntryList.stream().filter(DataEntry::isSelected).mapToLong(DataEntry::getId).toArray());
            outState.putString(STATE_SELECTED_SERVER, listServer());
        } else if (restoredSelection != null) {
            // Turned again before the list came: keep the checks of the first screen
            outState.putLongArray(STATE_SELECTED, restoredSelection.stream().mapToLong(Long::longValue).toArray());
            outState.putString(STATE_SELECTED_SERVER, restoredServer);
        }
    }

    private void restoreSelection(Bundle savedInstanceState) {
        long[] ids = savedInstanceState == null ? null : savedInstanceState.getLongArray(STATE_SELECTED);
        String server = savedInstanceState == null ? null : savedInstanceState.getString(STATE_SELECTED_SERVER);
        if (ids == null || server == null) {
            return;
        }
        restoredSelection = new HashSet<>();
        for (long id : ids) {
            restoredSelection.add(id);
        }
        restoredServer = server;
    }

    @Override
    protected void onDestroy() {
        // The steps of a send belong to this screen object: after a recreate they must not run here (or
        // show toasts). The send itself (SendSession) goes on in the new screen.
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}