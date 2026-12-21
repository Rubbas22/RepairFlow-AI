package com.rubbas.repairflow.activities;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import com.rubbas.repairflow.R;
import java.util.List;

final class MovementAdapter extends RecyclerView.Adapter<MovementAdapter.Row> {
    private final List<String> records;
    MovementAdapter(List<String> records){this.records=records;}
    static final class Row extends RecyclerView.ViewHolder {
        final TextView label;
        Row(TextView label){super(label);this.label=label;}
    }
    @Override public Row onCreateViewHolder(ViewGroup parent,int type){
        return new Row((TextView)LayoutInflater.from(parent.getContext()).inflate(R.layout.row_movement,parent,false));
    }
    @Override public void onBindViewHolder(Row row,int position){row.label.setText(records.get(position));}
    @Override public int getItemCount(){return records.size();}
}
