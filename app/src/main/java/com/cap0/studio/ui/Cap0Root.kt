package com.cap0.studio.ui

import com.cap0.studio.render.RenderLook

import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cap0.studio.render.SceneSpec
import com.cap0.studio.render.StudioController
import com.cap0.studio.render.StudioViewport
import com.cap0.studio.ui.components.BootOverlay
import com.cap0.studio.ui.components.Dock
import com.cap0.studio.ui.components.LocalHazeState
import com.cap0.studio.ui.components.MessageHost
import com.cap0.studio.ui.components.StudioBackdrop
import com.cap0.studio.ui.outsmart.OutsmartScreen
import com.cap0.studio.ui.scanner.ScannerScreen
import com.cap0.studio.ui.studio.LaundrySheet
import com.cap0.studio.ui.studio.SaveFitSheet
import com.cap0.studio.ui.studio.StudioHud
import com.cap0.studio.ui.theme.Cap0
import com.cap0.studio.ui.theme.Cap0Theme
import com.cap0.studio.ui.theme.themeProgress
import com.cap0.studio.ui.vault.VaultScreen
import com.cap0.studio.ui.wishlist.WishlistScreen
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun Cap0Root(vm: AppViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val tab by vm.tab.collectAsStateWithLifecycle()
    val booted by vm.booted.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val washCount by vm.washCount.collectAsStateWithLifecycle()
    val equipped by vm.equipped.collectAsStateWithLifecycle()
    val fit by vm.fit.collectAsStateWithLifecycle()
    val body by vm.body.collectAsStateWithLifecycle()
    val auto by vm.autoRotate.collectAsStateWithLifecycle()
    val controller = remember { StudioController() }
    val loaded by controller.loaded.collectAsState()
    val container = vm.c
    val scannerVm: ScannerViewModel = viewModel(factory = viewModelFactory { initializer { ScannerViewModel(container, vm) } })
    val wishVm: WishlistViewModel = viewModel(factory = viewModelFactory { initializer { WishlistViewModel(container, vm) } })
    val outsmartVm: OutsmartViewModel = viewModel(factory = viewModelFactory { initializer { OutsmartViewModel(container, vm) } })

    var showSave by remember { mutableStateOf(false) }
    val showSettings by vm.settingsOpen.collectAsStateWithLifecycle()
    val editingAvatar by vm.avatarEditor.collectAsStateWithLifecycle()
    var showLaundry by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf<Bitmap?>(null) }
    var bootTimeout by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(5000); bootTimeout = true }

    val panelReq by vm.panelRequest.collectAsStateWithLifecycle()
    var noHaze by remember { mutableStateOf(Diagnostics.isEmulator()) }
    val opaque by controller.opaqueMode.collectAsState()
    val surfaceMode by controller.surfaceMode.collectAsState()
    val diagScope = androidx.compose.runtime.rememberCoroutineScope()
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    LaunchedEffect(panelReq) {
        when (panelReq) {
            "nohaze" -> { noHaze = true; vm.panelRequest.value = null }
            "nopost" -> { controller.postProcessing = false; vm.panelRequest.value = null }
            "opaque" -> { controller.opaqueMode.value = true; vm.panelRequest.value = null }
            "surface" -> { controller.surfaceMode.value = true; vm.panelRequest.value = null }
            "snapshot" -> {
                vm.panelRequest.value = null
                diagScope.launch {
                    delay(2500)
                    Diagnostics.snapshot(appContext, controller.snapshot())
                }
            }
        }
    }

    LaunchedEffect(equipped, fit, body) { controller.update(SceneSpec(body = body, equipped = equipped, fit = fit)) }
    LaunchedEffect(auto) { controller.setAutoRotate(auto) }
    LaunchedEffect(Unit) { vm.equipEvents.collect { controller.pulse(it) } }
    LaunchedEffect(Unit) { vm.cameraEvents.collect { controller.preset(it.preset, it.focus, it.azimuth) } }
    LaunchedEffect(Unit) { vm.spinEvents.collect { controller.spin(it) } }

    Cap0Theme(style = settings.style, hapticsEnabled = settings.haptics) {
        val c = Cap0.colors
        val h = Cap0.haptics
        val themeT = themeProgress(settings.darkTheme)
        SideEffect { controller.themeDark = themeT; controller.look = RenderLook.of(settings.style) }
        val view = LocalView.current
        SideEffect {
            (view.context as? Activity)?.window?.let { w ->
                WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = !settings.darkTheme
                    isAppearanceLightNavigationBars = !settings.darkTheme
                }
            }
        }
        val haze = rememberHazeState()
        CompositionLocalProvider(LocalHazeState provides (if (noHaze) null else haze)) {
            Box(Modifier.fillMaxSize().background(c.canvas)) {
                Box(Modifier.fillMaxSize().then(if (noHaze) Modifier else Modifier.hazeSource(haze))) {
                    StudioBackdrop()
                    androidx.compose.runtime.key(opaque, surfaceMode) {
                        StudioViewport(controller, active = tab == Tab.STUDIO && booted, modifier = Modifier.fillMaxSize(), onDetent = { h.tick() })
                    }
                }
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                    label = "tabs",
                ) { t ->
                    when (t) {
                        Tab.STUDIO -> if (editingAvatar == null) StudioHud(
                            vm, controller,
                            onSaveFit = { diagScope.launch { snapshot = controller.snapshot(); showSave = true } },
                            onLaundry = { showLaundry = true },
                        )
                        Tab.SCANNER -> ScannerScreen(vm, scannerVm, active = tab == Tab.SCANNER)
                        Tab.WISHLIST -> WishlistScreen(vm, wishVm)
                        Tab.OUTSMART -> OutsmartScreen(vm, outsmartVm)
                        Tab.VAULT -> VaultScreen(vm)
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter)) {
                    MessageHost(message, onDismiss = { id, action -> vm.dismissMessage(id, action) })
                    Spacer(Modifier.height(6.dp))
                    if (editingAvatar == null) Dock(tab, washCount) { vm.setTab(it) }
                }
                BootOverlay(
                    visible = !((booted && loaded) || bootTimeout),
                    status = when {
                        !booted -> "MOUNTING CLOSET // ROOM"
                        !loaded -> "SPINNING UP FILAMENT // PBR"
                        else -> "READY"
                    },
                )
            }
        }
        if (showSave) SaveFitSheet(vm, snapshot, controller.camera.current.azimuth) { showSave = false }
        if (showLaundry) LaundrySheet(vm) { showLaundry = false }
        if (showSettings) SettingsSheet(vm, outsmartVm) { vm.settingsOpen.value = false }
        val avatarTab = editingAvatar
        androidx.compose.animation.AnimatedVisibility(
            visible = avatarTab != null,
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it / 3 },
            exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically { it / 3 },
        ) {
            val t = remember(avatarTab) { runCatching { com.cap0.studio.ui.studio.AvatarTab.valueOf(avatarTab ?: "FACE") }.getOrDefault(com.cap0.studio.ui.studio.AvatarTab.FACE) }
            com.cap0.studio.ui.studio.AvatarEditor(vm, t) { vm.avatarEditor.value = null }
        }
    }
}
