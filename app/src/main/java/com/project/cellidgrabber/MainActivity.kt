package com.project.cellidgrabber

import android.Manifest
import android.graphics.Typeface
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider

class MainActivity : AppCompatActivity() {

    private lateinit var vm: CellScanViewModel
    private lateinit var table: TableLayout
    private lateinit var statusView: TextView
    private lateinit var startStopButton: Button

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (vm.hasPermissions()) vm.start() else statusView.setText(R.string.permissions_denied)
        }

    private val headers = listOf("", "SIM", "RAT", "MCC-MNC", "LAC/TAC", "CELL ID", "eNB-SEC", "PCI", "dBm", "×")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        vm = ViewModelProvider(this)[CellScanViewModel::class.java]
        table = findViewById(R.id.cellTowerTable)
        statusView = findViewById(R.id.content)
        startStopButton = findViewById(R.id.startStopButton)

        startStopButton.setOnClickListener {
            when {
                vm.scanning.value == true -> vm.stop()
                vm.hasPermissions() -> vm.start()
                else -> permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_PHONE_STATE,
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    )
                )
            }
        }
        findViewById<Button>(R.id.clearButton).setOnClickListener { vm.clear() }
        findViewById<Button>(R.id.saveButton).setOnClickListener { vm.export() }

        vm.status.observe(this) { statusView.text = it }
        vm.cells.observe(this) { render(it) }
        vm.scanning.observe(this) { on ->
            startStopButton.setText(if (on) R.string.stop else R.string.start)
            if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun onStop() {
        super.onStop()
        // Android does not allow cell scans from the background without extra permissions,
        // so logging stops when the app leaves the screen (rotation is fine).
        if (!isChangingConfigurations) vm.stop()
    }

    private fun render(cells: List<CellSummary>) {
        table.removeAllViews()
        table.addView(row(headers, bold = true))
        for (s in cells) {
            val o = s.last
            table.addView(
                row(
                    listOf(
                        if (o.serving) "★" else "",
                        if (o.simSlot == 0) "-" else o.simSlot.toString(),
                        o.rat,
                        if (o.mcc != null && o.mnc != null) "${o.mcc}-${o.mnc}" else "-",
                        o.area?.toString() ?: "-",
                        o.cellId?.toString() ?: "-",
                        if (o.enodeb != null) "${o.enodeb}-${o.sector}" else "-",
                        o.pci?.toString() ?: "-",
                        o.dbm?.toString() ?: "-",
                        s.samples.toString(),
                    ),
                    bold = o.serving,
                )
            )
        }
    }

    private fun row(values: List<String>, bold: Boolean) = TableRow(this).apply {
        values.forEach { v ->
            addView(TextView(this@MainActivity).apply {
                text = v
                setBackgroundResource(R.drawable.cell_border)
                setPadding(12, 8, 12, 8)
                if (bold) setTypeface(typeface, Typeface.BOLD)
            })
        }
    }
}
