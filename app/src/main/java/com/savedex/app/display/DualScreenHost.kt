package com.savedex.app.display

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Presentation
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Point
import android.graphics.drawable.ColorDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.savedex.app.settings.AppSettings
import com.savedex.app.settings.ScreenMode

private const val SECONDARY_BACKGROUND_COLOR_INT = 0xFF0B6B4F.toInt()
private val SecondaryBackgroundColor = androidx.compose.ui.graphics.Color(0xFF0B6B4F)

@Composable
fun DualScreenHost(
    settings: AppSettings,
    primary: @Composable (DisplayLayout) -> Unit,
    secondary: @Composable (DisplayLayout) -> Unit,
    onKeyEvent: (KeyEvent) -> Boolean,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val parentCompositionContext = rememberCompositionContext()
    val currentOnKeyEvent by rememberUpdatedState(onKeyEvent)
    val currentPrimary by rememberUpdatedState(primary)
    val currentSecondary by rememberUpdatedState(secondary)
    val currentSettings by rememberUpdatedState(settings)

    val displayManager = remember(context) {
        context.applicationContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    }

    var displayRevision by remember { mutableIntStateOf(0) }
    var isStarted by remember {
        val initialOwner = activity?.window?.decorView?.findViewTreeLifecycleOwner()
            ?: (activity as? LifecycleOwner)
        val initialState = initialOwner?.lifecycle?.currentState ?: Lifecycle.State.STARTED
        mutableStateOf(initialState.isAtLeast(Lifecycle.State.STARTED))
    }
    var failedDisplayId by remember { mutableStateOf<Int?>(null) }
    // Own the active Presentation outside Compose's lifecycle so teardown is always safe.
    var activePresentation by remember { mutableStateOf<SecondaryPresentation?>(null) }
    val input = remember(activity) { activity?.let(::HardwareInput) }

    val lifecycleOwner = remember(activity) {
        activity?.window?.decorView?.findViewTreeLifecycleOwner()
            ?: (activity as? LifecycleOwner)
    }

    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner == null) return@DisposableEffect onDispose {}
        isStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    failedDisplayId = null
                    isStarted = true
                    displayRevision++
                }
                Lifecycle.Event.ON_STOP -> {
                    // Recomposition is paused while stopped, so dismiss from here.
                    isStarted = false
                    activePresentation?.safeDismiss()
                    activePresentation = null
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(displayManager) {
        if (displayManager == null) return@DisposableEffect onDispose {}
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {
                if (failedDisplayId == displayId) failedDisplayId = null
                displayRevision++
            }

            override fun onDisplayRemoved(displayId: Int) {
                if (failedDisplayId == displayId) failedDisplayId = null
                displayRevision++
            }

            override fun onDisplayChanged(displayId: Int) {
                if (failedDisplayId == displayId) failedDisplayId = null
                displayRevision++
            }
        }
        displayManager.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        onDispose {
            displayManager.unregisterDisplayListener(listener)
        }
    }

    SideEffect {
        input?.onKeyEvent = { event -> currentOnKeyEvent(event) }
        input?.presentationTarget = {
            activePresentation
                ?.takeIf { it.isShowing && !currentSettings.swapScreens }
                ?.window
        }
    }

    DisposableEffect(input) {
        val window = activity?.window ?: return@DisposableEffect onDispose {}
        val previous = window.callback
        if (input == null || previous == null) return@DisposableEffect onDispose {}
        // Reuse an earlier wrapper instead of stacking a second one on top of it.
        val wrapper = previous as? InputRoutingWindowCallback
            ?: InputRoutingWindowCallback(previous).also { window.callback = it }
        wrapper.input = input
        onDispose {
            input.releaseStick()
            wrapper.input = null
            if (window.callback === wrapper) window.callback = wrapper.delegate
        }
    }

    val hostDisplayId = remember(activity, displayRevision) {
        activity?.currentDisplayId() ?: Display.DEFAULT_DISPLAY
    }

    val selectedDisplay: Display? = remember(displayManager, hostDisplayId, displayRevision) {
        if (displayManager == null) {
            null
        } else {
            val allDisplays = runCatching { displayManager.displays }.getOrNull().orEmpty()
            val presentationCategoryIds = runCatching {
                displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
                    .map { it.displayId }
                    .toSet()
            }.getOrDefault(emptySet())
            val byId = allDisplays.associateBy { it.displayId }
            val candidates = allDisplays.map { it.toCandidate(it.displayId in presentationCategoryIds) }
            val winner = selectSecondaryDisplay(hostDisplayId, candidates)
            winner?.let { byId[it.displayId] }?.takeIf { runCatching { it.isValid }.getOrDefault(false) }
        }
    }

    val presentationFailed = selectedDisplay != null && failedDisplayId == selectedDisplay.displayId
    val layout = computeDisplayLayout(
        screenMode = settings.screenMode,
        hasSecondaryDisplay = selectedDisplay != null,
        presentationFailed = presentationFailed,
    )
    val shouldShowPresentation =
        layout.dual && isStarted && activity != null && selectedDisplay != null

    val currentLayout by rememberUpdatedState(layout)

    LaunchedEffect(
        shouldShowPresentation,
        selectedDisplay?.displayId,
        displayRevision,
        activity,
        parentCompositionContext,
    ) {
        val targetDisplay = selectedDisplay
        val hostActivity = activity
        val wantsDisplay = shouldShowPresentation && targetDisplay != null && hostActivity != null

        val existing = activePresentation
        if (!wantsDisplay) {
            if (existing != null) {
                activePresentation = null
                existing.safeDismiss()
            }
            return@LaunchedEffect
        }

        if (hostActivity.isFinishing || hostActivity.isDestroyed) {
            if (existing != null) {
                activePresentation = null
                existing.safeDismiss()
            }
            return@LaunchedEffect
        }

        if (existing != null && existing.display.displayId == targetDisplay.displayId && existing.isShowing) {
            existing.refreshDisplayInfo()
            return@LaunchedEffect
        }

        if (existing != null) {
            activePresentation = null
            existing.safeDismiss()
        }

        val hardwareInput = input ?: return@LaunchedEffect
        val presentation = createAndShowPresentation(
            activity = hostActivity,
            display = targetDisplay,
            parentCompositionContext = parentCompositionContext,
            input = hardwareInput,
            content = {
                val activeLayout = currentLayout
                if (currentSettings.swapScreens) {
                    currentPrimary(activeLayout)
                } else {
                    currentSecondary(activeLayout)
                }
            },
        )
        if (presentation != null) {
            activePresentation = presentation
            // The system dismisses a presentation whose display changes: re-evaluate then.
            presentation.setOnDismissListener { displayRevision++ }
        } else {
            failedDisplayId = targetDisplay.displayId
        }
    }

    SideEffect {
        val existing = activePresentation
        if (existing != null && existing.isShowing && selectedDisplay?.displayId == existing.display.displayId) {
            existing.refreshDisplayInfo()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activePresentation?.safeDismiss()
            activePresentation = null
        }
    }

    if (layout.dual && settings.swapScreens) {
        secondary(layout)
    } else {
        primary(layout)
    }
}

private fun createAndShowPresentation(
    activity: Activity,
    display: Display,
    parentCompositionContext: CompositionContext,
    input: HardwareInput,
    content: @Composable () -> Unit,
): SecondaryPresentation? {
    val presentation = try {
        SecondaryPresentation(
            activity = activity,
            display = display,
            parentCompositionContext = parentCompositionContext,
            input = input,
            content = content,
        )
    } catch (_: WindowManager.InvalidDisplayException) {
        return null
    } catch (_: WindowManager.BadTokenException) {
        return null
    } catch (_: IllegalArgumentException) {
        return null
    } catch (_: IllegalStateException) {
        return null
    }

    return try {
        presentation.show()
        presentation
    } catch (_: WindowManager.InvalidDisplayException) {
        presentation.safeDismiss()
        null
    } catch (_: WindowManager.BadTokenException) {
        presentation.safeDismiss()
        null
    } catch (_: IllegalArgumentException) {
        presentation.safeDismiss()
        null
    } catch (_: IllegalStateException) {
        presentation.safeDismiss()
        null
    }
}

// A Presentation has no predictive back of its own: its back presses go to the activity's dispatcher.
@SuppressLint("GestureBackNavigation")
private class SecondaryPresentation(
    private val activity: Activity,
    display: Display,
    private val parentCompositionContext: CompositionContext,
    private val input: HardwareInput,
    private val content: @Composable () -> Unit,
) : Presentation(activity, display) {

    private var composeView: ComposeView? = null
    private var backPressed = false

    private val backDispatcherOwner: OnBackPressedDispatcherOwner?
        get() = activity.window?.decorView?.findViewTreeOnBackPressedDispatcherOwner()
            ?: (activity as? OnBackPressedDispatcherOwner)

    private val displayConfigState = mutableStateOf(Configuration(context.resources.configuration))
    private val displayDensityState = mutableStateOf(context.toDisplayDensity())
    private val displayLayoutDirectionState = mutableStateOf(context.toLayoutDirection())

    init {
        setCancelable(false)
        setCanceledOnTouchOutside(false)
        // Request no title before any content view is installed.
        window?.requestFeature(Window.FEATURE_NO_TITLE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val hostDecor = activity.window?.decorView
        val presentationWindow = window

        if (presentationWindow != null) {
            presentationWindow.setBackgroundDrawable(ColorDrawable(SECONDARY_BACKGROUND_COLOR_INT))
            presentationWindow.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            @Suppress("DEPRECATION")
            presentationWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            presentationWindow.attributes = presentationWindow.attributes.apply {
                width = WindowManager.LayoutParams.MATCH_PARENT
                height = WindowManager.LayoutParams.MATCH_PARENT
                dimAmount = 0f
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            @Suppress("DEPRECATION")
            presentationWindow.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            presentationWindow.navigationBarColor = Color.TRANSPARENT

            WindowCompat.setDecorFitsSystemWindows(presentationWindow, false)
            installViewTreeOwners(presentationWindow.decorView, hostDecor)
            applyImmersiveSystemBars(presentationWindow)
        }

        val view = ComposeView(context).apply {
            // Unique ID avoids SaveableStateRegistry key collisions with the activity's ComposeView.
            id = View.generateViewId()
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setParentCompositionContext(parentCompositionContext)
            installViewTreeOwners(this, hostDecor)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setContent {
                val secondaryConfig by displayConfigState
                val secondaryDensity by displayDensityState
                val secondaryLayoutDirection by displayLayoutDirectionState

                CompositionLocalProvider(
                    LocalContext provides context,
                    LocalConfiguration provides secondaryConfig,
                    LocalDensity provides secondaryDensity,
                    LocalLayoutDirection provides secondaryLayoutDirection,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(SecondaryBackgroundColor),
                    ) {
                        content()
                    }
                }
            }
        }

        composeView = view
        setContentView(view)
        refreshDisplayInfo()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            window?.let(::applyImmersiveSystemBars)
        } else {
            input.releaseStick()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isGamepadKey(event.keyCode)) {
            input.handleKey(event)
            return true
        }
        if (input.onKeyEvent(event)) return true
        if (event.keyCode == KeyEvent.KEYCODE_BACK) return handleBackKeyEvent(event)
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        input.handleMotion(event) || super.dispatchGenericMotionEvent(event)

    @Deprecated("Deprecated in Dialog")
    override fun onBackPressed() {
        backDispatcherOwner?.onBackPressedDispatcher?.onBackPressed()
    }

    fun refreshDisplayInfo() {
        val displayContext = runCatching { context.createDisplayContext(display) }
            .getOrDefault(context)
        val newConfig = Configuration(displayContext.resources.configuration)
        val newDensity = displayContext.toDisplayDensity()
        val newDirection = displayContext.toLayoutDirection()

        if (displayConfigState.value != newConfig) {
            displayConfigState.value = newConfig
        }
        if (displayDensityState.value != newDensity) {
            displayDensityState.value = newDensity
        }
        if (displayLayoutDirectionState.value != newDirection) {
            displayLayoutDirectionState.value = newDirection
        }
    }

    fun safeDismiss() {
        runCatching { composeView?.disposeComposition() }
        composeView = null
        runCatching {
            if (isShowing) dismiss()
        }
    }

    private fun handleBackKeyEvent(event: KeyEvent): Boolean {
        // superDispatchKeyEvent reaches Compose without recursing into dispatchKeyEvent.
        val consumed = window?.superDispatchKeyEvent(event) ?: false
        if (event.action == KeyEvent.ACTION_DOWN) {
            backPressed = !consumed
        } else if (event.action == KeyEvent.ACTION_UP) {
            if (backPressed && !consumed && !event.isCanceled) {
                backDispatcherOwner?.onBackPressedDispatcher?.onBackPressed()
            }
            backPressed = false
        }
        // Always consume BACK so Dialog never dismisses the secondary display.
        return true
    }

    private fun installViewTreeOwners(target: View, hostDecor: View?) {
        val lifecycle = hostDecor?.findViewTreeLifecycleOwner() ?: (activity as? LifecycleOwner)
        val viewModelStore = hostDecor?.findViewTreeViewModelStoreOwner() ?: (activity as? ViewModelStoreOwner)
        val savedState = hostDecor?.findViewTreeSavedStateRegistryOwner() ?: (activity as? SavedStateRegistryOwner)
        val backOwner = hostDecor?.findViewTreeOnBackPressedDispatcherOwner() ?: (activity as? OnBackPressedDispatcherOwner)

        if (lifecycle != null) target.setViewTreeLifecycleOwner(lifecycle)
        if (viewModelStore != null) target.setViewTreeViewModelStoreOwner(viewModelStore)
        if (savedState != null) target.setViewTreeSavedStateRegistryOwner(savedState)
        if (backOwner != null) target.setViewTreeOnBackPressedDispatcherOwner(backOwner)
    }

    private fun applyImmersiveSystemBars(window: Window) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
    }
}

private class InputRoutingWindowCallback(
    val delegate: Window.Callback,
) : Window.Callback by delegate {
    /** Null once the host left composition; the wrapper then only passes events through. */
    var input: HardwareInput? = null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val router = input ?: return delegate.dispatchKeyEvent(event)
        if (isGamepadKey(event.keyCode)) {
            router.handleKey(event)
            return true
        }
        return router.onKeyEvent(event) || delegate.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        input?.handleMotion(event) == true || delegate.dispatchGenericMotionEvent(event)

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        if (!hasFocus) input?.releaseStick()
        delegate.onWindowFocusChanged(hasFocus)
    }

    // Java default methods are not covered by Kotlin delegation.
    override fun onProvideKeyboardShortcuts(
        data: MutableList<android.view.KeyboardShortcutGroup>?,
        menu: android.view.Menu?,
        deviceId: Int,
    ) {
        delegate.onProvideKeyboardShortcuts(data, menu, deviceId)
    }

    override fun onPointerCaptureChanged(hasCapture: Boolean) {
        delegate.onPointerCaptureChanged(hasCapture)
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private fun Activity.currentDisplayId(): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching { display?.displayId }.getOrNull() ?: Display.DEFAULT_DISPLAY
    } else {
        @Suppress("DEPRECATION")
        runCatching { windowManager?.defaultDisplay?.displayId }.getOrNull() ?: Display.DEFAULT_DISPLAY
    }
}

private fun Display.toCandidate(inPresentationCategory: Boolean): DisplayCandidate {
    val flags = runCatching { this.flags }.getOrDefault(0)
    val state = runCatching { this.state }.getOrDefault(Display.STATE_UNKNOWN)
    val valid = runCatching { this.isValid }.getOrDefault(false)
    val (width, height) = readPhysicalSize()
    return DisplayCandidate(
        displayId = displayId,
        isValid = valid,
        isPresentation = (flags and Display.FLAG_PRESENTATION) != 0,
        isPrivate = (flags and Display.FLAG_PRIVATE) != 0,
        isOff = state == Display.STATE_OFF,
        isOn = state == Display.STATE_ON,
        kind = DisplayKind.UNSPECIFIED,
        widthPx = width,
        heightPx = height,
        inPresentationCategory = inPresentationCategory,
    )
}

private fun Display.readPhysicalSize(): Pair<Int, Int> {
    val mode = runCatching { this.mode }.getOrNull()
    if (mode != null && mode.physicalWidth > 0 && mode.physicalHeight > 0) {
        return mode.physicalWidth to mode.physicalHeight
    }
    val point = Point()
    @Suppress("DEPRECATION")
    runCatching { getRealSize(point) }
    return point.x to point.y
}

private fun Context.toDisplayDensity(): Density {
    val metrics = resources.displayMetrics
    val density = metrics.density.takeIf { it.isFinite() && it > 0f } ?: 1f
    val fontScale = resources.configuration.fontScale.takeIf { it.isFinite() && it > 0f } ?: 1f
    return Density(density = density, fontScale = fontScale)
}

private fun Context.toLayoutDirection(): LayoutDirection =
    if (resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }
