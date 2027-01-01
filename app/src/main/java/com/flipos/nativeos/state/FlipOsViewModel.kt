package com.flipos.nativeos.state

import android.app.Activity
import android.app.Application
import android.graphics.Color as AndroidColor
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.flipos.nativeos.model.*
import com.flipos.nativeos.system.AndroidHardwareBridge
import com.flipos.nativeos.system.RustCoreBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

data class FlipOsUiState(
    val osMode: OsMode = OsMode.GAMING,
    val route: MainRoute = MainRoute.HOME,
    val previousRoute: MainRoute = MainRoute.HOME,
    val games: List<GameApp> = emptyList(),
    val scanningApps: Boolean = true,
    val focusedHomeIndex: Int = 0,
    val focusedLibraryIndex: Int = 0,
    val libraryTab: LibraryTab = LibraryTab.ALL,
    val librarySort: SortMode = SortMode.RECENT,
    val searchQuery: String = "",
    val searchOpen: Boolean = false,
    val selectedGamePkg: String? = null,
    val settingsCategory: SettingsCategory = SettingsCategory.GENERAL,
    val systemMenuOpen: Boolean = false,
    val quickAccessOpen: Boolean = false,
    val quickAccessTab: QuickAccessTab = QuickAccessTab.QUICK,
    val powerMenuOpen: Boolean = false,
    val sleeping: Boolean = false,
    val bootSplashVisible: Boolean = true,
    val settings: FlipSettings = FlipSettings(),
    val telemetry: LiveTelemetry = LiveTelemetry(),
    val hardwareProbe: HardwareProbe = HardwareProbe(),
    val battery: BatteryInfo = BatteryInfo(),
    val network: NetworkInfo = NetworkInfo(),
    val gamepad: GamepadDiagnosticState = GamepadDiagnosticState(),
    val hardwareMessage: String? = null,
    val toastMessage: String? = null,
    // Desktop Mode (KDE Plasma style) state
    val desktopWindows: List<DesktopWindowState> = emptyList(),
    val kickoffMenuOpen: Boolean = false,
    val desktopListing: DirListing = DirListing(),
    val terminalHistory: List<TerminalEntry> = listOf(
        TerminalEntry(
            command = "flipfetch",
            output = "Welcome to FlipOS Native Konsole (Rust + Linux sh). Tap a quick command or type below."
        )
    )
) {
    val selectedGame: GameApp?
        get() = games.firstOrNull { it.packageName == selectedGamePkg } ?: games.firstOrNull()

    val filteredLibraryGames: List<GameApp>
        get() {
            var list = when (libraryTab) {
                LibraryTab.ALL -> games
                LibraryTab.FAVORITES -> games.filter { it.favorite }
                LibraryTab.EMULATORS -> games.filter { it.category == AppCategory.EMULATOR }
                LibraryTab.STREAMING -> games.filter { it.category == AppCategory.STREAMING }
                LibraryTab.APPS -> games.filter { it.category == AppCategory.APP }
            }
            val q = searchQuery.trim().lowercase()
            if (q.isNotEmpty()) {
                list = list.filter {
                    it.title.lowercase().contains(q) ||
                        it.platform.lowercase().contains(q) ||
                        it.packageName.lowercase().contains(q)
                }
            }
            return when (librarySort) {
                SortMode.RECENT -> list.sortedByDescending { it.lastPlayedEpochMs }
                SortMode.ALPHA -> list.sortedBy { it.title.lowercase() }
                SortMode.PLAYTIME -> list.sortedByDescending { it.playtimeMinutes }
            }
        }
}

class FlipOsViewModel(application: Application) : AndroidViewModel(application) {

    val hardware = AndroidHardwareBridge(application)
    private var activityRef: WeakReference<Activity>? = null
    private var nextZIndex = 10

    private val initialSettings = hardware.loadSettings()
    private val _uiState = MutableStateFlow(
        FlipOsUiState(
            settings = initialSettings,
            bootSplashVisible = initialSettings.playBootSplash
        )
    )
    val uiState: StateFlow<FlipOsUiState> = _uiState.asStateFlow()

    init {
        refreshInstalledApps(silent = true)
        probeHardware(force = false)
        loadDirectory("/storage/emulated/0")
        startTelemetryLoops()
        if (initialSettings.playBootSplash) {
            viewModelScope.launch {
                delay(1650)
                _uiState.update { it.copy(bootSplashVisible = false) }
            }
        }
    }

    fun attachActivity(activity: Activity) {
        activityRef = WeakReference(activity)
        val s = _uiState.value.settings
        hardware.setWindowBrightness(activity, s.brightnessPercent)
        hardware.setOrientation(activity, s.forceLandscape)
    }

    private fun startTelemetryLoops() {
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                val tel = RustCoreBridge.readTelemetry()
                _uiState.update { it.copy(telemetry = tel) }
                delay(1500)
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                val bat = hardware.readBatteryInfo()
                val net = hardware.readNetworkInfo()
                _uiState.update { it.copy(battery = bat, network = net) }
                delay(4000)
            }
        }
    }

    fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
        viewModelScope.launch {
            delay(2800)
            _uiState.update { if (it.toastMessage == msg) it.copy(toastMessage = null) else it }
        }
    }

    fun dismissBootSplash() {
        _uiState.update { it.copy(bootSplashVisible = false) }
    }

    fun refreshInstalledApps(silent: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(scanningApps = true) }
            val apps = withContext(Dispatchers.IO) { hardware.scanInstalledApps() }
            _uiState.update {
                it.copy(
                    games = apps,
                    scanningApps = false,
                    focusedHomeIndex = it.focusedHomeIndex.coerceIn(0, (apps.size - 1).coerceAtLeast(0))
                )
            }
            if (!silent) showToast("Scanned ${apps.size} installed apps & games")
        }
    }

    fun probeHardware(force: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            val retroidPkg = hardware.findRetroidSettingsPackage()
            val probe = RustCoreBridge.probeHardware(force, retroidPkg)
            _uiState.update { it.copy(hardwareProbe = probe) }
            if (force) {
                withContext(Dispatchers.Main) {
                    showToast(
                        if (probe.hasRoot) "Root active · ${probe.fanNodes.size} fan, ${probe.ledNodes.size} LED nodes"
                        else "Stock unrooted Android detected"
                    )
                }
            }
        }
    }

    fun haptic(pattern: String = "nav") {
        val s = _uiState.value.settings
        hardware.triggerHaptic(pattern, s.hapticsEnabled, s.hapticStrength)
    }

    fun updateSettings(transform: (FlipSettings) -> FlipSettings) {
        val prev = _uiState.value.settings
        val next = transform(prev)
        _uiState.update { it.copy(settings = next) }
        hardware.saveSettings(next)

        if (next.brightnessPercent != prev.brightnessPercent && !_uiState.value.sleeping) {
            hardware.setWindowBrightness(activityRef?.get(), next.brightnessPercent)
        }
        if (next.volumePercent != prev.volumePercent || next.muted != prev.muted) {
            hardware.setSystemVolume(next.volumePercent, next.muted)
        }
        if (next.forceLandscape != prev.forceLandscape) {
            hardware.setOrientation(activityRef?.get(), next.forceLandscape)
        }
        if (next.fanMode != prev.fanMode ||
            next.manualFanEnabled != prev.manualFanEnabled ||
            next.manualFanPercent != prev.manualFanPercent
        ) {
            viewModelScope.launch(Dispatchers.IO) {
                val fb = RustCoreBridge.setFan(next.fanMode.label, next.manualFanEnabled, next.manualFanPercent)
                _uiState.update { it.copy(hardwareMessage = fb.message) }
            }
        }
        if (next.stickLedOff != prev.stickLedOff ||
            next.stickLedHex != prev.stickLedHex ||
            next.stickLedBrightness != prev.stickLedBrightness
        ) {
            viewModelScope.launch(Dispatchers.IO) {
                val c = try { AndroidColor.parseColor(next.stickLedHex) } catch (_: Exception) { AndroidColor.parseColor("#1A9FFF") }
                val fb = RustCoreBridge.setStickLed(
                    next.stickLedOff,
                    AndroidColor.red(c),
                    AndroidColor.green(c),
                    AndroidColor.blue(c),
                    next.stickLedBrightness
                )
                _uiState.update { it.copy(hardwareMessage = fb.message) }
            }
        }
        if (next.powerMode != prev.powerMode ||
            next.cpuClockPresetMhz != prev.cpuClockPresetMhz ||
            next.gpuClockPresetMhz != prev.gpuClockPresetMhz
        ) {
            viewModelScope.launch(Dispatchers.IO) {
                val fb = RustCoreBridge.setPower(
                    next.powerMode.label,
                    next.cpuClockPresetMhz * 1000L,
                    next.gpuClockPresetMhz * 1_000_000L
                )
                _uiState.update { it.copy(hardwareMessage = fb.message) }
            }
        }
    }

    fun launchApp(app: GameApp) {
        haptic("heavy")
        val now = System.currentTimeMillis()
        val updatedPlaytime = app.playtimeMinutes + 1
        hardware.saveAppMeta(app.packageName, updatedPlaytime, now, app.profile)
        _uiState.update { st ->
            st.copy(
                systemMenuOpen = false,
                quickAccessOpen = false,
                kickoffMenuOpen = false,
                games = st.games.map {
                    if (it.packageName == app.packageName) {
                        it.copy(playtimeMinutes = updatedPlaytime, lastPlayedEpochMs = now)
                    } else it
                }
            )
        }
        if (!hardware.launchPackage(app.packageName)) {
            showToast("Unable to launch ${app.title}")
        }
    }

    fun toggleFavorite(pkg: String) {
        haptic("confirm")
        val nextFavs = hardware.getFavoritePackages().toMutableSet()
        val nowFav = if (nextFavs.contains(pkg)) {
            nextFavs.remove(pkg); false
        } else {
            nextFavs.add(pkg); true
        }
        hardware.saveFavoritePackages(nextFavs)
        _uiState.update { st ->
            st.copy(games = st.games.map { if (it.packageName == pkg) it.copy(favorite = nowFav) else it })
        }
    }

    fun updateGameProfile(pkg: String, profile: PerGameProfile) {
        haptic("tick")
        val target = _uiState.value.games.firstOrNull { it.packageName == pkg } ?: return
        hardware.saveAppMeta(pkg, target.playtimeMinutes, target.lastPlayedEpochMs, profile)
        _uiState.update { st ->
            st.copy(games = st.games.map { if (it.packageName == pkg) it.copy(profile = profile) else it })
        }
    }

    // Navigation & drawers
    fun navigate(route: MainRoute) {
        haptic("confirm")
        _uiState.update {
            it.copy(
                previousRoute = it.route,
                route = route,
                systemMenuOpen = false,
                powerMenuOpen = false
            )
        }
    }

    fun openGameDetail(app: GameApp) {
        haptic("confirm")
        _uiState.update {
            it.copy(
                previousRoute = if (it.route == MainRoute.GAME_DETAIL) it.previousRoute else it.route,
                selectedGamePkg = app.packageName,
                route = MainRoute.GAME_DETAIL,
                systemMenuOpen = false,
                quickAccessOpen = false
            )
        }
    }

    fun setFocusHome(index: Int) {
        if (index != _uiState.value.focusedHomeIndex) haptic("tick")
        _uiState.update {
            it.copy(focusedHomeIndex = index.coerceIn(0, (it.games.size - 1).coerceAtLeast(0)))
        }
    }

    fun setFocusLibrary(index: Int) {
        if (index != _uiState.value.focusedLibraryIndex) haptic("tick")
        _uiState.update {
            val max = (it.filteredLibraryGames.size - 1).coerceAtLeast(0)
            it.copy(focusedLibraryIndex = index.coerceIn(0, max))
        }
    }

    fun setLibraryTab(tab: LibraryTab) {
        haptic("tick")
        _uiState.update { it.copy(libraryTab = tab, focusedLibraryIndex = 0) }
    }

    fun cycleLibrarySort() {
        haptic("tick")
        _uiState.update {
            val next = SortMode.entries[(it.librarySort.ordinal + 1) % SortMode.entries.size]
            it.copy(librarySort = next, focusedLibraryIndex = 0)
        }
    }

    fun setSearchQuery(q: String) {
        _uiState.update { it.copy(searchQuery = q, focusedLibraryIndex = 0) }
    }

    fun setSearchOpen(open: Boolean) {
        _uiState.update { it.copy(searchOpen = open) }
    }

    fun setSettingsCategory(cat: SettingsCategory) {
        haptic("tick")
        _uiState.update { it.copy(settingsCategory = cat) }
    }

    fun toggleSystemMenu(open: Boolean? = null) {
        haptic("nav")
        _uiState.update {
            val next = open ?: !it.systemMenuOpen
            it.copy(systemMenuOpen = next, quickAccessOpen = false, powerMenuOpen = false)
        }
    }

    fun toggleQuickAccess(open: Boolean? = null, tab: QuickAccessTab? = null) {
        haptic("nav")
        _uiState.update {
            val next = open ?: !it.quickAccessOpen
            it.copy(
                quickAccessOpen = next,
                quickAccessTab = tab ?: it.quickAccessTab,
                systemMenuOpen = false,
                powerMenuOpen = false
            )
        }
    }

    fun setQuickAccessTab(tab: QuickAccessTab) {
        haptic("tick")
        _uiState.update { it.copy(quickAccessTab = tab) }
    }

    fun setPowerMenuOpen(open: Boolean) {
        haptic("nav")
        _uiState.update {
            it.copy(powerMenuOpen = open, systemMenuOpen = false, quickAccessOpen = false)
        }
    }

    fun enterSleepMode() {
        haptic("nav")
        hardware.setWindowBrightness(activityRef?.get(), 2)
        _uiState.update {
            it.copy(
                sleeping = true,
                powerMenuOpen = false,
                systemMenuOpen = false,
                quickAccessOpen = false
            )
        }
    }

    fun wakeFromSleep() {
        haptic("confirm")
        hardware.setWindowBrightness(activityRef?.get(), _uiState.value.settings.brightnessPercent)
        _uiState.update { it.copy(sleeping = false) }
    }

    fun restartUiWithSplash() {
        haptic("heavy")
        _uiState.update {
            it.copy(
                osMode = OsMode.GAMING,
                route = MainRoute.HOME,
                powerMenuOpen = false,
                systemMenuOpen = false,
                quickAccessOpen = false,
                bootSplashVisible = true
            )
        }
        viewModelScope.launch {
            delay(1500)
            _uiState.update { it.copy(bootSplashVisible = false) }
        }
    }

    // Switch between SteamOS Gaming Mode and SteamOS KDE Plasma Desktop Mode
    fun switchToDesktopMode() {
        haptic("heavy")
        _uiState.update {
            it.copy(
                osMode = OsMode.DESKTOP,
                systemMenuOpen = false,
                quickAccessOpen = false,
                powerMenuOpen = false,
                kickoffMenuOpen = false
            )
        }
        loadDirectory(_uiState.value.desktopListing.path)
        showToast("Switched to SteamOS Desktop Mode")
    }

    fun returnToGamingMode() {
        haptic("heavy")
        _uiState.update {
            it.copy(
                osMode = OsMode.GAMING,
                kickoffMenuOpen = false,
                bootSplashVisible = true
            )
        }
        viewModelScope.launch {
            delay(900)
            _uiState.update { it.copy(bootSplashVisible = false) }
        }
    }

    // Desktop Mode Window Manager
    fun openDesktopApp(appId: DesktopAppId) {
        haptic("confirm")
        val existing = _uiState.value.desktopWindows.firstOrNull { it.appId == appId }
        val z = ++nextZIndex
        if (existing != null) {
            _uiState.update { st ->
                st.copy(
                    kickoffMenuOpen = false,
                    desktopWindows = st.desktopWindows.map {
                        if (it.appId == appId) it.copy(minimized = false, zIndex = z) else it
                    }
                )
            }
            return
        }
        val cascade = (_uiState.value.desktopWindows.size % 5) * 28f
        val (w, h) = when (appId) {
            DesktopAppId.DOLPHIN -> 580f to 360f
            DesktopAppId.KONSOLE -> 560f to 350f
            DesktopAppId.SYSTEM_MONITOR -> 560f to 360f
            DesktopAppId.APP_LAUNCHER -> 600f to 370f
            DesktopAppId.GAMEPAD_TESTER -> 540f to 350f
            DesktopAppId.SYSTEM_SETTINGS -> 540f to 350f
        }
        val win = DesktopWindowState(
            appId = appId,
            offsetX = 110f + cascade,
            offsetY = 24f + cascade,
            widthDp = w,
            heightDp = h,
            zIndex = z
        )
        _uiState.update { it.copy(kickoffMenuOpen = false, desktopWindows = it.desktopWindows + win) }
        if (appId == DesktopAppId.DOLPHIN) loadDirectory(_uiState.value.desktopListing.path)
        if (appId == DesktopAppId.KONSOLE && _uiState.value.terminalHistory.size <= 1) {
            runTerminalCommand("flipfetch")
        }
    }

    fun closeDesktopWindow(appId: DesktopAppId) {
        haptic("tick")
        _uiState.update { st ->
            st.copy(desktopWindows = st.desktopWindows.filterNot { it.appId == appId })
        }
    }

    fun minimizeDesktopWindow(appId: DesktopAppId) {
        haptic("tick")
        _uiState.update { st ->
            st.copy(desktopWindows = st.desktopWindows.map {
                if (it.appId == appId) it.copy(minimized = true) else it
            })
        }
    }

    fun toggleMaximizeDesktopWindow(appId: DesktopAppId) {
        haptic("tick")
        val z = ++nextZIndex
        _uiState.update { st ->
            st.copy(desktopWindows = st.desktopWindows.map {
                if (it.appId == appId) it.copy(maximized = !it.maximized, minimized = false, zIndex = z) else it
            })
        }
    }

    fun focusDesktopWindow(appId: DesktopAppId) {
        val z = ++nextZIndex
        _uiState.update { st ->
            st.copy(
                kickoffMenuOpen = false,
                desktopWindows = st.desktopWindows.map {
                    if (it.appId == appId) it.copy(minimized = false, zIndex = z) else it
                }
            )
        }
    }

    fun dragDesktopWindow(appId: DesktopAppId, dxDp: Float, dyDp: Float) {
        _uiState.update { st ->
            st.copy(desktopWindows = st.desktopWindows.map {
                if (it.appId == appId && !it.maximized) {
                    it.copy(
                        offsetX = (it.offsetX + dxDp).coerceIn(-120f, 820f),
                        offsetY = (it.offsetY + dyDp).coerceIn(0f, 440f)
                    )
                } else it
            })
        }
    }

    fun toggleKickoffMenu(open: Boolean? = null) {
        haptic("tick")
        _uiState.update { it.copy(kickoffMenuOpen = open ?: !it.kickoffMenuOpen) }
    }

    // Dolphin File Manager (Rust-powered)
    fun loadDirectory(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val listing = RustCoreBridge.listDirectory(path)
            _uiState.update { it.copy(desktopListing = listing) }
        }
    }

    // Konsole Terminal (Rust-powered)
    fun runTerminalCommand(raw: String) {
        val cmd = raw.trim()
        if (cmd.isEmpty()) return
        if (cmd.equals("clear", ignoreCase = true)) {
            _uiState.update { it.copy(terminalHistory = emptyList()) }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val out = RustCoreBridge.execShell(cmd)
            _uiState.update {
                it.copy(terminalHistory = (it.terminalHistory + TerminalEntry(cmd, out)).takeLast(40))
            }
        }
    }

    // Hardware Gamepad Diagnostic & Navigation Dispatcher
    fun updateGamepadState(transform: (GamepadDiagnosticState) -> GamepadDiagnosticState) {
        _uiState.update { it.copy(gamepad = transform(it.gamepad)) }
    }

    fun handleNavCommand(cmd: NavCommand) {
        val st = _uiState.value
        if (st.bootSplashVisible) {
            dismissBootSplash()
            return
        }
        if (st.sleeping) {
            wakeFromSleep()
            return
        }

        if (cmd == NavCommand.POWER_MENU) {
            setPowerMenuOpen(!st.powerMenuOpen)
            return
        }

        if (st.osMode == OsMode.DESKTOP) {
            if (cmd == NavCommand.STEAM_MENU) {
                toggleKickoffMenu()
            } else if (cmd == NavCommand.BACK && st.kickoffMenuOpen) {
                toggleKickoffMenu(false)
            }
            return
        }

        when (cmd) {
            NavCommand.STEAM_MENU -> {
                toggleSystemMenu()
                return
            }
            NavCommand.QUICK_ACCESS -> {
                toggleQuickAccess()
                return
            }
            NavCommand.BACK -> {
                when {
                    st.powerMenuOpen -> setPowerMenuOpen(false)
                    st.quickAccessOpen -> toggleQuickAccess(false)
                    st.systemMenuOpen -> toggleSystemMenu(false)
                    st.searchOpen -> setSearchOpen(false)
                    st.route == MainRoute.GAME_DETAIL -> navigate(st.previousRoute)
                    st.route != MainRoute.HOME -> navigate(MainRoute.HOME)
                }
                return
            }
            else -> {}
        }

        if (st.systemMenuOpen || st.quickAccessOpen || st.powerMenuOpen) return

        when (st.route) {
            MainRoute.HOME -> {
                val max = (st.games.size - 1).coerceAtLeast(0)
                when (cmd) {
                    NavCommand.RIGHT -> setFocusHome((st.focusedHomeIndex + 1).coerceAtMost(max))
                    NavCommand.LEFT -> setFocusHome((st.focusedHomeIndex - 1).coerceAtLeast(0))
                    NavCommand.CONFIRM -> st.games.getOrNull(st.focusedHomeIndex)?.let { openGameDetail(it) }
                    NavCommand.SECONDARY -> st.games.getOrNull(st.focusedHomeIndex)?.let { launchApp(it) }
                    NavCommand.RB -> navigate(MainRoute.LIBRARY)
                    NavCommand.SEARCH -> {
                        setSearchOpen(true)
                        navigate(MainRoute.LIBRARY)
                    }
                    else -> {}
                }
            }
            MainRoute.LIBRARY -> {
                val list = st.filteredLibraryGames
                val max = (list.size - 1).coerceAtLeast(0)
                val tabs = LibraryTab.entries
                val cols = 4
                when (cmd) {
                    NavCommand.LB -> setLibraryTab(tabs[(tabs.indexOf(st.libraryTab) - 1 + tabs.size) % tabs.size])
                    NavCommand.RB -> setLibraryTab(tabs[(tabs.indexOf(st.libraryTab) + 1) % tabs.size])
                    NavCommand.RIGHT -> setFocusLibrary((st.focusedLibraryIndex + 1).coerceAtMost(max))
                    NavCommand.LEFT -> setFocusLibrary((st.focusedLibraryIndex - 1).coerceAtLeast(0))
                    NavCommand.DOWN -> setFocusLibrary((st.focusedLibraryIndex + cols).coerceAtMost(max))
                    NavCommand.UP -> setFocusLibrary((st.focusedLibraryIndex - cols).coerceAtLeast(0))
                    NavCommand.CONFIRM -> list.getOrNull(st.focusedLibraryIndex)?.let { openGameDetail(it) }
                    NavCommand.SECONDARY -> list.getOrNull(st.focusedLibraryIndex)?.let { launchApp(it) }
                    NavCommand.SEARCH -> setSearchOpen(!st.searchOpen)
                    else -> {}
                }
            }
            MainRoute.GAME_DETAIL -> {
                val game = st.selectedGame ?: return
                when (cmd) {
                    NavCommand.CONFIRM -> launchApp(game)
                    NavCommand.SECONDARY -> toggleFavorite(game.packageName)
                    else -> {}
                }
            }
            MainRoute.SETTINGS -> {
                val cats = SettingsCategory.entries
                val idx = cats.indexOf(st.settingsCategory)
                when (cmd) {
                    NavCommand.DOWN -> setSettingsCategory(cats[(idx + 1).coerceAtMost(cats.lastIndex)])
                    NavCommand.UP -> setSettingsCategory(cats[(idx - 1).coerceAtLeast(0)])
                    else -> {}
                }
            }
        }
    }
}
