package net.rolibrt.itp_notifier;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Vehicle cards of the new design: plate, days left, phone with a Call button, and the notes. */
public class ClarityEntryAdapter extends RecyclerView.Adapter<ClarityEntryAdapter.ViewHolder> {

    public interface Listener {
        /** The user checked or unchecked this vehicle. */
        void onSelectionChanged(DataEntry entry);

        void onCall(DataEntry entry);
    }

    private final List<DataEntry> entries;
    private final Listener listener;

    public ClarityEntryAdapter(List<DataEntry> entries, Listener listener) {
        this.entries = entries;
        this.listener = listener;
    }

    /** "Today", "4 days" or "Expired 3 days ago". */
    static String daysLabel(Context context, long daysLeft) {
        if (daysLeft == 0) {
            return context.getString(R.string.days_today);
        }
        int days = (int) Math.min(Integer.MAX_VALUE, Math.abs(daysLeft));
        return context.getResources().getQuantityString(
                daysLeft > 0 ? R.plurals.days_left : R.plurals.expired_days_ago, days, days);
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        private final MaterialCardView card;
        private final CheckBox checkBox;
        private final TextView tagText, daysBadge, phoneText, expiryText, detailsText;
        private final MaterialButton callButton;
        private final View noteBox;

        ViewHolder(View view) {
            super(view);
            card = view.findViewById(R.id.card);
            checkBox = view.findViewById(R.id.checkBox);
            tagText = view.findViewById(R.id.tagText);
            daysBadge = view.findViewById(R.id.daysBadge);
            phoneText = view.findViewById(R.id.phoneText);
            expiryText = view.findViewById(R.id.expiryText);
            callButton = view.findViewById(R.id.callButton);
            noteBox = view.findViewById(R.id.noteBox);
            detailsText = view.findViewById(R.id.detailsText);
        }

        void bind(DataEntry entry, Listener listener) {
            Context context = itemView.getContext();
            long daysLeft = DueDates.daysLeft(entry.getExpiry(), LocalDate.now());
            boolean urgent = daysLeft <= 0;
            DateTimeFormatter shortDates = Utils.shortScreenDates(context);

            tagText.setText(entry.getTag());
            daysBadge.setText(daysLabel(context, daysLeft));
            daysBadge.setTextColor(color(context, urgent ? R.color.clarity_danger : R.color.clarity_warn));
            daysBadge.setBackgroundTintList(ColorStateList.valueOf(
                    color(context, urgent ? R.color.clarity_danger_soft : R.color.clarity_warn_soft)));
            expiryText.setText(context.getString(R.string.expires_on, shortDates.format(entry.getExpiry())));

            callButton.setContentDescription(context.getString(R.string.call_vehicle, entry.getTag()));
            callButton.setOnClickListener(v -> listener.onCall(entry));
            // No number (empty, or "null" from the server): no phone line (not an empty one), nothing
            // to call, and no SMS
            boolean hasPhone = Utils.hasPhone(entry.getPhone());
            phoneText.setText(hasPhone ? entry.getPhone() : null);
            phoneText.setVisibility(hasPhone ? View.VISIBLE : View.GONE);
            callButton.setVisibility(hasPhone ? View.VISIBLE : View.GONE);

            String details = entry.getDetails();
            boolean hasDetails = details != null && !details.trim().isEmpty();
            noteBox.setVisibility(hasDetails ? View.VISIBLE : View.GONE);
            detailsText.setText(hasDetails ? details : null);

            // Remove the listener of the vehicle this recycled card showed before
            checkBox.setOnCheckedChangeListener(null);
            // A vehicle without a phone number cannot get an SMS: its checkbox is off and disabled
            if (!hasPhone) entry.setSelected(false);
            checkBox.setChecked(entry.isSelected());
            checkBox.setEnabled(hasPhone);
            checkBox.setContentDescription(context.getString(R.string.select_vehicle, entry.getTag()));
            showSelected(entry.isSelected());
            checkBox.setOnCheckedChangeListener((button, checked) -> {
                entry.setSelected(checked);
                showSelected(checked);
                listener.onSelectionChanged(entry);
            });
            itemView.setOnClickListener(v -> {
                if (hasPhone) {
                    checkBox.toggle();
                } else {
                    Toast.makeText(context, R.string.no_phone_no_sms, Toast.LENGTH_SHORT).show();
                }
            });
        }

        private void showSelected(boolean selected) {
            card.setStrokeColor(color(itemView.getContext(), selected ? R.color.clarity_accent : R.color.clarity_border));
        }

        private static int color(Context context, int colorRes) {
            return ContextCompat.getColor(context, colorRes);
        }
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_dataentry_clarity, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(entries.get(position), listener);
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }
}
