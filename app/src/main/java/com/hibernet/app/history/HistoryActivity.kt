package com.hibernet.app.history

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import com.hibernet.app.data.HistoryStore
import com.hibernet.app.databinding.ActivityHistoryBinding

/** Halaman riwayat sesi Ultra Mode (data hanya tersimpan lokal). */
class HistoryActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHistoryBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHistoryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.recyclerHistory.layoutManager = LinearLayoutManager(this)
    }

    /** Riwayat dimuat ulang tiap kali halaman dibuka kembali agar data selalu terbaru. */
    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun reload() {
        val records = HistoryStore.load(this)
        binding.textEmpty.isVisible = records.isEmpty()
        binding.recyclerHistory.isVisible = records.isNotEmpty()
        binding.recyclerHistory.adapter = HistoryAdapter(records)
    }
}
