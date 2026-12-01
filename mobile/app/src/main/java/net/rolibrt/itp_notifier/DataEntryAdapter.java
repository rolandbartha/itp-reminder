package net.rolibrt.itp_notifier;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.time.format.DateTimeFormatter;
import java.util.List;

public class DataEntryAdapter extends RecyclerView.Adapter<DataEntryAdapter.ViewHolder> {

    public interface Listener {
        /** The user checked or unchecked this vehicle. */
        void onSelectionChanged(DataEntry entry);
    }

    private final List<DataEntry> dataEntries;
    private final Listener listener;

    public DataEntryAdapter(List<DataEntry> dataEntries, Listener listener) {
        this.dataEntries = dataEntries;
        this.listener = listener;
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView idText, tagText, dateText, expiryText, phoneText, detailsText;
        CheckBox checkBox;

        public ViewHolder(View view) {
            super(view);
            idText = view.findViewById(R.id.idText);
            phoneText = view.findViewById(R.id.phoneText);
            tagText = view.findViewById(R.id.tagText);
            dateText = view.findViewById(R.id.dateText);
            expiryText = view.findViewById(R.id.expiryText);
            detailsText = view.findViewById(R.id.detailsText);
            checkBox = view.findViewById(R.id.checkBox);
        }

        public void bind(DataEntry entry, Listener listener) {
            Context context = itemView.getContext();
            DateTimeFormatter dates = Utils.screenDates(context);
            idText.setText(context.getString(R.string.entry_id, String.valueOf(entry.getId())));
            // No number: no phone line (not an empty one)
            boolean hasPhone = Utils.hasPhone(entry.getPhone());
            phoneText.setText(hasPhone ? context.getString(R.string.entry_phone, entry.getPhone()) : null);
            phoneText.setVisibility(hasPhone ? View.VISIBLE : View.GONE);
            tagText.setText(entry.getTag());
            dateText.setText(context.getString(R.string.entry_inspected, dates.format(entry.getDate())));
            expiryText.setText(context.getString(R.string.entry_expires, dates.format(entry.getExpiry())));
            // Set the colour in both cases: a recycled row may have shown an expired entry before
            expiryText.setTextColor(entry.isExpired()
                    ? ContextCompat.getColor(context, R.color.classic_expired)
                    : phoneText.getTextColors().getDefaultColor());
            String details = entry.getDetails();
            boolean hasDetails = details != null && !details.trim().isEmpty();
            detailsText.setVisibility(hasDetails ? View.VISIBLE : View.GONE);
            if (hasDetails)
                detailsText.setText(context.getString(R.string.entry_details, details));
            // Remove the listener of the vehicle this recycled row showed before: setChecked() would
            // otherwise change that vehicle's selection
            checkBox.setOnCheckedChangeListener(null);
            // A vehicle without a phone number cannot get an SMS: its checkbox is off and disabled
            if (!hasPhone) entry.setSelected(false);
            checkBox.setChecked(entry.isSelected());
            checkBox.setEnabled(hasPhone);
            checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
                entry.setSelected(isChecked);
                listener.onSelectionChanged(entry);
            });
            // The checkbox no longer fills the free width, so a tap anywhere on the row toggles it
            itemView.setOnClickListener(v -> {
                if (hasPhone) {
                    checkBox.toggle();
                } else {
                    Toast.makeText(context, R.string.no_phone_no_sms, Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    @NonNull
    @Override
    public DataEntryAdapter.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_dataentry, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(ViewHolder holder, int position) {
        holder.bind(dataEntries.get(position), listener);
    }

    @Override
    public int getItemCount() {
        return dataEntries.size();
    }
}
