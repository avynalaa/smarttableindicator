package com.smarttableindicator.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.smarttableindicator.app.R;
import com.smarttableindicator.app.models.ActivityLog;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ActivityLogAdapter extends RecyclerView.Adapter<ActivityLogAdapter.ViewHolder> {

    private List<ActivityLog> activityLogs;
    private SimpleDateFormat timeFormat;

    public ActivityLogAdapter(List<ActivityLog> activityLogs) {
        this.activityLogs = activityLogs;
        this.timeFormat = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_activity_log, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ActivityLog log = activityLogs.get(position);
        holder.textMessage.setText(log.getMessage());
        holder.textTime.setText(timeFormat.format(new Date(log.getTimestamp())));
    }

    @Override
    public int getItemCount() {
        return activityLogs.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView textMessage;
        TextView textTime;

        ViewHolder(View itemView) {
            super(itemView);
            textMessage = itemView.findViewById(R.id.textLogMessage);
            textTime = itemView.findViewById(R.id.textLogTime);
        }
    }
}
