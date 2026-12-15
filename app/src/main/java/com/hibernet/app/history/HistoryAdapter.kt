package com.hibernet.app.history

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.hibernet.app.R
import com.hibernet.app.data.SessionRecord
import com.hibernet.app.databinding.ItemHistoryBinding
import com.hibernet.app.util.Formatters

/** Adapter RecyclerView untuk daftar riwayat sesi Ultra Mode. */
class HistoryAdapter(
    private var items: List<SessionRecord>
) : RecyclerView.Adapter<HistoryAdapter.ViewHolder>() {

    inner class ViewHolder(val binding: ItemHistoryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val record = items[position]
        val context = holder.binding.root.context

        holder.binding.textDate.text = Formatters.dateTime(record.startedAt)
        holder.binding.textDuration.text =
            context.getString(R.string.history_duration, Formatters.duration(record.durationMs))
        holder.binding.textBattery.text = context.getString(
            R.string.history_battery,
            Formatters.percent(record.startBattery),
            Formatters.percent(record.endBattery)
        )
        holder.binding.textDevices.text =
            context.getString(R.string.history_devices, record.maxClients)
    }

    override fun getItemCount(): Int = items.size

    fun submit(list: List<SessionRecord>) {
        items = list
        notifyDataSetChanged()
    }
}
