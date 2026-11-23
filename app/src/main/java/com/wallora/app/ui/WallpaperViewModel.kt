package com.wallora.app.ui

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wallora.app.R
import com.wallora.app.account.AccountError
import com.wallora.app.account.AccountFailure
import com.wallora.app.account.AccountManager
import com.wallora.app.account.AccountUser
import com.wallora.app.account.CloudSync
import com.wallora.app.billing.ProManager
import com.wallora.app.data.AdminRepository
import com.wallora.app.data.DownloadRecord
import com.wallora.app.data.Category
import com.wallora.app.data.PreferencesRepository
import com.wallora.app.util.PairStore
import com.wallora.app.data.MyPair
import com.wallora.app.data.RemoteWallpaperRepository
import com.wallora.app.data.Taxonomy
import com.wallora.app.data.Wallpaper
import com.wallora.app.data.WallpaperCatalog
import com.wallora.app.data.mergeCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SortOrder(@StringRes val labelRes: Int) {
    DEFAULT(R.string.sort_default),
    NAME(R.string.sort_name),
    CATEGORY(R.string.sort_category),
}

class WallpaperViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = PreferencesRepository(application)
    private val remote = RemoteWallpaperRepository()
    private val admin = AdminRepository()
    private val accounts = AccountManager()
    private val cloud = CloudSync(preferences)

    val favorites: StateFlow<Set<String>> = preferences.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val darkMode: StateFlow<Boolean?> = preferences.darkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** Remote wallpapers (Firestore) first, then the bundled ones as offline fallback. */
    val wallpapers: StateFlow<List<Wallpaper>> = remote.wallpapers()
        .map { remoteWallpapers -> mergeCatalog(remoteWallpapers, WallpaperCatalog.wallpapers) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WallpaperCatalog.wallpapers)

    /** Bundled categories, plus any extra categories defined in Firestore. */
    val categories: StateFlow<List<Category>> = remote.categories()
        .map { remoteCategories ->
            val known = WallpaperCatalog.categories.map { it.id }.toSet() + Taxonomy.legacyIds
            WallpaperCatalog.categories + remoteCategories.filter { it.id !in known }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WallpaperCatalog.categories)

    /** The signed-in member (optional Google sign-in), or null while using Wallora as a guest. */
    val account: StateFlow<AccountUser?> = accounts.state()
        .stateIn(viewModelScope, SharingStarted.Eagerly, accounts.current())

    val isAdminSignedIn: StateFlow<Boolean> = admin.authState()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Wallora Pro entitlement (cached, then confirmed by Google Play). */
    val isPro: StateFlow<Boolean> = ProManager.state
        .map { it.isPro }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProManager.state.value.isPro)

    // ---- download history ----------------------------------------------------

    val downloads: StateFlow<List<DownloadRecord>> = preferences.downloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun recordDownload(wallpaperId: String, label: String, width: Int, height: Int) {
        viewModelScope.launch { preferences.recordDownload(DownloadRecord(wallpaperId, System.currentTimeMillis(), label, width, height)) }
    }

    fun clearDownloads() {
        viewModelScope.launch { preferences.clearDownloads() }
    }

    // ---- browsing ----------------------------------------------------------

    val searchQuery = MutableStateFlow("")
    val sortOrder = MutableStateFlow(SortOrder.DEFAULT)

    private val historyIds: StateFlow<List<String>> = preferences.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history: StateFlow<List<Wallpaper>> = combine(historyIds, wallpapers) { ids, all ->
        ids.mapNotNull { id -> all.firstOrNull { it.id == id } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ---- settings ----------------------------------------------------------

    val dailyRotation: StateFlow<Boolean> = preferences.dailyRotation
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val rotationTarget: StateFlow<String> = preferences.rotationTarget
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "HOME")

    val dayNightMode: StateFlow<String> = preferences.dayNightMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PreferencesRepository.MODE_AUTO)

    val appliedWallpaperId: StateFlow<String?> = preferences.currentWallpaperId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val appliedDark: StateFlow<Boolean?> = preferences.lastAppliedDark
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setDailyRotation(enabled: Boolean) {
        viewModelScope.launch { preferences.setDailyRotation(enabled) }
    }

    fun setRotationTarget(target: String) {
        viewModelScope.launch { preferences.setRotationTarget(target) }
    }

    val newAlerts: StateFlow<Boolean> = preferences.newAlerts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setNewAlerts(enabled: Boolean) {
        viewModelScope.launch { preferences.setNewAlerts(enabled) }
    }

    val dailyDropAlerts: StateFlow<Boolean> = preferences.dailyDropAlerts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setDailyDropAlerts(enabled: Boolean) {
        viewModelScope.launch { preferences.setDailyDropAlerts(enabled) }
    }

    val rotationFavoritesOnly: StateFlow<Boolean> = preferences.rotationFavoritesOnly
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setRotationFavoritesOnly(enabled: Boolean) {
        viewModelScope.launch { preferences.setRotationFavoritesOnly(enabled) }
    }

    val liveMode: StateFlow<String> = preferences.liveMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "slideshow")

    val liveInterval: StateFlow<Int> = preferences.liveInterval
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 10)

    val liveCategories: StateFlow<Set<String>> = preferences.liveCategories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Number of times a wallpaper has been set. */
    val sets: StateFlow<Int> = preferences.sets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val streak: StateFlow<Int> = preferences.streak
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** `null` until the stored value has been read, so we never flash the tour. */
    val onboardingDone: StateFlow<Boolean?> = preferences.onboardingDone
        .map { it as Boolean? }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun completeOnboarding() {
        viewModelScope.launch { preferences.completeOnboarding() }
    }

    val openDays: StateFlow<Int> = preferences.openDays
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    // ---- collections & tags ------------------------------------------------

    val collections: StateFlow<Map<String, List<String>>> = preferences.collections
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun createCollection(name: String) {
        viewModelScope.launch { preferences.createCollection(name) }
    }

    fun deleteCollection(name: String) {
        viewModelScope.launch { preferences.deleteCollection(name) }
    }

    fun toggleInCollection(name: String, wallpaperId: String) {
        viewModelScope.launch { preferences.toggleInCollection(name, wallpaperId) }
    }

    /** Chosen tag filter (null = any). */
    val selectedTag = MutableStateFlow<String?>(null)

    val tags: StateFlow<List<String>> = wallpapers
        .map { list -> list.flatMap { it.tags }.distinct().sorted() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun wallpaperIdsInCollection(name: String): List<Wallpaper> {
        val ids = collections.value[name] ?: return emptyList()
        return wallpapers.value.filter { it.id in ids }
    }

    init {
        viewModelScope.launch { preferences.recordDailyOpen() }
        startCloudSync()
    }

    /** Deterministic daily pick — same wallpaper for everyone for the whole day. */
    fun wallpaperOfTheDay(): Wallpaper? {
        // Index into the bundled catalogue: the merged list grows and reorders as the cloud
        // catalogue loads, which made the "same pick for everyone" change under the user.
        val bundled = WallpaperCatalog.wallpapers
        if (bundled.isEmpty()) return null
        val epochDay = java.time.LocalDate.now().toEpochDay()
        val pick = bundled[Math.floorMod(epochDay, bundled.size.toLong()).toInt()]
        return wallpapers.value.firstOrNull { it.id == pick.id } ?: pick
    }

    val liveScene: StateFlow<String> = preferences.liveScene
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "runway")

    fun setLiveScene(id: String) {
        viewModelScope.launch { preferences.setLiveScene(id) }
    }

    fun setLiveMode(mode: String) {
        viewModelScope.launch { preferences.setLiveMode(mode) }
    }

    fun setLiveInterval(seconds: Int) {
        viewModelScope.launch { preferences.setLiveInterval(seconds) }
    }

    fun toggleLiveCategory(id: String) {
        viewModelScope.launch {
            val current = liveCategories.value
            preferences.setLiveCategories(if (id in current) current - id else current + id)
        }
    }

    fun clearLiveCategories() {
        viewModelScope.launch { preferences.setLiveCategories(emptySet()) }
    }

    fun clearHistory() {
        viewModelScope.launch { preferences.clearHistory() }
    }

    // ---- actions -----------------------------------------------------------

    fun toggleFavorite(id: String) {
        viewModelScope.launch { preferences.toggleFavorite(id) }
    }

    fun setDarkMode(value: Boolean?) {
        viewModelScope.launch { preferences.setDarkMode(value) }
    }

    fun recordViewed(id: String) {
        viewModelScope.launch { preferences.recordHistory(id) }
    }

    fun rememberApplied(id: String, dark: Boolean, target: String? = null) {
        viewModelScope.launch { preferences.rememberApplied(id, dark, target) }
    }

    fun randomWallpaper(): Wallpaper? = wallpapers.value.randomOrNull()

    /** The user's own light/dark pairs from Pair maker, as wallpapers. They are kept out of the browse lists. */
    val myPairs: StateFlow<List<Wallpaper>> = preferences.myPairs
        .map { list -> list.map { it.toWallpaper() } }
        // Eagerly: the detail screen looks pairs up by id without collecting this flow, so after the process is killed and
        // restored on a "mine_" detail page it must already be filled.
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    suspend fun addMyPair(title: String, light: android.graphics.Bitmap, dark: android.graphics.Bitmap): Boolean = runCatching {
        val id = MyPair.ID_PREFIX + System.currentTimeMillis()
        val (lightPath, darkPath) = withContext(Dispatchers.IO) { PairStore.save(getApplication(), id, light, dark) }
        preferences.addMyPair(MyPair(id, title.trim().ifBlank { "My pair" }, lightPath, darkPath))
    }.isSuccess

    suspend fun deleteMyPair(id: String) {
        val pair = preferences.readMyPairs().firstOrNull { it.id == id } ?: return
        withContext(Dispatchers.IO) { PairStore.delete(pair.lightPath, pair.darkPath) }
        preferences.removeMyPair(id)
    }

    fun wallpaper(id: String): Wallpaper? =
        wallpapers.value.firstOrNull { it.id == id } ?: WallpaperCatalog.wallpaper(id) ?: myPairs.value.firstOrNull { it.id == id }

    fun wallpapersInCategory(categoryId: String): List<Wallpaper> =
        wallpapers.value.filter { it.categoryId == categoryId }

    fun categoryTitle(categoryId: String): String =
        categories.value.firstOrNull { it.id == categoryId }?.title ?: categoryId

    fun adminEmail(): String? = admin.currentUserEmail()

    // ---- optional account ---------------------------------------------------

    /** Pulls the cloud copy whenever a member is signed in, then uploads local changes a moment after they happen. */
    @OptIn(FlowPreview::class)
    private fun startCloudSync() {
        viewModelScope.launch {
            account.collectLatest { user ->
                if (user == null) return@collectLatest
                cloud.pull(user.uid)
                combine(preferences.favorites, preferences.collections) { f, c -> f to c }
                    .debounce(1_500)
                    .collect { (f, c) -> if (!cloud.isKnown(f, c)) cloud.push(user.uid, f, c) }
            }
        }
    }

    /** Result of a sign-in or account action, shown by the Profile screen. */
    val accountMessage = MutableStateFlow<AccountError?>(null)
    val accountBusy = MutableStateFlow(false)

    fun signInWithGoogle(activity: android.app.Activity) {
        viewModelScope.launch {
            accountBusy.value = true
            accounts.signInWithGoogle(activity).onFailure {
                val e = (it as? AccountFailure)?.error ?: AccountError.OTHER
                if (e != AccountError.CANCELLED) accountMessage.value = e
            }
            accountBusy.value = false
        }
    }

    fun signOutAccount(activity: android.app.Activity) {
        viewModelScope.launch {
            accounts.signOut(activity)
            cloud.forget()
            preferences.clearSyncTimestamp()
            // The favourites and albums on the phone are that account's copy (it is safe in the cloud). Leaving them made
            // the next account to sign in merge and upload them as its own.
            preferences.replaceSynced(emptySet(), emptyMap())
        }
    }

    fun deleteAccount(activity: android.app.Activity) {
        viewModelScope.launch {
            accountBusy.value = true
            accounts.deleteAccount(activity)
                .onSuccess { cloud.forget(); preferences.clearSyncTimestamp() }
                .onFailure { accountMessage.value = (it as? AccountFailure)?.error ?: AccountError.OTHER }
            accountBusy.value = false
        }
    }

    // ---- admin -------------------------------------------------------------

    suspend fun signIn(email: String, password: String): Result<Unit> = admin.signIn(email, password)

    fun signOut() = admin.signOut()

    suspend fun uploadWallpaper(
        title: String,
        category: String,
        bytes: ByteArray,
        darkBytes: ByteArray? = null,
        onProgress: (Float) -> Unit = {},
    ): Result<Unit> = admin.uploadWallpaper(title, category, bytes, darkBytes, onProgress)

    suspend fun deleteWallpaper(id: String): Result<Unit> = admin.deleteWallpaper(id)

    suspend fun addCategory(id: String, title: String): Result<Unit> = admin.addCategory(id, title)

    suspend fun addWallpaperByUrl(
        title: String,
        category: String,
        url: String,
        darkUrl: String? = null,
    ): Result<Unit> = admin.addWallpaperByUrl(title, category, url, darkUrl)
}
