package com.dug.sun

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.Toolbar
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.lifecycleScope
import com.dug.sun.api.getErrorMessage
import com.google.android.material.navigation.NavigationView
import kotlinx.coroutines.launch
import android.graphics.Typeface
import android.util.Log
import com.google.firebase.BuildConfig

//Firebase Remote Confid

import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings

import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.ConfigUpdate
import com.google.firebase.remoteconfig.ConfigUpdateListener
import com.google.firebase.remoteconfig.FirebaseRemoteConfigException
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
class MainActivity : BaseActivity() {

    private lateinit var ivImage: ImageView
    private lateinit var overlayContainer: FrameLayout
    private lateinit var etText: EditText
    private lateinit var drawerLayout: DrawerLayout
    private lateinit var scaleGestureDetector: ScaleGestureDetector
    private var draggableTextBox: DraggableTextBox? = null

    private lateinit var tvUsername: TextView
    private lateinit var tvPlanStart: TextView
    private lateinit var tvPlanEnd: TextView


    private val selectMeterLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val resId = result.data?.getIntExtra("selected_meter_res_id", 0) ?: 0
            if (resId != 0) {
                ivImage.setImageResource(resId)
                ivImage.post { centerImage() }
            }
        }
    }

    enum class FilterPreset { NONE, WARM, COOL, VINTAGE }
    private var currentPreset = FilterPreset.NONE
    private var contrastValue = 1f
    private var scaleFactor = 1f
    private var initialScale = 1f
    private var lastTouchX = 0f
    private var lastTouchY = 0f

    private val imageMatrix = Matrix()

    @SuppressLint("MissingInflatedId")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setBackgroundDrawableResource(android.R.color.white)
        setContentView(R.layout.activity_main)

        setupStatusBar()
        setupToolbarAndDrawer()
        checkRemoteConfig()

        val statusBarSpacer = findViewById<View>(R.id.statusBarSpacer)
        val rootLayout = findViewById<View>(R.id.rootLayout)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.drawer_layout)) { _, insets ->
            val statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            val navigationBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            
            statusBarSpacer.layoutParams.height = statusBars.top
            statusBarSpacer.requestLayout()
            
            rootLayout.setPadding(0, 0, 0, navigationBars.bottom)
            insets
        }

        ivImage = findViewById(R.id.ivImage)
        overlayContainer = findViewById(R.id.overlayContainer)
        etText = findViewById(R.id.etText)

        val meterTypeface = try {
            Typeface.createFromAsset(assets, "fonts/ds_digi.ttf")
        } catch (e: Exception) {
            Log.e("FontLoad", "Failed to load meter font", e)
            Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        etText.typeface = meterTypeface
        setupPinchToZoom()

        ivImage.post { centerImage() }

        etText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                handleTextSync(s.toString())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        findViewById<SeekBar>(R.id.seekContrast).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                contrastValue = progress / 100f
                applyColorFilter()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        findViewById<SeekBar>(R.id.seekTextBlackness).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                draggableTextBox?.setTextBlackness(progress / 255f)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        findViewById<Button>(R.id.btnWarm).setOnClickListener { currentPreset = FilterPreset.WARM; applyColorFilter() }
        findViewById<Button>(R.id.btnCool).setOnClickListener { currentPreset = FilterPreset.COOL; applyColorFilter() }
        findViewById<Button>(R.id.btnHighContrast).setOnClickListener { contrastValue = 1.8f; applyColorFilter() }
        findViewById<Button>(R.id.btnVintage).setOnClickListener { currentPreset = FilterPreset.VINTAGE; applyColorFilter() }

        findViewById<Button>(R.id.btnZoomIn).setOnClickListener { zoom(1.2f) }
        findViewById<Button>(R.id.btnZoomOut).setOnClickListener { zoom(0.8f) }
    }
    private fun showExpirationDialog() {
        AlertDialog.Builder(this)
            .setTitle("Plan Expired")
            .setMessage("Your plan has expired. Please renew to continue using the app.")
            .setCancelable(false)
            .setPositiveButton("Exit") { _, _ ->
                finishAffinity()
            }
            .show()
    }



    private fun setupStatusBar() {
        window.statusBarColor = Color.parseColor("#471A72")
        // Ensure status bar icons are white
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            window.insetsController?.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        }
    }

    private fun setupToolbarAndDrawer() {
        val toolbar: Toolbar = findViewById(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)

        drawerLayout = findViewById(R.id.drawer_layout)
        val toggle = ActionBarDrawerToggle(
            this, drawerLayout, toolbar,
            R.string.navigation_drawer_open, R.string.navigation_drawer_close
        )
        toggle.drawerArrowDrawable.color = Color.WHITE
        drawerLayout.addDrawerListener(toggle)
        toggle.syncState()

        val navigationView: NavigationView = findViewById(R.id.nav_view)
        val headerView = navigationView.getHeaderView(0)
        tvUsername = headerView.findViewById(R.id.tvUsername)
        tvPlanStart = headerView.findViewById(R.id.tvPlanStart)
        tvPlanEnd = headerView.findViewById(R.id.tvPlanEnd)

        navigationView.setNavigationItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_select_meter -> {
                    selectMeterLauncher.launch(Intent(this, SelectMeterActivity::class.java))
                }
                R.id.nav_logout -> {

                }
            }
            drawerLayout.closeDrawer(GravityCompat.START)
            true
        }

        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.closeDrawer(GravityCompat.START)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun setupPinchToZoom() {
        scaleGestureDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val factor = detector.scaleFactor
                zoomAt(factor, detector.focusX, detector.focusY)
                return true
            }
        })

        overlayContainer.setOnTouchListener { v, event ->
            scaleGestureDetector.onTouchEvent(event)

            val action = event.actionMasked
            when (action) {
                MotionEvent.ACTION_DOWN -> {
                    // Touch is outside DraggableTextBox
                    draggableTextBox?.isHandleVisible = false
                    lastTouchX = event.x
                    lastTouchY = event.y
                }
                MotionEvent.ACTION_MOVE -> {
                    // Only pan if we are not scaling and have exactly one finger
                    if (!scaleGestureDetector.isInProgress && event.pointerCount == 1) {
                        val dx = event.x - lastTouchX
                        val dy = event.y - lastTouchY
                        imageMatrix.postTranslate(dx, dy)
                        ivImage.imageMatrix = imageMatrix
                    }

                    // Always update last touch position when moving with one finger
                    // to keep the next delta accurate.
                    if (event.pointerCount == 1) {
                        lastTouchX = event.x
                        lastTouchY = event.y
                    }
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    // When one finger is lifted, update lastTouchX/Y to the remaining finger's position
                    // to prevent jumping if panning resumes with the remaining finger.
                    val index = if (event.actionIndex == 0) 1 else 0
                    lastTouchX = event.getX(index)
                    lastTouchY = event.getY(index)
                }
                MotionEvent.ACTION_UP -> {
                    v.performClick()
                }
            }
            true
        }
    }

    private fun centerImage() {
        val drawable = ivImage.drawable ?: return
        val viewWidth = ivImage.width.toFloat()
        val viewHeight = ivImage.height.toFloat()
        val drawableWidth = drawable.intrinsicWidth.toFloat()
        val drawableHeight = drawable.intrinsicHeight.toFloat()

        val scale: Float = if (drawableWidth / drawableHeight > viewWidth / viewHeight) {
            viewWidth / drawableWidth
        } else {
            viewHeight / drawableHeight
        }

        imageMatrix.setScale(scale, scale)
        val postTranslateX = (viewWidth - drawableWidth * scale) / 2f
        val postTranslateY = (viewHeight - drawableHeight * scale) / 2f
        imageMatrix.postTranslate(postTranslateX, postTranslateY)
        ivImage.imageMatrix = imageMatrix
        initialScale = scale
        scaleFactor = scale
    }

    private fun zoom(factor: Float) {
        zoomAt(factor, ivImage.width / 2f, ivImage.height / 2f)
    }

    private fun zoomAt(factor: Float, focusX: Float, focusY: Float) {
        val nextScale = scaleFactor * factor
        val relativeScale = nextScale / initialScale
        if (relativeScale < 0.5f || relativeScale > 4.0f) return

        scaleFactor = nextScale
        imageMatrix.postScale(factor, factor, focusX, focusY)
        ivImage.imageMatrix = imageMatrix
    }

    private fun handleTextSync(text: String) {
        if (text.isEmpty()) {
            draggableTextBox?.visibility = View.GONE
        } else {
            if (draggableTextBox == null) {
                draggableTextBox = DraggableTextBox(this).apply {
                    val widthPx = resources.getDimensionPixelSize(com.intuit.sdp.R.dimen._150sdp)
                    val heightPx = resources.getDimensionPixelSize(com.intuit.sdp.R.dimen._45sdp)
                    val lp = FrameLayout.LayoutParams(widthPx, heightPx)
                    lp.leftMargin = (overlayContainer.width - widthPx) / 2
                    lp.topMargin = (overlayContainer.height - heightPx) / 2
                    layoutParams = lp
                }
                overlayContainer.addView(draggableTextBox)
            }
            draggableTextBox?.visibility = View.VISIBLE
            draggableTextBox?.isHandleVisible = true
            draggableTextBox?.setText(text)
            
            // Sync current blackness
            val blacknessProgress = findViewById<SeekBar>(R.id.seekTextBlackness).progress
            draggableTextBox?.setTextBlackness(blacknessProgress / 255f)
        }
    }

    private fun applyColorFilter() {
        val matrix = ColorMatrix()
        when (currentPreset) {
            FilterPreset.WARM -> matrix.postConcat(ColorMatrix(floatArrayOf(
                1.15f, 0f, 0f, 0f, 15f,
                0f, 1.05f, 0f, 0f, 5f,
                0f, 0f, 0.85f, 0f, -10f,
                0f, 0f, 0f, 1f, 0f
            )))
            FilterPreset.COOL -> matrix.postConcat(ColorMatrix(floatArrayOf(
                0.85f, 0f, 0f, 0f, -10f,
                0f, 0.95f, 0f, 0f, 0f,
                0f, 0f, 1.2f, 0f, 15f,
                0f, 0f, 0f, 1f, 0f
            )))
            FilterPreset.VINTAGE -> {
                matrix.postConcat(ColorMatrix(floatArrayOf(
                    0.9f, 0.1f, 0f, 0f, 10f,
                    0.1f, 0.8f, 0.1f, 0f, 10f,
                    0.1f, 0.1f, 0.6f, 0f, 10f,
                    0f, 0f, 0f, 1f, 0f
                )))
                matrix.postConcat(ColorMatrix().apply { setSaturation(0.6f) })
            }
            else -> {}
        }
        matrix.postConcat(contrastMatrix(contrastValue))
        ivImage.colorFilter = ColorMatrixColorFilter(matrix)
    }

    private fun contrastMatrix(contrast: Float): ColorMatrix {
        val translate = (1 - contrast) / 2f * 255f
        return ColorMatrix(floatArrayOf(
            contrast, 0f, 0f, 0f, translate,
            0f, contrast, 0f, 0f, translate,
            0f, 0f, contrast, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        ))
    }


    private fun checkRemoteConfig() {
        try {
            // 1. Double check initialization safety
            if (com.google.firebase.FirebaseApp.getApps(this).isEmpty()) {
                com.google.firebase.FirebaseApp.initializeApp(this)
            }
            if (com.google.firebase.FirebaseApp.getApps(this).isEmpty()) {
                Log.w("RemoteConfig", "FirebaseApp is not initialized.")
                return
            }

            val remoteConfig = Firebase.remoteConfig

            // 2. Set interval dynamically (0 for development, 3600 for production)
            val isDebug = BuildConfig.DEBUG
            val fetchInterval = if (isDebug) 0L else 3600L

            val configSettings = remoteConfigSettings {
                minimumFetchIntervalInSeconds = fetchInterval
            }
            remoteConfig.setConfigSettingsAsync(configSettings)

            // 3. Optional: Add local default fallback values
            val defaults = mapOf("is_active" to false)
            remoteConfig.setDefaultsAsync(defaults)

            // 4. Initial fetch and activate cycle
            remoteConfig.fetchAndActivate()
                .addOnCompleteListener(this) { task ->
                    if (isFinishing || isDestroyed) return@addOnCompleteListener
                    if (task.isSuccessful) {
                        val updated = task.result
                        Log.d("RemoteConfig", "Fetch successful. Applied updates: $updated")
                        processConfigValue(remoteConfig.getBoolean("is_active"))
                    } else {
                        Log.e("RemoteConfig", "Initial fetch failed", task.exception)
                    }
                }

            // 5. Add a Real-time listener to detect console updates instantly
            remoteConfig.addOnConfigUpdateListener(object : ConfigUpdateListener {
                override fun onUpdate(configUpdate: ConfigUpdate) {
                    Log.d("RemoteConfig", "Real-time update detected: ${configUpdate.updatedKeys}")
                    if (configUpdate.updatedKeys.contains("is_active")) {
                        remoteConfig.activate().addOnCompleteListener { task ->
                            if (isFinishing || isDestroyed) return@addOnCompleteListener
                            if (task.isSuccessful) {
                                processConfigValue(remoteConfig.getBoolean("is_active"))
                            }
                        }
                    }
                }

                override fun onError(error: FirebaseRemoteConfigException) {
                    Log.e("RemoteConfig", "Real-time listener error", error)
                }
            })

        } catch (e: Exception) {
            Log.e("RemoteConfig", "Firebase RemoteConfig error: ${e.message}", e)
        }
    }

    // 6. Extracted helper to process the value and avoid duplicate code
    private fun processConfigValue(isActive: Boolean) {
        Log.d("RemoteConfig", "isActive value: $isActive")
        if (isActive) {
            Log.d("RemoteConfig", "Status is Active!")
        } else {
            Log.d("RemoteConfig", "Status is Inactive!")
            showExpirationDialog()
        }
    }


}