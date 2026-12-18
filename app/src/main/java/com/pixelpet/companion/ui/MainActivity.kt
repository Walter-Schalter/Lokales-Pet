package com.pixelpet.companion.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.pixelpet.companion.R
import com.pixelpet.companion.engine.CameraSide
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.SpriteRenderer
import com.pixelpet.companion.service.PetAccessibilityService
import com.pixelpet.companion.service.PetOverlayService
import com.pixelpet.companion.state.ActivityLevel
import com.pixelpet.companion.state.PetPreferences
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.state.PetWorldState
import com.pixelpet.companion.triggers.OpenMeteoClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var preferences: PetPreferences
    private var currentSettings: PetSettings = PetSettings()
    private var isUpdatingUiFromState = false
    private var previewSpriteRenderer: SpriteRenderer? = null

    private lateinit var tvServiceBadge: TextView
    private lateinit var tvOverlayStatus: TextView
    private lateinit var tvNotificationStatus: TextView
    private lateinit var tvBatteryStatus: TextView
    private lateinit var tvAccessibilityStatus: TextView
    private lateinit var tvSizeValue: TextView
    private lateinit var tvOpacityValue: TextView
    private lateinit var tvRightZoneLimitValue: TextView
    private lateinit var tvWeatherStatus: TextView

    private lateinit var sliderPetSize: Slider
    private lateinit var sliderPetOpacity: Slider
    private lateinit var sliderRightZoneLimit: Slider
    private lateinit var sliderLeftZoneStart: Slider
    private lateinit var tvLeftZoneStartValue: TextView
    private lateinit var toggleCameraSide: MaterialButtonToggleGroup
    private lateinit var toggleActivityLevel: MaterialButtonToggleGroup

    private lateinit var switchTouchInteraction: MaterialSwitch
    private lateinit var switchHomebaseTriggers: MaterialSwitch
    private lateinit var switchKeyboardMode: MaterialSwitch
    private lateinit var switchMusicHeadphones: MaterialSwitch
    private lateinit var switchShakeReaction: MaterialSwitch
    private lateinit var switchNightMode: MaterialSwitch
    private lateinit var switchFullscreenAutoHide: MaterialSwitch
    private lateinit var switchPortraitPopcorn: MaterialSwitch
    private lateinit var switchMicroAndRareEvents: MaterialSwitch
    private lateinit var switchLiveWeather: MaterialSwitch

    private lateinit var etWeatherCity: EditText
    private lateinit var btnSaveWeatherCity: MaterialButton
    private lateinit var btnToggleService: MaterialButton
    private lateinit var btnTogglePause: MaterialButton
    private lateinit var wardrobeSection: WardrobeSection

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            refreshPermissionBadges()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        preferences = PetPreferences(this)
        currentSettings = preferences.loadSettings()
        PetWorldState.updateSettings(currentSettings)

        bindViews()
        setupEdgeToEdgePadding()
        renderHeaderPreview()
        bindPermissionButtons()
        bindSettingsListeners()
        bindWardrobe()
        bindServiceControls()
        applySettingsToUi(currentSettings)
        observeRuntimeStates()

        handleTileLaunchIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleTileLaunchIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        currentSettings = preferences.loadSettings()
        PetWorldState.updateSettings(currentSettings)
        applySettingsToUi(currentSettings)
        refreshPermissionBadges()
        updateServiceControlButtons(
            isRunning = PetWorldState.overlayRunning.value,
            isPaused = PetWorldState.paused.value
        )
    }

    private fun leftStartFromSlider(value: Float): Float =
        (value.toInt() / 100f).coerceIn(PetSettings.MIN_LEFT_ZONE_START, PetSettings.MAX_LEFT_ZONE_START)

    override fun onPause() {
        super.onPause()
        PetWorldState.updateZoneCalibration(
            isDragging = false,
            rightLimitPercent = currentSettings.rightZoneLimitPercent,
            uptimeMs = SystemClock.uptimeMillis(),
            leftStartPercent = currentSettings.leftZoneStartPercent
        )
    }

    override fun onDestroy() {
        previewSpriteRenderer?.release()
        previewSpriteRenderer = null
        super.onDestroy()
    }

    private fun bindViews() {
        tvServiceBadge = findViewById(R.id.tvServiceBadge)
        tvOverlayStatus = findViewById(R.id.tvOverlayStatus)
        tvNotificationStatus = findViewById(R.id.tvNotificationStatus)
        tvBatteryStatus = findViewById(R.id.tvBatteryStatus)
        tvAccessibilityStatus = findViewById(R.id.tvAccessibilityStatus)
        tvSizeValue = findViewById(R.id.tvSizeValue)
        tvOpacityValue = findViewById(R.id.tvOpacityValue)
        tvRightZoneLimitValue = findViewById(R.id.tvRightZoneLimitValue)

        sliderPetSize = findViewById(R.id.sliderPetSize)
        sliderPetOpacity = findViewById(R.id.sliderPetOpacity)
        sliderRightZoneLimit = findViewById(R.id.sliderRightZoneLimit)
        sliderLeftZoneStart = findViewById(R.id.sliderLeftZoneStart)
        tvLeftZoneStartValue = findViewById(R.id.tvLeftZoneStartValue)
        toggleCameraSide = findViewById(R.id.toggleCameraSide)
        toggleActivityLevel = findViewById(R.id.toggleActivityLevel)

        switchTouchInteraction = findViewById(R.id.switchTouchInteraction)
        switchHomebaseTriggers = findViewById(R.id.switchHomebaseTriggers)
        switchKeyboardMode = findViewById(R.id.switchKeyboardMode)
        switchMusicHeadphones = findViewById(R.id.switchMusicHeadphones)
        switchShakeReaction = findViewById(R.id.switchShakeReaction)
        switchNightMode = findViewById(R.id.switchNightMode)
        switchFullscreenAutoHide = findViewById(R.id.switchFullscreenAutoHide)
        switchPortraitPopcorn = findViewById(R.id.switchPortraitPopcorn)
        switchMicroAndRareEvents = findViewById(R.id.switchMicroAndRareEvents)
        switchLiveWeather = findViewById(R.id.switchLiveWeather)
        etWeatherCity = findViewById(R.id.etWeatherCity)
        btnSaveWeatherCity = findViewById(R.id.btnSaveWeatherCity)
        tvWeatherStatus = findViewById(R.id.tvWeatherStatus)

        btnToggleService = findViewById(R.id.btnToggleService)
        btnTogglePause = findViewById(R.id.btnTogglePause)
    }

    private fun bindWardrobe() {
        val renderer = previewSpriteRenderer ?: SpriteRenderer().also { previewSpriteRenderer = it }
        wardrobeSection = WardrobeSection(
            previewView = findViewById(R.id.ivWardrobePreview),
            chooseButton = findViewById(R.id.btnChooseOutfit),
            holidaySwitch = findViewById(R.id.switchWardrobeHoliday),
            renderer = renderer,
            currentSettings = { currentSettings },
            persist = ::persistUpdatedSettings
        )
        wardrobeSection.bind()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                PetWorldState.liveStatus.collect { status ->
                    wardrobeSection.onWornOutfitChanged(status.outfit)
                }
            }
        }
    }

    private fun setupEdgeToEdgePadding() {
        val scrollView = findViewById<ScrollView>(R.id.rootScrollView)
        val initialTop = scrollView.paddingTop
        val initialBottom = scrollView.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(scrollView) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(
                top = initialTop + bars.top,
                bottom = initialBottom + bars.bottom
            )
            insets
        }
    }

    private fun renderHeaderPreview() {
        val ivPreview = findViewById<ImageView>(R.id.ivPetPreview)
        val renderer = SpriteRenderer().also { previewSpriteRenderer = it }
        val base = renderer.getBitmap(
            PetAppearance(pose = PetPose.IDLE, emotion = PetEmotion.HAPPY)
        )
        val scaled = Bitmap.createScaledBitmap(base, 144, 144, false)
        ivPreview.setImageBitmap(scaled)
    }

    private fun bindPermissionButtons() {
        findViewById<MaterialButton>(R.id.btnGrantOverlay).setOnClickListener {
            openOverlaySettings()
        }
        findViewById<MaterialButton>(R.id.btnGrantNotifications).setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                refreshPermissionBadges()
            }
        }
        findViewById<MaterialButton>(R.id.btnGrantBattery).setOnClickListener {
            openBatteryOptimizationSettings()
        }
        findViewById<MaterialButton>(R.id.btnOpenAccessibility).setOnClickListener {
            openSettingsIntent(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<MaterialButton>(R.id.btnOpenAppInfo).setOnClickListener {
            openSettingsIntent(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
            )
        }
    }

    private fun bindSettingsListeners() {
        sliderPetSize.addOnChangeListener { _, value, fromUser ->
            if (!fromUser || isUpdatingUiFromState) return@addOnChangeListener
            val dp = value.toInt().coerceIn(PetSettings.MIN_SIZE_DP, PetSettings.MAX_SIZE_DP)
            tvSizeValue.text = getString(R.string.format_pet_size_dp, dp)
            persistUpdatedSettings(currentSettings.copy(sizeDp = dp))
        }

        sliderPetOpacity.addOnChangeListener { _, value, fromUser ->
            if (!fromUser || isUpdatingUiFromState) return@addOnChangeListener
            val pct = value.toInt()
                .coerceIn(PetSettings.MIN_OPACITY_PERCENT, PetSettings.MAX_OPACITY_PERCENT)
            tvOpacityValue.text = getString(R.string.format_pet_opacity_percent, pct)
            persistUpdatedSettings(currentSettings.copy(opacityPercent = pct))
        }

        sliderRightZoneLimit.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) {
                val pctFloat = (slider.value / 100f).coerceIn(
                    PetSettings.MIN_RIGHT_ZONE_LIMIT,
                    PetSettings.MAX_RIGHT_ZONE_LIMIT
                )
                PetWorldState.updateZoneCalibration(
                    isDragging = true,
                    rightLimitPercent = pctFloat,
                    uptimeMs = SystemClock.uptimeMillis(),
                    leftStartPercent = currentSettings.leftZoneStartPercent
                )
            }

            override fun onStopTrackingTouch(slider: Slider) {
                val pctFloat = (slider.value / 100f).coerceIn(
                    PetSettings.MIN_RIGHT_ZONE_LIMIT,
                    PetSettings.MAX_RIGHT_ZONE_LIMIT
                )
                PetWorldState.updateZoneCalibration(
                    isDragging = false,
                    rightLimitPercent = pctFloat,
                    uptimeMs = SystemClock.uptimeMillis(),
                    leftStartPercent = currentSettings.leftZoneStartPercent
                )
            }
        })

        sliderRightZoneLimit.addOnChangeListener { _, value, fromUser ->
            if (!fromUser || isUpdatingUiFromState) return@addOnChangeListener
            val pctInt = value.toInt().coerceIn(50, 85)
            val pctFloat = (pctInt / 100f).coerceIn(
                PetSettings.MIN_RIGHT_ZONE_LIMIT,
                PetSettings.MAX_RIGHT_ZONE_LIMIT
            )
            tvRightZoneLimitValue.text = getString(R.string.format_right_zone_limit_percent, pctInt)
            persistUpdatedSettings(currentSettings.copy(rightZoneLimitPercent = pctFloat))
            PetWorldState.updateZoneCalibration(
                isDragging = true,
                rightLimitPercent = pctFloat,
                uptimeMs = SystemClock.uptimeMillis(),
                leftStartPercent = currentSettings.leftZoneStartPercent
            )
        }

        sliderLeftZoneStart.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) {
                PetWorldState.updateZoneCalibration(
                    isDragging = true,
                    rightLimitPercent = currentSettings.rightZoneLimitPercent,
                    uptimeMs = SystemClock.uptimeMillis(),
                    leftStartPercent = leftStartFromSlider(slider.value)
                )
            }

            override fun onStopTrackingTouch(slider: Slider) {
                PetWorldState.updateZoneCalibration(
                    isDragging = false,
                    rightLimitPercent = currentSettings.rightZoneLimitPercent,
                    uptimeMs = SystemClock.uptimeMillis(),
                    leftStartPercent = leftStartFromSlider(slider.value)
                )
            }
        })

        sliderLeftZoneStart.addOnChangeListener { _, value, fromUser ->
            if (!fromUser || isUpdatingUiFromState) return@addOnChangeListener
            val pctFloat = leftStartFromSlider(value)
            tvLeftZoneStartValue.text =
                getString(R.string.format_right_zone_limit_percent, kotlin.math.round(pctFloat * 100f).toInt())
            persistUpdatedSettings(currentSettings.copy(leftZoneStartPercent = pctFloat))
            PetWorldState.updateZoneCalibration(
                isDragging = true,
                rightLimitPercent = currentSettings.rightZoneLimitPercent,
                uptimeMs = SystemClock.uptimeMillis(),
                leftStartPercent = pctFloat
            )
        }

        toggleCameraSide.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || isUpdatingUiFromState) return@addOnButtonCheckedListener
            val side = when (checkedId) {
                R.id.btnCameraLeft -> CameraSide.LEFT
                else -> CameraSide.RIGHT
            }
            persistUpdatedSettings(currentSettings.copy(cameraSide = side))
        }

        toggleActivityLevel.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || isUpdatingUiFromState) return@addOnButtonCheckedListener
            val level = when (checkedId) {
                R.id.btnActivityCalm -> ActivityLevel.CALM
                R.id.btnActivityHyperactive -> ActivityLevel.HYPERACTIVE
                else -> ActivityLevel.NORMAL
            }
            persistUpdatedSettings(currentSettings.copy(activityLevel = level))
        }

        switchTouchInteraction.setOnCheckedChangeListener { _, isChecked ->
            if (!isUpdatingUiFromState) {
                persistUpdatedSettings(currentSettings.copy(touchInteractionEnabled = isChecked))
            }
        }
        switchHomebaseTriggers.setOnCheckedChangeListener { _, isChecked ->
            if (!isUpdatingUiFromState) {
                persistUpdatedSettings(currentSettings.copy(homebaseTriggersEnabled = isChecked))
            }
        }
        switchKeyboardMode.setOnCheckedChangeListener { _, isChecked ->
            if (!isUpdatingUiFromState) {
                persistUpdatedSettings(currentSettings.copy(keyboardModeEnabled = isChecked))
            }
        }
        switchMusicHeadphones.setOnCheckedChangeListener { _, isChecked ->
            if (!isUpdatingUiFromState) {
                persistUpdatedSettings(currentSettings.copy(musicHeadphonesEnabled = isChecked))
            }
        }
        switchShakeReaction.setOnCheckedChangeListener { _, isChecked ->
            if (!isUpdatingUiFromState) {
                persistUpdatedSettings(currentSettings.copy(shakeReactionEnabled = isChecked))
            }
        }
        switchNightMode.setOnCheckedChangeListener { _, isChecked ->
            if (!isUpdatingUiFromState) {
                persistUpdatedSettings(currentSettings.copy(nightModeEnabled = isChecked))
            }
        }
        switchFullscreenAutoHide.setOnCheckedChangeListener { _, isChecked ->
            if (!isUpdatingUiFromState) {
                persistUpdatedSettings(currentSettings.copy(fullscreenAutoHideEnabled = isChecked))
            }
        }
        switchPortraitPopcorn.setOnCheckedChangeListener { _, isChecked ->
            if (!isUpdatingUiFromState) {
                persistUpdatedSettings(currentSettings.copy(portraitVideoPopcornEnabled = isChecked))
            }
        }
        switchMicroAndRareEvents.setOnCheckedChangeListener { _, isChecked ->
            if (!isUpdatingUiFromState) {
                persistUpdatedSettings(currentSettings.copy(microAndRareEventsEnabled = isChecked))
            }
        }
        switchLiveWeather.setOnCheckedChangeListener { _, isChecked ->
            if (!isUpdatingUiFromState) {
                val updated = currentSettings.copy(liveWeatherEnabled = isChecked)
                persistUpdatedSettings(updated)
                updateWeatherStatusText(updated)
            }
        }
        btnSaveWeatherCity.setOnClickListener {
            saveAndResolveWeatherCity()
        }
        etWeatherCity.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                saveAndResolveWeatherCity()
                true
            } else {
                false
            }
        }
    }

    private fun saveAndResolveWeatherCity() {
        val city = etWeatherCity.text?.toString()?.trim().orEmpty()
        if (city.isBlank()) {
            val cleared = currentSettings.copy(
                weatherCity = "",
                weatherLat = null,
                weatherLon = null,
                weatherResolvedLabel = "",
                liveWeatherEnabled = false
            )
            persistUpdatedSettings(cleared)
            applySettingsToUi(cleared)
            return
        }
        btnSaveWeatherCity.isEnabled = false
        tvWeatherStatus.text = getString(R.string.weather_status_searching)
        lifecycleScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                OpenMeteoClient.geocodeCity(city)
            }
            btnSaveWeatherCity.isEnabled = true
            if (resolved != null) {
                val updated = currentSettings.copy(
                    weatherCity = resolved.name,
                    weatherLat = resolved.latitude,
                    weatherLon = resolved.longitude,
                    weatherResolvedLabel = resolved.displayLabel(),
                    liveWeatherEnabled = true
                )
                persistUpdatedSettings(updated)
                applySettingsToUi(updated)
            } else {
                tvWeatherStatus.text = getString(R.string.weather_status_not_found)
            }
        }
    }

    private fun updateWeatherStatusText(settings: PetSettings) {
        val label = settings.weatherResolvedLabel.ifBlank { settings.weatherCity }
        tvWeatherStatus.text = when {
            settings.weatherLat == null || settings.weatherLon == null || label.isBlank() ->
                getString(R.string.weather_status_none)
            settings.liveWeatherEnabled ->
                getString(R.string.weather_status_active, label)
            else ->
                getString(R.string.weather_status_saved, label)
        }
    }

    private fun bindServiceControls() {
        btnToggleService.setOnClickListener {
            if (PetWorldState.overlayRunning.value) {
                startService(PetOverlayService.createStopIntent(this))
            } else {
                startOverlayIfAllowed()
            }
        }

        btnTogglePause.setOnClickListener {
            startForegroundServiceCompat(
                Intent(this, PetOverlayService::class.java).apply {
                    action = PetOverlayService.ACTION_TOGGLE_PET
                }
            )
        }
    }

    private fun canStartOverlayHost(): Boolean {
        val accActive = PetAccessibilityService.currentInstance() != null ||
            PetWorldState.accessibilityWorld.value.isAccessibilityConnected
        return accActive || Settings.canDrawOverlays(this)
    }

    private fun handleTileLaunchIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_START_FROM_TILE, false) == true) {
            if (canStartOverlayHost()) {
                startOverlayIfAllowed()
            } else {
                Toast.makeText(this, R.string.toast_overlay_required, Toast.LENGTH_SHORT).show()
                openOverlaySettings()
            }
        }
    }

    private fun startOverlayIfAllowed() {
        if (!canStartOverlayHost()) {
            Toast.makeText(this, R.string.toast_overlay_required, Toast.LENGTH_SHORT).show()
            openOverlaySettings()
            return
        }
        preferences.setPetPaused(false)
        PetWorldState.setPaused(false)
        startForegroundServiceCompat(PetOverlayService.createStartIntent(this))
    }

    private fun startForegroundServiceCompat(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun applySettingsToUi(settings: PetSettings) {
        isUpdatingUiFromState = true
        try {
            sliderPetSize.value = settings.sizeDp.toFloat()
            tvSizeValue.text = getString(R.string.format_pet_size_dp, settings.sizeDp)

            sliderPetOpacity.value = settings.opacityPercent.toFloat()
            tvOpacityValue.text =
                getString(R.string.format_pet_opacity_percent, settings.opacityPercent)

            val rightLimitPctInt = kotlin.math.round(
                settings.rightZoneLimitPercent.coerceIn(
                    PetSettings.MIN_RIGHT_ZONE_LIMIT,
                    PetSettings.MAX_RIGHT_ZONE_LIMIT
                ) * 100f
            ).toInt().coerceIn(50, 85)
            sliderRightZoneLimit.value = rightLimitPctInt.toFloat()
            tvRightZoneLimitValue.text =
                getString(R.string.format_right_zone_limit_percent, rightLimitPctInt)

            val leftStartPctInt = kotlin.math.round(
                settings.leftZoneStartPercent.coerceIn(
                    PetSettings.MIN_LEFT_ZONE_START,
                    PetSettings.MAX_LEFT_ZONE_START
                ) * 100f
            ).toInt()
            sliderLeftZoneStart.value = leftStartPctInt.toFloat()
            tvLeftZoneStartValue.text =
                getString(R.string.format_right_zone_limit_percent, leftStartPctInt)

            val cameraBtnId = when (settings.cameraSide) {
                CameraSide.LEFT -> R.id.btnCameraLeft
                CameraSide.RIGHT -> R.id.btnCameraRight
            }
            if (toggleCameraSide.checkedButtonId != cameraBtnId) {
                toggleCameraSide.check(cameraBtnId)
            }

            val activityBtnId = when (settings.activityLevel) {
                ActivityLevel.CALM -> R.id.btnActivityCalm
                ActivityLevel.NORMAL -> R.id.btnActivityNormal
                ActivityLevel.HYPERACTIVE -> R.id.btnActivityHyperactive
            }
            if (toggleActivityLevel.checkedButtonId != activityBtnId) {
                toggleActivityLevel.check(activityBtnId)
            }

            switchTouchInteraction.isChecked = settings.touchInteractionEnabled
            switchHomebaseTriggers.isChecked = settings.homebaseTriggersEnabled
            switchKeyboardMode.isChecked = settings.keyboardModeEnabled
            switchMusicHeadphones.isChecked = settings.musicHeadphonesEnabled
            switchShakeReaction.isChecked = settings.shakeReactionEnabled
            switchNightMode.isChecked = settings.nightModeEnabled
            switchFullscreenAutoHide.isChecked = settings.fullscreenAutoHideEnabled
            switchPortraitPopcorn.isChecked = settings.portraitVideoPopcornEnabled
            switchMicroAndRareEvents.isChecked = settings.microAndRareEventsEnabled
            switchLiveWeather.isChecked = settings.liveWeatherEnabled
            if (etWeatherCity.text?.toString().orEmpty() != settings.weatherCity) {
                etWeatherCity.setText(settings.weatherCity)
            }
            updateWeatherStatusText(settings)
            wardrobeSection.apply(settings)
        } finally {
            isUpdatingUiFromState = false
        }
    }

    private fun persistUpdatedSettings(updated: PetSettings) {
        currentSettings = updated
        preferences.saveSettings(updated)
        PetWorldState.updateSettings(updated)
    }

    private fun observeRuntimeStates() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    PetWorldState.overlayRunning,
                    PetWorldState.paused,
                    PetWorldState.accessibilityWorld
                ) { running, paused, world ->
                    Triple(running, paused, world.isAccessibilityConnected)
                }.collect { (running, paused, accConnected) ->
                    updateServiceControlButtons(running, paused)
                    val accOk = accConnected || isAccessibilityServiceEnabled()
                    updateBadge(
                        tvAccessibilityStatus,
                        ok = accOk,
                        optionalMissing = false
                    )
                    updateBadge(
                        tvOverlayStatus,
                        ok = Settings.canDrawOverlays(this@MainActivity),
                        optionalMissing = accOk
                    )
                }
            }
        }
    }

    private fun updateServiceControlButtons(isRunning: Boolean, isPaused: Boolean) {
        when {
            !isRunning -> {
                tvServiceBadge.text = getString(R.string.service_badge_stopped)
                tvServiceBadge.setBackgroundResource(R.drawable.bg_status_badge_missing)
                tvServiceBadge.setTextColor(getColor(R.color.status_missing))
                btnToggleService.text = getString(R.string.btn_start_pet)
                btnTogglePause.visibility = View.GONE
            }

            isPaused -> {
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

    private fun refreshPermissionBadges() {
        val accEnabled =
            PetAccessibilityService.currentInstance() != null ||
                PetWorldState.accessibilityWorld.value.isAccessibilityConnected ||
                isAccessibilityServiceEnabled()
        updateBadge(
            tvOverlayStatus,
            ok = Settings.canDrawOverlays(this),
            optionalMissing = accEnabled
        )

        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        updateBadge(tvNotificationStatus, ok = notifGranted, optionalMissing = true)

        val pm = getSystemService(PowerManager::class.java)
        val batteryExempt = pm?.isIgnoringBatteryOptimizations(packageName) == true
        updateBadge(tvBatteryStatus, ok = batteryExempt, optionalMissing = true)

        updateBadge(tvAccessibilityStatus, ok = accEnabled, optionalMissing = false)
    }

    private fun updateBadge(view: TextView, ok: Boolean, optionalMissing: Boolean) {
        when {
            ok -> {
                view.text = getString(R.string.status_ok)
                view.setBackgroundResource(R.drawable.bg_status_badge_ok)
                view.setTextColor(getColor(R.color.status_ok))
            }

            optionalMissing -> {
                view.text = getString(R.string.status_optional)
                view.setBackgroundResource(R.drawable.bg_status_badge_paused)
                view.setTextColor(getColor(R.color.status_paused))
            }

            else -> {
                view.text = getString(R.string.status_missing)
                view.setBackgroundResource(R.drawable.bg_status_badge_missing)
                view.setTextColor(getColor(R.color.status_missing))
            }
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expected = ComponentName(this, PetAccessibilityService::class.java).flattenToString()
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expected, ignoreCase = true)) return true
        }
        return false
    }

    private fun openOverlaySettings() {
        openSettingsIntent(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
        )
    }

    private fun openBatteryOptimizationSettings() {
        val direct = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:$packageName")
        )
        if (!openSettingsIntent(direct, showToastOnFail = false)) {
            openSettingsIntent(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun openSettingsIntent(intent: Intent, showToastOnFail: Boolean = true): Boolean {
        return runCatching {
            startActivity(intent)
            true
        }.getOrElse {
            if (showToastOnFail) {
                Toast.makeText(this, R.string.toast_settings_unavailable, Toast.LENGTH_SHORT).show()
            }
            false
        }
    }

    companion object {
        const val EXTRA_START_FROM_TILE = "extra_start_from_tile"

        fun createTileStartIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_START_FROM_TILE, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
    }
}
