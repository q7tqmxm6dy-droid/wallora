package com.wallora.app.ui.screens

import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wallora.app.R
import com.wallora.app.ads.AdsConfig
import com.wallora.app.ads.AdsConsent
import com.wallora.app.live.WalloraLiveWallpaper
import com.wallora.app.ui.components.LiveScenePicker
import com.wallora.app.ui.WallpaperViewModel
import com.wallora.app.util.AppLanguage
import com.wallora.app.util.AppLinks
import com.wallora.app.work.DailyDropScheduler
import com.wallora.app.work.NewWallpaperScheduler
import com.wallora.app.work.RotationScheduler

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: WallpaperViewModel,
    darkModePreference: Boolean?,
    onSetDarkMode: (Boolean?) -> Unit,
    onOpenPro: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current

    // Android 13+: turning an alert on is pointless while notifications are blocked, so ask for the permission, and
    // if the user already refused it for good, open the app's notification settings instead.
    val notificationPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            runCatching {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
    fun ensureNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val isPro by viewModel.isPro.collectAsStateWithLifecycle()
    val dailyRotation by viewModel.dailyRotation.collectAsStateWithLifecycle()
    val rotationTarget by viewModel.rotationTarget.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val newAlerts by viewModel.newAlerts.collectAsStateWithLifecycle()
    val dailyDropAlerts by viewModel.dailyDropAlerts.collectAsStateWithLifecycle()
    val rotationFavoritesOnly by viewModel.rotationFavoritesOnly.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val liveMode by viewModel.liveMode.collectAsStateWithLifecycle()
    val liveInterval by viewModel.liveInterval.collectAsStateWithLifecycle()
    val liveCategories by viewModel.liveCategories.collectAsStateWithLifecycle()
    val allCategories by viewModel.categories.collectAsStateWithLifecycle()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.title_settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!isPro) {
                ProCard(onClick = onOpenPro, modifier = Modifier.padding(bottom = 12.dp))
            }

            Text(stringResource(R.string.pref_language), style = MaterialTheme.typography.titleSmall)
            val langActivity = context.findActivity()
            var language by remember { mutableStateOf(AppLanguage.current(context)) }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            ) {
                FilterChip(
                    selected = language.isEmpty(),
                    onClick = { language = ""; langActivity?.let { AppLanguage.set(it, "") } },
                    label = { Text(stringResource(R.string.language_system)) },
                )
                AppLanguage.tags.forEach { tag ->
                    FilterChip(
                        selected = language == tag,
                        onClick = { language = tag; langActivity?.let { AppLanguage.set(it, tag) } },
                        label = { Text(AppLanguage.nativeName(tag)) },
                    )
                }
            }

            Text(stringResource(R.string.pref_theme), style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                val themeOptions: List<Pair<Int, Boolean?>> = listOf(
                    R.string.theme_auto to null,
                    R.string.theme_light to false,
                    R.string.theme_dark to true,
                )
                themeOptions.forEach { (labelRes, value) ->
                    FilterChip(
                        selected = darkModePreference == value,
                        onClick = { onSetDarkMode(value) },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            SettingRow(
                title = stringResource(R.string.pref_daily_rotation),
                subtitle = stringResource(R.string.pref_daily_rotation_sub),
                checked = dailyRotation && isPro,
                onCheckedChange = { enabled ->
                    if (enabled && !isPro) {
                        onOpenPro()
                    } else {
                        viewModel.setDailyRotation(enabled)
                        RotationScheduler.sync(context, enabled)
                    }
                },
            )
            if (!isPro) {
                Text(
                    text = stringResource(R.string.pro_locked_rotation),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable(onClick = onOpenPro).padding(bottom = 4.dp),
                )
            }
            if (dailyRotation && isPro) {
                Text(
                    text = stringResource(R.string.pref_apply_to),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "HOME" to R.string.target_home,
                        "LOCK" to R.string.target_lock,
                        "BOTH" to R.string.target_both,
                    ).forEach { (id, labelRes) ->
                        FilterChip(
                            selected = rotationTarget == id,
                            onClick = { viewModel.setRotationTarget(id) },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.pref_rotate_from),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !rotationFavoritesOnly,
                        onClick = { viewModel.setRotationFavoritesOnly(false) },
                        label = { Text(stringResource(R.string.rotate_from_all)) },
                    )
                    FilterChip(
                        selected = rotationFavoritesOnly,
                        onClick = { viewModel.setRotationFavoritesOnly(true) },
                        label = { Text(stringResource(R.string.rotate_from_favorites)) },
                    )
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            DayNightSection(viewModel, snackbarHostState)

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            SettingRow(
                title = stringResource(R.string.pref_new_alerts),
                subtitle = stringResource(R.string.pref_new_alerts_sub),
                checked = newAlerts,
                onCheckedChange = { enabled ->
                    if (enabled) ensureNotificationPermission()
                    viewModel.setNewAlerts(enabled)
                    NewWallpaperScheduler.sync(context, enabled)
                },
            )

            SettingRow(
                title = stringResource(R.string.pref_daily_drop),
                subtitle = stringResource(R.string.pref_daily_drop_sub),
                checked = dailyDropAlerts,
                onCheckedChange = { enabled ->
                    if (enabled) ensureNotificationPermission()
                    viewModel.setDailyDropAlerts(enabled)
                    DailyDropScheduler.sync(context, enabled)
                },
            )

            // Google requires a way back to the consent form wherever one applies. Hidden when
            // it does not (the user is outside the EEA, or already declined the form).
            val activity = context as? Activity
            if (AdsConfig.ADS_ENABLED && activity != null && AdsConsent.privacyOptionsRequired(activity)) {
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Text(stringResource(R.string.pref_ad_privacy), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.pref_ad_privacy_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = { AdsConsent.showPrivacyOptions(activity) },
                    modifier = Modifier.padding(bottom = 4.dp),
                ) { Text(stringResource(R.string.pref_ad_privacy_action)) }
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Text(stringResource(R.string.pref_live_wallpaper), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.pref_live_wallpaper_sub),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                listOf(
                    "slideshow" to R.string.live_slideshow,
                    "gradient" to R.string.live_gradient,
                    "scene" to R.string.live_scene,
                ).forEach { (id, labelRes) ->
                    FilterChip(
                        selected = liveMode == id,
                        onClick = { viewModel.setLiveMode(id) },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
            }

            if (liveMode == "scene") {
                val liveScene by viewModel.liveScene.collectAsStateWithLifecycle()
                LiveScenePicker(selected = liveScene, onPick = viewModel::setLiveScene)
            }

            if (liveMode == "slideshow") {
                Text(
                    stringResource(R.string.pref_show_each_for),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 12.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    listOf(5, 10, 30, 60).forEach { seconds ->
                        FilterChip(
                            selected = liveInterval == seconds,
                            onClick = { viewModel.setLiveInterval(seconds) },
                            label = { Text(stringResource(R.string.seconds_short, seconds)) },
                        )
                    }
                }

                Text(
                    stringResource(R.string.pref_categories),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 12.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    FilterChip(
                        selected = liveCategories.isEmpty(),
                        onClick = { viewModel.clearLiveCategories() },
                        label = { Text(stringResource(R.string.category_all)) },
                    )
                    allCategories.forEach { category ->
                        FilterChip(
                            selected = category.id in liveCategories,
                            onClick = { viewModel.toggleLiveCategory(category.id) },
                            label = { Text(category.title) },
                        )
                    }
                }
            }

            TextButton(
                onClick = {
                    val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                        putExtra(
                            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                            ComponentName(context, WalloraLiveWallpaper::class.java),
                        )
                    }
                    runCatching { context.startActivity(intent) }
                },
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(stringResource(R.string.open_live_picker))
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.recently_viewed), style = MaterialTheme.typography.titleSmall)
                    Text(
                        pluralStringResource(R.plurals.wallpaper_count, history.size, history.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = { viewModel.clearHistory() },
                    enabled = history.isNotEmpty(),
                ) { Text(stringResource(R.string.action_clear)) }
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Text(stringResource(R.string.about_title), style = MaterialTheme.typography.titleSmall)
            var showCredits by remember { androidx.compose.runtime.mutableStateOf(false) }
            val appName = stringResource(R.string.app_name)
            val versionName = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
            }
            Text(
                stringResource(R.string.about_version, versionName.orEmpty()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row {
                TextButton(onClick = { AppLinks.openPrivacyPolicy(context) }) {
                    Text(stringResource(R.string.about_privacy))
                }
                TextButton(onClick = { AppLinks.contactSupport(context, appName) }) {
                    Text(stringResource(R.string.about_contact))
                }
            }
            Row {
                TextButton(onClick = { AppLinks.rateApp(context) }) {
                    Text(stringResource(R.string.about_rate))
                }
                TextButton(onClick = { showCredits = true }) {
                    Text(stringResource(R.string.about_photo_credits))
                }
            }
            if (showCredits) PhotoCreditsDialog(onDismiss = { showCredits = false })

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Text(
                stringResource(R.string.settings_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ActionRow(
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onClick) { Text(actionLabel) }
    }
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** The Activity behind a Compose context, which may be wrapped (for example by a language override). */
private tailrec fun android.content.Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * The photographers whose Creative Commons (CC BY) pictures ship in the app. Their licences require a credit, so it is kept
 * here, in one place, instead of on every wallpaper. Public-domain and CC0 photos need none and are not listed.
 */
@Composable
private fun PhotoCreditsDialog(onDismiss: () -> Unit) {
    val credited = remember {
        com.wallora.app.data.WallpaperCatalog.wallpapers.filter { !it.credit.isNullOrBlank() }.sortedBy { it.title }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.about_photo_credits)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.photo_credits_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                credited.forEach { w ->
                    Text(w.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp))
                    Text(
                        listOfNotNull(w.credit, w.license).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_done)) } },
    )
}
