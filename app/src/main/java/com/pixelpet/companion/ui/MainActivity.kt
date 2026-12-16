package com.pixelpet.companion.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.button.MaterialButton
import com.pixelpet.companion.R
import com.pixelpet.companion.engine.PetSpriteFrame
import com.pixelpet.companion.engine.ProceduralPetSpriteProvider
import com.pixelpet.companion.service.PetAccessibilityService
import com.pixelpet.companion.service.PetOverlayService
import com.pixelpet.companion.state.PetWorldState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Dark One UI setup & control dashboard guiding the user through Galaxy S25 Ultra / Android 17
 * permissions (Overlay, Notifications, Battery Optimization, Accessibility).
 */
class MainActivity : AppCompatActivity() {

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val previewSpriteProvider = ProceduralPetSpriteProvider()

    private lateinit var tvServiceBadge: TextView
    private lateinit var tvOverlayStatus: TextView
    private lateinit var tvNotificationStatus: TextView
    private lateinit var tvBatteryStatus: TextView
    private lateinit var tvAccessibilityStatus: TextView

    private lateinit var btnToggleService: MaterialButton
    private lateinit var btnTogglePause: MaterialButton

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        refreshDashboardStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureEdgeToEdge()
        setContentView(R.layout.activity_main)

        bindViews()
        setupPreviewAvatar()
        setupListeners()
        observeWorldState()
        handleTileLaunchIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleTileLaunchIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshDashboardStatus()
    }

    override fun onDestroy() {
        uiScope.cancel()
        previewSpriteProvider.release()
        super.onDestroy()
    }

    private fun configureEdgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }

    private fun bindViews() {
        val rootScrollView = findViewById<ScrollView>(R.id.rootScrollView)
        val baseStart = rootScrollView.paddingStart
        val baseTop = rootScrollView.paddingTop
        val baseEnd = rootScrollView.paddingEnd
        val baseBottom = rootScrollView.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(rootScrollView) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            view.setPaddingRelative(
                baseStart + bars.left,
                baseTop + bars.top,
                baseEnd + bars.right,
                baseBottom + bars.bottom,
            )
            insets
        }

        tvServiceBadge = findViewById(R.id.tvServiceBadge)
        tvOverlayStatus = findViewById(R.id.tvOverlayStatus)
        tvNotificationStatus = findViewById(R.id.tvNotificationStatus)
        tvBatteryStatus = findViewById(R.id.tvBatteryStatus)
        tvAccessibilityStatus = findViewById(R.id.tvAccessibilityStatus)
        btnToggleService = findViewById(R.id.btnToggleService)
        btnTogglePause = findViewById(R.id.btnTogglePause)
    }

    private fun setupPreviewAvatar() {
        val ivPetPreview = findViewById<ImageView>(R.id.ivPetPreview)
        val source = previewSpriteProvider.getBitmap(PetSpriteFrame.IDLE)
        val sizePx = (52 * resources.displayMetrics.density).toInt().coerceAtLeast(32)
        val scaled = Bitmap.createScaledBitmap(source, sizePx, sizePx, false)
        ivPetPreview.setImageBitmap(scaled)
    }

    private fun setupListeners() {
        findViewById<MaterialButton>(R.id.btnGrantOverlay).setOnClickListener {
            openOverlaySettings()
        }

        findViewById<MaterialButton>(R.id.btnGrantNotifications).setOnClickListener {
            requestNotificationPermission()
        }

        findViewById<MaterialButton>(R.id.btnGrantBattery).setOnClickListener {
            requestIgnoreBatteryOptimization()
        }

        findViewById<MaterialButton>(R.id.btnOpenAccessibility).setOnClickListener {
            launchSettingsIntent(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<MaterialButton>(R.id.btnOpenAppInfo).setOnClickListener {
            openAppDetailsSettings()
        }

        btnToggleService.setOnClickListener {
            if (PetWorldState.isServiceRunning.value) {
                stopService(Intent(this, PetOverlayService::class.java))
            } else {
                startPetServiceIfPermitted()
            }
        }

        btnTogglePause.setOnClickListener {
            if (PetWorldState.isServiceRunning.value) {
                PetWorldState.togglePaused()
            }
        }
    }

    private fun observeWorldState() {
        uiScope.launch {
            PetWorldState.isServiceRunning.collect {
                refreshServiceControls()
            }
        }

        uiScope.launch {
            PetWorldState.isPetPaused.collect {
                refreshServiceControls()
            }
        }

        uiScope.launch {
            PetWorldState.isAccessibilityConnected.collect {
                refreshDashboardStatus()
            }
        }
    }

    private fun handleTileLaunchIntent(launchIntent: Intent?) {
        val shouldStart = launchIntent?.getBooleanExtra(EXTRA_START_PET_ON_LAUNCH, false) == true
        if (!shouldStart) return
        launchIntent?.removeExtra(EXTRA_START_PET_ON_LAUNCH)
        if (Settings.canDrawOverlays(this) && !PetWorldState.isServiceRunning.value) {
            ContextCompat.startForegroundService(this, PetOverlayService.createStartIntent(this))
        }
    }

    private fun startPetServiceIfPermitted() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, R.string.toast_overlay_required, Toast.LENGTH_LONG).show()
            openOverlaySettings()
            return
        }
        ContextCompat.startForegroundService(this, PetOverlayService.createStartIntent(this))
    }

    private fun refreshDashboardStatus() {
        val hasOverlay = Settings.canDrawOverlays(this)
        updateStatusBadge(tvOverlayStatus, hasOverlay, isRequired = true)

        val hasNotifications = areNotificationsGranted()
        updateStatusBadge(tvNotificationStatus, hasNotifications, isRequired = true)

        val powerManager = getSystemService(PowerManager::class.java)
        val isUnrestrictedBattery = powerManager?.isIgnoringBatteryOptimizations(packageName) == true
        updateStatusBadge(tvBatteryStatus, isUnrestrictedBattery, isRequired = false)

        val hasAccessibility =
            PetWorldState.isAccessibilityConnected.value || isAccessibilityServiceEnabled()
        updateStatusBadge(tvAccessibilityStatus, hasAccessibility, isRequired = false)

        refreshServiceControls()
    }

    private fun refreshServiceControls() {
        val running = PetWorldState.isServiceRunning.value
        val paused = PetWorldState.isPetPaused.value

        when {
            !running -> {
                tvServiceBadge.text = getString(R.string.service_badge_stopped)
                tvServiceBadge.setBackgroundResource(R.drawable.bg_status_badge_missing)
                tvServiceBadge.setTextColor(getColor(R.color.status_missing))
                btnToggleService.text = getString(R.string.btn_start_pet)
                btnTogglePause.visibility = View.GONE
            }

            paused -> {
                tvServiceBadge.text = getString(R.string.service_badge_paused)
                tvServiceBadge.setBackgroundResource(R.drawable.bg_status_badge_paused)
                tvServiceBadge.setTextColor(getColor(R.color.status_paused))
                btnToggleService.text = getString(R.string.btn_stop_pet)
                btnTogglePause.visibility = View.VISIBLE
                btnTogglePause.text = getString(R.string.btn_resume_pet)
            }

            else -> {
                tvServiceBadge.text = getString(R.string.service_badge_running)
                tvServiceBadge.setBackgroundResource(R.drawable.bg_status_badge_ok)
                tvServiceBadge.setTextColor(getColor(R.color.status_ok))
                btnToggleService.text = getString(R.string.btn_stop_pet)
                btnTogglePause.visibility = View.VISIBLE
                btnTogglePause.text = getString(R.string.btn_pause_pet)
            }
        }
    }

    private fun updateStatusBadge(view: TextView, granted: Boolean, isRequired: Boolean) {
        if (granted) {
            view.text = getString(R.string.status_ok)
            view.setBackgroundResource(R.drawable.bg_status_badge_ok)
            view.setTextColor(getColor(R.color.status_ok))
        } else if (isRequired) {
            view.text = getString(R.string.status_missing)
            view.setBackgroundResource(R.drawable.bg_status_badge_missing)
            view.setTextColor(getColor(R.color.status_missing))
        } else {
            view.text = getString(R.string.status_optional)
            view.setBackgroundResource(R.drawable.bg_status_badge_paused)
            view.setTextColor(getColor(R.color.status_paused))
        }
    }

    private fun areNotificationsGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(this).areNotificationsEnabled()
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        val expected = ComponentName(this, PetAccessibilityService::class.java).flattenToString()
        val shortExpected = ComponentName(this, PetAccessibilityService::class.java).flattenToShortString()
        return enabled.split(':').any { entry ->
            entry.equals(expected, ignoreCase = true) ||
                entry.equals(shortExpected, ignoreCase = true)
        }
    }

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        if (!launchSettingsIntent(intent)) {
            launchSettingsIntent(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        val appNotifIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        if (!launchSettingsIntent(appNotifIntent)) {
            openAppDetailsSettings()
        }
    }

    @SuppressLint("BatteryLife")
    private fun requestIgnoreBatteryOptimization() {
        val powerManager = getSystemService(PowerManager::class.java)
        if (powerManager?.isIgnoringBatteryOptimizations(packageName) == true) {
            openAppDetailsSettings()
            return
        }
        val requestIntent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:$packageName"),
        )
        if (!launchSettingsIntent(requestIntent)) {
            launchSettingsIntent(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun openAppDetailsSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName"),
        )
        launchSettingsIntent(intent)
    }

    private fun launchSettingsIntent(intent: Intent): Boolean {
        return try {
            startActivity(intent)
            true
        } catch (_: Exception) {
            Toast.makeText(this, R.string.toast_settings_unavailable, Toast.LENGTH_SHORT).show()
            false
        }
    }

    companion object {
        private const val EXTRA_START_PET_ON_LAUNCH = "com.pixelpet.companion.extra.START_PET"

        fun createTileStartIntent(context: Context): Intent {
            return Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_START_PET_ON_LAUNCH, true)
        }
    }
}
