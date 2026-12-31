package com.example.trackerapp

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.trackerapp.databinding.ActivityMainBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var stepPrefs: StepPrefs
    private var sensorManager: SensorManager? = null
    private var stepCounterSensor: Sensor? = null

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            hideStatusCard()
            registerStepSensor()
        } else {
            showPermissionWarning()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        stepPrefs = StepPrefs(this)
        sensorManager = getSystemService(SENSOR_SERVICE) as? SensorManager
        stepCounterSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

        binding.btnGrantPermission.setOnClickListener {
            requestActivityPermission()
        }

        binding.btnChangeHeight.setOnClickListener {
            showHeightDialog()
        }

        binding.btnTripToggle.setOnClickListener {
            if (stepPrefs.isTripActive()) {
                stepPrefs.stopTrip()
            } else {
                stepPrefs.startTrip()
            }
            renderTripUi()
        }

        renderAll()
        checkSensorAndPermission()
    }

    override fun onResume() {
        super.onResume()
        renderAll()
        if (hasActivityPermission() && stepCounterSensor != null) {
            registerStepSensor()
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
    }

    private fun checkSensorAndPermission() {
        if (stepCounterSensor == null) {
            binding.cardStatus.visibility = View.VISIBLE
            binding.tvStatusMessage.text = getString(R.string.sensor_unavailable)
            binding.btnGrantPermission.visibility = View.GONE
            return
        }

        if (hasActivityPermission()) {
            hideStatusCard()
            registerStepSensor()
        } else {
            showPermissionWarning()
            requestActivityPermission()
        }
    }

    private fun hasActivityPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACTIVITY_RECOGNITION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestActivityPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            requestPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        }
    }

    private fun registerStepSensor() {
        val sensor = stepCounterSensor ?: return
        sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    private fun showPermissionWarning() {
        binding.cardStatus.visibility = View.VISIBLE
        binding.tvStatusMessage.text = getString(R.string.permission_needed)
        binding.btnGrantPermission.visibility = View.VISIBLE
    }

    private fun hideStatusCard() {
        binding.cardStatus.visibility = View.GONE
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_STEP_COUNTER) return
        val totalSinceBoot = event.values.firstOrNull()?.toLong() ?: return
        stepPrefs.recordTotalSinceBoot(totalSinceBoot)
        renderAll()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Not needed for step counter
    }

    private fun renderAll() {
        renderHeightUi()
        renderTodayUi(stepPrefs.getTodaySteps())
        renderTripUi()
        renderHistoryUi()
    }

    private fun renderHeightUi() {
        binding.tvHeightInfo.text = getString(
            R.string.height_format,
            stepPrefs.getHeightFeet(),
            stepPrefs.getHeightInches(),
            stepPrefs.getStrideMeters()
        )
    }

    private fun showHeightDialog() {
        val density = resources.displayMetrics.density
        val pad = (20 * density).toInt()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (8 * density).toInt(), pad, 0)
        }

        val etFeet = EditText(this).apply {
            hint = getString(R.string.feet_hint)
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(stepPrefs.getHeightFeet().toString())
        }
        val etInches = EditText(this).apply {
            hint = getString(R.string.inches_hint)
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(stepPrefs.getHeightInches().toString())
        }

        container.addView(etFeet)
        container.addView(etInches)

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.set_height_title)
            .setView(container)
            .setPositiveButton(R.string.save) { _, _ ->
                val feet = (etFeet.text.toString().toIntOrNull() ?: 5).coerceIn(3, 8)
                val inches = (etInches.text.toString().toIntOrNull() ?: 6).coerceIn(0, 11)
                stepPrefs.setHeight(feet, inches)
                renderAll()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun renderTodayUi(steps: Long) {
        binding.tvTodaySteps.text = formatSteps(steps)
        binding.tvTodayDistance.text = formatDistanceKm(steps)
    }

    private fun renderTripUi() {
        val active = stepPrefs.isTripActive()
        val tripSteps = stepPrefs.getTripSteps()

        binding.tvTripSteps.text = "${formatSteps(tripSteps)} steps"
        binding.tvTripDistance.text = formatDistanceKm(tripSteps)

        if (active) {
            binding.tvTripState.text = getString(R.string.trip_tracking)
            binding.btnTripToggle.text = getString(R.string.stop_trip)
            binding.btnTripToggle.setBackgroundColor(
                ContextCompat.getColor(this, R.color.danger)
            )
        } else {
            binding.tvTripState.text = if (stepPrefs.hasCompletedTrip()) {
                getString(R.string.trip_last)
            } else {
                getString(R.string.trip_ready)
            }
            binding.btnTripToggle.text = getString(R.string.start_trip)
            binding.btnTripToggle.setBackgroundColor(
                ContextCompat.getColor(this, R.color.primary)
            )
        }
    }

    private fun renderHistoryUi() {
        val records = stepPrefs.getHistory()
        val container = binding.historyContainer
        container.removeAllViews()

        if (records.isEmpty()) {
            val emptyView = TextView(this).apply {
                text = getString(R.string.history_empty)
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
                textSize = 14f
            }
            container.addView(emptyView)
            return
        }

        val inflater = LayoutInflater.from(this)
        val inputFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val displayFmt = SimpleDateFormat("MMM dd, yyyy", Locale.US)

        for (record in records) {
            val row = inflater.inflate(R.layout.item_history, container, false)
            val tvDate = row.findViewById<TextView>(R.id.tvHistoryDate)
            val tvStats = row.findViewById<TextView>(R.id.tvHistoryStats)

            val formattedDate = try {
                val parsed = inputFmt.parse(record.date)
                if (parsed != null) displayFmt.format(parsed) else record.date
            } catch (_: Exception) {
                record.date
            }

            tvDate.text = formattedDate
            tvStats.text = "${formatSteps(record.steps)} steps · ${formatDistanceKm(record.steps)}"
            container.addView(row)
        }
    }

    private fun formatSteps(steps: Long): String =
        NumberFormat.getIntegerInstance(Locale.US).format(steps)

    private fun formatDistanceKm(steps: Long): String {
        val km = (steps * stepPrefs.getStrideMeters()) / 1000.0
        return String.format(Locale.US, "%.2f km", km)
    }
}
