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
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.pixelpet.companion.R
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.SpriteRenderer
import com.pixelpet.companion.service.PetAccessibilityService
import com.pixelpet.companion.service.PetOverlayService
import com.pixelpet.companion.state.ActivityLevel
import com.pixelpet.companion.state.PetParkMode
import com.pixelpet.companion.state.PetPreferences
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.state.PetWorldState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Dark One UI setup & live-configuration dashboard for Galaxy S25 Ultra / Android 17
 * (permissions, live appearance/activity/touch/behavior settings, and overlay service control).
 */
class MainActivity : AppCompatActivity() {

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val previewSpriteProvider = SpriteRenderer()

    private lateinit var ivPetPreview: ImageView
    private lateinit var tvServiceBadge: TextView
    private lateinit var tvOverlayStatus: TextView
    private lateinit var tvNotificationStatus: TextView
    private lateinit var tvBatteryStatus: TextView
    private lateinit var tvAccessibilityStatus: TextView

    private lateinit var tvSizeValue: TextView
    private lateinit var tvOpacityValue: TextView
    private lateinit var sliderPetSize: Slider
    private lateinit var sliderPetOpacity: Slider
    private lateinit var toggleParkMode: MaterialButtonToggleGroup

    private lateinit var toggleActivityLevel: MaterialButtonToggleGroup
    private lateinit var switchTouchInteraction: MaterialSwitch
    private lateinit var switchAutoGhost: MaterialSwitch

    private lateinit var switchFreeRoam: MaterialSwitch
    private lateinit var switchKeyboardMode: MaterialSwitch
    private lateinit var switchMusicHeadphones: MaterialSwitch
    private lateinit var switchShakeReaction: MaterialSwitch
    private lateinit var switchNightMode: MaterialSwitch
    private lateinit var switchFullscreenAutoHide: MaterialSwitch
    private lateinit var switchMicroAndRareEvents: MaterialSwitch

    private lateinit var btnToggleService: MaterialButton
    private lateinit var btnTogglePause: MaterialButton

    private var currentSettings: PetSettings = PetSettings()
    private var isApplyingUiSettings: Boolean = false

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
        loadAndBindSettings()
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

        ivPetPreview = findViewById(R.id.ivPetPreview)
        tvServiceBadge = findViewById(R.id.tvServiceBadge)
        tvOverlayStatus = findViewById(R.id.tvOverlayStatus)
        tvNotificationStatus = findViewById(R.id.tvNotificationStatus)
        tvBatteryStatus = findViewById(R.id.tvBatteryStatus)
        tvAccessibilityStatus = findViewById(R.id.tvAccessibilityStatus)

        tvSizeValue = findViewById(R.id.tvSizeValue)
        tvOpacityValue = findViewById(R.id.tvOpacityValue)
        sliderPetSize = findViewById(R.id.sliderPetSize)
        sliderPetOpacity = findViewById(R.id.sliderPetOpacity)
        toggleParkMode = findViewById(R.id.toggleParkMode)

        toggleActivityLevel = findViewById(R.id.toggleActivityLevel)
        switchTouchInteraction = findViewById(R.id.switchTouchInteraction)
        switchAutoGhost = findViewById(R.id.switchAutoGhost)

        switchFreeRoam = findViewById(R.id.switchFreeRoam)
        switchKeyboardMode = findViewById(R.id.switchKeyboardMode)
        switchMusicHeadphones = findViewById(R.id.switchMusicHeadphones)
        switchShakeReaction = findViewById(R.id.switchShakeReaction)
        switchNightMode = findViewById(R.id.switchNightMode)
        switchFullscreenAutoHide = findViewById(R.id.switchFullscreenAutoHide)
        switchMicroAndRareEvents = findViewById(R.id.switchMicroAndRareEvents)

        btnToggleService = findViewById(R.id.btnToggleService)
        btnTogglePause = findViewById(R.id.btnTogglePause)
    }

    private fun setupPreviewAvatar() {
        val source = previewSpriteProvider.getBitmap(
            PetAppearance(pose = PetPose.IDLE, emotion = PetEmotion.IDLE),
        )
        val sizePx = (52 * resources.displayMetrics.density).toInt().coerceAtLeast(32)
        val scaled = Bitmap.createScaledBitmap(source, sizePx, sizePx, false)
        ivPetPreview.setImageBitmap(scaled)
    }

    private fun loadAndBindSettings() {
        currentSettings = PetPreferences.load(this)
        PetWorldState.updateSettings(currentSettings)
        applySettingsToControls(currentSettings)
    }

    private fun applySettingsToControls(settings: PetSettings) {
        isApplyingUiSettings = true
        try {
            val sizeDp = settings.clampedSizeDp
            val opacityPercent = settings.clampedOpacityPercent
            sliderPetSize.value = sizeDp.toFloat().coerceIn(sliderPetSize.valueFrom, sliderPetSize.valueTo)
            sliderPetOpacity.value = opacityPercent.toFloat().coerceIn(sliderPetOpacity.valueFrom, sliderPetOpacity.valueTo)

            val checkedParkId = when (settings.parkMode) {
                PetParkMode.ALTERNATING -> R.id.btnParkAlternating
                PetParkMode.CAMERA_ONLY -> R.id.btnParkCamera
                PetParkMode.SIDE_ONLY -> R.id.btnParkSide
            }
            toggleParkMode.check(checkedParkId)

            val checkedActivityId = when (settings.activityLevel) {
                ActivityLevel.CALM -> R.id.btnActivityCalm
                ActivityLevel.NORMAL -> R.id.btnActivityNormal
                ActivityLevel.HYPERACTIVE -> R.id.btnActivityHyperactive
            }
            toggleActivityLevel.check(checkedActivityId)

            switchTouchInteraction.isChecked = settings.touchInteractionEnabled
            switchAutoGhost.isChecked = settings.autoGhostEnabled
            switchFreeRoam.isChecked = settings.freeRoamEnabled
            switchKeyboardMode.isChecked = settings.keyboardModeEnabled
            switchMusicHeadphones.isChecked = settings.musicHeadphonesEnabled
            switchShakeReaction.isChecked = settings.shakeReactionEnabled
            switchNightMode.isChecked = settings.nightModeEnabled
            switchFullscreenAutoHide.isChecked = settings.fullscreenAutoHideEnabled
            switchMicroAndRareEvents.isChecked = settings.microAndRareEventsEnabled

            tvSizeValue.text = getString(R.string.format_pet_size_dp, sizeDp)
            tvOpacityValue.text = getString(R.string.format_pet_opacity_percent, opacityPercent)
            ivPetPreview.alpha = settings.baseAlpha
        } finally {
            isApplyingUiSettings = false
        }
    }

    private fun commitLiveSettings(updated: PetSettings) {
        val normalized = updated.normalized()
        currentSettings = normalized
        tvSizeValue.text = getString(R.string.format_pet_size_dp, normalized.sizeDp)
        tvOpacityValue.text = getString(R.string.format_pet_opacity_percent, normalized.opacityPercent)
        ivPetPreview.alpha = normalized.baseAlpha
        PetWorldState.updateSettings(normalized)
        PetPreferences.save(this, normalized)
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

        sliderPetSize.addOnChangeListener { _, value, _ ->
            if (isApplyingUiSettings) return@addOnChangeListener
            commitLiveSettings(currentSettings.copy(sizeDp = value.roundToInt()))
        }

        sliderPetOpacity.addOnChangeListener { _, value, _ ->
            if (isApplyingUiSettings) return@addOnChangeListener
            commitLiveSettings(currentSettings.copy(opacityPercent = value.roundToInt()))
        }

        toggleParkMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isApplyingUiSettings || !isChecked) return@addOnButtonCheckedListener
            val mode = when (checkedId) {
                R.id.btnParkCamera -> PetParkMode.CAMERA_ONLY
                R.id.btnParkSide -> PetParkMode.SIDE_ONLY
                else -> PetParkMode.ALTERNATING
            }
            commitLiveSettings(currentSettings.copy(parkMode = mode))
        }

        toggleActivityLevel.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isApplyingUiSettings || !isChecked) return@addOnButtonCheckedListener
            val level = when (checkedId) {
                R.id.btnActivityCalm -> ActivityLevel.CALM
                R.id.btnActivityHyperactive -> ActivityLevel.HYPERACTIVE
                else -> ActivityLevel.NORMAL
            }
            commitLiveSettings(currentSettings.copy(activityLevel = level))
        }

        switchTouchInteraction.setOnCheckedChangeListener { _, isChecked ->
            if (isApplyingUiSettings) return@setOnCheckedChangeListener
            commitLiveSettings(currentSettings.copy(touchInteractionEnabled = isChecked))
        }

        switchAutoGhost.setOnCheckedChangeListener { _, isChecked ->
            if (isApplyingUiSettings) return@setOnCheckedChangeListener
            commitLiveSettings(currentSettings.copy(autoGhostEnabled = isChecked))
        }

        switchFreeRoam.setOnCheckedChangeListener { _, isChecked ->
            if (isApplyingUiSettings) return@setOnCheckedChangeListener
            commitLiveSettings(currentSettings.copy(freeRoamEnabled = isChecked))
        }

        switchKeyboardMode.setOnCheckedChangeListener { _, isChecked ->
            if (isApplyingUiSettings) return@setOnCheckedChangeListener
            commitLiveSettings(currentSettings.copy(keyboardModeEnabled = isChecked))
        }

        switchMusicHeadphones.setOnCheckedChangeListener { _, isChecked ->
            if (isApplyingUiSettings) return@setOnCheckedChangeListener
            commitLiveSettings(currentSettings.copy(musicHeadphonesEnabled = isChecked))
        }

        switchShakeReaction.setOnCheckedChangeListener { _, isChecked ->
            if (isApplyingUiSettings) return@setOnCheckedChangeListener
            commitLiveSettings(currentSettings.copy(shakeReactionEnabled = isChecked))
        }

        switchNightMode.setOnCheckedChangeListener { _, isChecked ->
            if (isApplyingUiSettings) return@setOnCheckedChangeListener
            commitLiveSettings(currentSettings.copy(nightModeEnabled = isChecked))
        }

        switchFullscreenAutoHide.setOnCheckedChangeListener { _, isChecked ->
            if (isApplyingUiSettings) return@setOnCheckedChangeListener
            commitLiveSettings(currentSettings.copy(fullscreenAutoHideEnabled = isChecked))
        }

        switchMicroAndRareEvents.setOnCheckedChangeListener { _, isChecked ->
            if (isApplyingUiSettings) return@setOnCheckedChangeListener
            commitLiveSettings(currentSettings.copy(microAndRareEventsEnabled = isChecked))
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
