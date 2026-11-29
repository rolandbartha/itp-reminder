package net.rolibrt.itp_notifier;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class DataEntryAdapter extends RecyclerView.Adapter<DataEntryAdapter.ViewHolder> {
    private final List<DataEntry> dataEntries;

    public DataEntryAdapter(List<DataEntry> dataEntries) {
        this.dataEntries = dataEntries;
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

        public void bind(DataEntry entry) {
            idText.setText(String.format("Id: %s", entry.getId()));
            phoneText.setText(String.format("Telefon: %s", entry.getPhone()));
            tagText.setText(entry.getTag());
            dateText.setText(String.format("Data verificării: %s", Utils.formatter.format(entry.getDate())));
            expiryText.setText(String.format("Data expirării: %s", Utils.formatter.format(entry.getExpiry())));
            // Set the colour in both cases: a recycled row may have shown an expired entry before
            expiryText.setTextColor(entry.isExpired()
                    ? ContextCompat.getColor(itemView.getContext(), R.color.classic_expired)
                    : phoneText.getTextColors().getDefaultColor());
            String details = entry.getDetails();
            boolean hasDetails = details != null && !details.trim().isEmpty();
            detailsText.setVisibility(hasDetails ? View.VISIBLE : View.GONE);
            if (hasDetails)
                detailsText.setText(String.format("Detalii: %s", details));
            checkBox.setChecked(entry.isSelected());
            checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> entry.setSelected(isChecked));
            // The checkbox no longer fills the free width, so a tap anywhere on the row toggles it
            itemView.setOnClickListener(v -> checkBox.toggle());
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
        holder.bind(dataEntries.get(position));
    }

    @Override
    public int getItemCount() {
        return dataEntries.size();
    }
}
