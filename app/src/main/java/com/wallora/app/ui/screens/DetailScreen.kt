package com.wallora.app.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.wallora.app.R
import com.wallora.app.ui.components.WallpaperImage
import com.wallora.app.ads.InterstitialAds
import com.wallora.app.data.PreferencesRepository
import com.wallora.app.ui.WallpaperViewModel
import com.wallora.app.ui.theme.HeartRed
import com.wallora.app.util.Analytics
import com.wallora.app.util.AppFeatures
import com.wallora.app.util.Effect
import com.wallora.app.util.ImageEffects
import com.wallora.app.util.AppLinks
import com.wallora.app.util.ImageSaver
import com.wallora.app.util.ReviewPrompt
import com.wallora.app.util.ShareUtils
import com.wallora.app.util.WebLinks
import com.wallora.app.util.WallpaperImages
import com.wallora.app.work.ThemeApplier
import com.wallora.app.util.WallpaperSetter
import com.wallora.app.util.WallpaperTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun DetailScreen(
    wallpaperId: String,
    viewModel: WallpaperViewModel,
    dark: Boolean,
    onOpenPro: () -> Unit,
    onBack: () -> Unit,
) {
    // Swipe through the catalogue: the detail screen starts at the tapped wallpaper
    // and horizontal swipes move to its neighbours.
    val catalogue by viewModel.wallpapers.collectAsStateWithLifecycle()
    // Track the current page by id, not by index: the cloud catalogue arrives after the screen
    // opens and re-sorts the list, which would silently move an index onto a different wallpaper.
    var currentId by remember(wallpaperId) { mutableStateOf(wallpaperId) }
    val pageIndex = catalogue.indexOfFirst { it.id == currentId }
    val wallpaper = catalogue.getOrNull(pageIndex)
        ?: viewModel.wallpaper(currentId)
        ?: return
    val isPro by viewModel.isPro.collectAsStateWithLifecycle()
    // Horizontal offset of the picture while swiping; drives the follow-the-finger and slide animations.
    val dragX = remember { androidx.compose.animation.core.Animatable(0f) }
    var swapping by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val isFavorite = wallpaper.id in favorites
    val snackbarHostState = remember { SnackbarHostState() }
    val msgApplied = stringResource(R.string.wallpaper_applied)
    val msgSetFailed = stringResource(R.string.wallpaper_set_failed)
    val msgSaved = stringResource(R.string.saved_to_pictures)
    val msgSaveFailed = stringResource(R.string.save_failed)
    val msgLoadFailed = stringResource(R.string.load_failed)
    val scope = rememberCoroutineScope()
    var showTargetDialog by remember { mutableStateOf(false) }
    var showCollections by remember { mutableStateOf(false) }
    var showLockPreview by remember { mutableStateOf(false) }
    var showHomePreview by remember { mutableStateOf(false) }
    var showQuality by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var busy by remember { mutableStateOf(false) }
    var effect by remember { mutableStateOf(Effect.NONE) }
    var strength by remember { mutableStateOf(0.6f) }
    var previewImage by remember { mutableStateOf<ImageBitmap?>(null) }
    // Half-size copy of the current wallpaper, loaded once per wallpaper so dragging the effect
    // slider re-processes memory instead of re-downloading the image on every tick.
    var previewBase by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(wallpaper.id) {
        effect = Effect.NONE
        strength = 0.6f
        zoom = 1f
        Analytics.log(context, Analytics.Events.OPEN_WALLPAPER, mapOf("id" to wallpaper.id, "remote" to wallpaper.remote))
        viewModel.recordViewed(wallpaper.id)
    }

    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl

    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    /** Loads the wallpaper and applies the selected look. */
    suspend fun loadProcessed(): Bitmap? = withContext(Dispatchers.Default) {
        // Setting or saving a wallpaper uses the version the Day & night setting calls for (the phone's real
        // day/night in Auto mode, or the chosen Light/Dark), not the app's own theme choice.
        val raw = WallpaperImages.loadBitmap(context, wallpaper, ThemeApplier.effectiveDark(context)) ?: return@withContext null
        val processed = ImageEffects.apply(effect, raw, strength)
        if (processed !== raw) raw.recycle()
        processed
    }

    LaunchedEffect(wallpaper.id, dark) {
        previewBase = null
        previewImage = null
        if (!AppFeatures.PHOTO_EFFECTS) return@LaunchedEffect
        previewBase = withContext(Dispatchers.Default) {
            val raw = WallpaperImages.loadBitmap(context, wallpaper, dark) ?: return@withContext null
            val half = Bitmap.createScaledBitmap(
                raw,
                maxOf(1, raw.width / 2),
                maxOf(1, raw.height / 2),
                true,
            )
            if (half !== raw) raw.recycle()
            half
        }
    }

    // Real processed preview, so what you see is exactly what gets applied
    // (Modifier.blur only works on Android 12+, hence rendering it ourselves).
    LaunchedEffect(previewBase, effect, strength) {
        val base = previewBase ?: return@LaunchedEffect
        if (effect == Effect.NONE) {
            previewImage = base.asImageBitmap()
            return@LaunchedEffect
        }
        delay(120) // debounce slider drags
        previewImage = withContext(Dispatchers.Default) {
            ImageEffects.apply(effect, base, strength).asImageBitmap()
        }
    }

    /** Saves a copy to Pictures/Wallora, optionally scaled down to [maxWidth], and remembers it in the history. */
    fun download(maxWidth: Int?, label: String) {
        showQuality = false
        busy = true
        scope.launch {
            val bitmap = loadProcessed()
            val out = withContext(Dispatchers.Default) {
                if (bitmap != null && maxWidth != null && bitmap.width > maxWidth) {
                    val h = (bitmap.height * maxWidth.toFloat() / bitmap.width).toInt()
                    Bitmap.createScaledBitmap(bitmap, maxWidth, h, true).also { if (it !== bitmap) bitmap.recycle() }
                } else bitmap
            }
            val name = if (maxWidth != null) "${wallpaper.id}_${maxWidth}w" else wallpaper.id
            // JPEG-encoding a 4K picture and writing it takes a while: never on the main thread.
            val saved = out != null && withContext(Dispatchers.IO) { ImageSaver.saveToGallery(context, out, name) }
            val w = out?.width ?: 0
            val h = out?.height ?: 0
            out?.recycle()
            Analytics.log(context, Analytics.Events.WALLPAPER_SAVED, mapOf("id" to wallpaper.id, "ok" to saved, "w" to w))
            if (saved) viewModel.recordDownload(wallpaper.id, label, w, h)
            notify(if (saved) msgSaved else msgSaveFailed)
            busy = false
        }
    }

    fun sharePicture() {
        busy = true
        scope.launch {
            val bitmap = loadProcessed()
            if (bitmap != null) {
                withContext(Dispatchers.IO) { ShareUtils.share(context, bitmap, wallpaper.id) }
                bitmap.recycle()
            } else {
                notify(msgLoadFailed)
            }
            Analytics.log(context, Analytics.Events.WALLPAPER_SHARED, mapOf("id" to wallpaper.id))
            busy = false
        }
    }

    fun applyTarget(target: WallpaperTarget) {
        showTargetDialog = false
        busy = true
        scope.launch {
            val bitmap = loadProcessed()
            // setBitmap compresses the whole picture synchronously: keep it off the main thread.
            val applied = bitmap != null && withContext(Dispatchers.IO) { WallpaperSetter.apply(context, bitmap, target) }
            bitmap?.recycle()
            Analytics.log(
                context,
                Analytics.Events.WALLPAPER_SET,
                mapOf("id" to wallpaper.id, "target" to target.name, "ok" to applied),
            )
            notify(if (applied) msgApplied else msgSetFailed)
            if (applied) {
                viewModel.rememberApplied(wallpaper.id, ThemeApplier.effectiveDark(context), target.name)
                // Interstitial after a completed action, never on launch, and rate limited. The review
                // prompt waits for a set that had no ad, so the two never stack.
                val prefs = PreferencesRepository(context)
                if (!InterstitialAds.maybeShowAfterSet(context as? Activity, prefs)) {
                    ReviewPrompt.maybeAsk(context as? Activity, prefs)
                }
            }
            busy = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(wallpaper.id, catalogue, rtl) {
                coroutineScope {
                    launch {
                        var total = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { total = dragX.value },
                            onDragEnd = {
                                val width = size.width.toFloat()
                                val next = when {
                                    pageIndex < 0 || swapping -> null // own pairs are not in the browse list
                                    // Arabic and Hebrew read right to left, so there the next wallpaper comes from the left.
                                    (if (rtl) total > 140f else total < -140f) -> catalogue.getOrNull(pageIndex + 1)
                                    (if (rtl) total < -140f else total > 140f) -> catalogue.getOrNull(pageIndex - 1)
                                    else -> null
                                }
                                if (next == null) {
                                    // not far enough, or no neighbour: spring back
                                    scope.launch {
                                        dragX.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 380f))
                                    }
                                } else {
                                    val dir = if (total < 0f) -1f else 1f
                                    swapping = true
                                    scope.launch {
                                        // slide the current picture away, switch, then slide the next one in from the other side
                                        dragX.animateTo(dir * width, androidx.compose.animation.core.tween(170))
                                        currentId = next.id
                                        dragX.snapTo(-dir * width)
                                        dragX.animateTo(
                                            0f,
                                            androidx.compose.animation.core.tween(
                                                260,
                                                easing = androidx.compose.animation.core.FastOutSlowInEasing,
                                            ),
                                        )
                                        swapping = false
                                    }
                                }
                            },
                            onDragCancel = { scope.launch { dragX.animateTo(0f) } },
                            onHorizontalDrag = { change, amount ->
                                if (!swapping) {
                                    change.consume()
                                    val towardNext = if (rtl) amount > 0 else amount < 0
                                    val atEnd = (towardNext && pageIndex + 1 >= catalogue.size) ||
                                        (!towardNext && pageIndex <= 0) || pageIndex < 0
                                    val step = if (atEnd) amount * 0.35f else amount // resistance at the ends
                                    total += amount
                                    scope.launch { dragX.snapTo(dragX.value + step) }
                                }
                            },
                        )
                    }
                    launch {
                        detectTapGestures(
                            onDoubleTap = { zoom = if (zoom > 1f) 1f else 2.5f },
                        )
                    }
                }
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = dragX.value
                    val fade = (kotlin.math.abs(dragX.value) / size.width).coerceIn(0f, 1f)
                    alpha = 1f - 0.6f * fade
                    val sc = 1f - 0.06f * fade
                    scaleX = sc
                    scaleY = sc
                },
        ) {
            val preview = previewImage
            if (wallpaper.hasDarkVariant) {
                // A light/dark pair is shown as one split picture: light on the left, dark on the right.
                WallpaperImage(
                    wallpaper = wallpaper,
                    dark = dark,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(zoom),
                )
            } else if (preview != null) {
                Image(
                    bitmap = preview,
                    contentDescription = wallpaper.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(zoom),
                )
            } else {
                AsyncImage(
                    model = wallpaper.model(dark),
                    contentDescription = wallpaper.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(zoom),
                )
            }

        }

        if (showHomePreview) HomeScreenMock()

        if (showLockPreview) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 150.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val now = java.time.LocalTime.now()
                Text(
                    text = "%02d:%02d".format(now.hour, now.minute),
                    color = Color.White,
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.Thin,
                )
                Text(
                    text = java.time.LocalDate.now()
                        .format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                    color = Color.White.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(20.dp))
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                )
                Text(
                    text = stringResource(R.string.swipe_to_unlock),
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = Color.White,
                )
            }
            IconButton(
                onClick = { showLockPreview = !showLockPreview; if (showLockPreview) showHomePreview = false },
                modifier = Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = stringResource(R.string.lock_screen_preview),
                    tint = if (showLockPreview) MaterialTheme.colorScheme.primary else Color.White,
                )
            }
            IconButton(
                onClick = { showHomePreview = !showHomePreview; if (showHomePreview) showLockPreview = false },
                modifier = Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_smartphone),
                    contentDescription = stringResource(R.string.home_screen_preview),
                    tint = if (showHomePreview) MaterialTheme.colorScheme.primary else Color.White,
                )
            }
            IconButton(
                onClick = { zoom = if (zoom > 1f) 1f else 2.5f },
                modifier = Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape),
            ) {
                Text(
                    text = if (zoom > 1f) "1x" else "2x",
                    color = if (zoom > 1f) MaterialTheme.colorScheme.primary else Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = {
                    viewModel.toggleFavorite(wallpaper.id)
                    Analytics.log(
                        context,
                        Analytics.Events.FAVORITE_TOGGLED,
                        mapOf("id" to wallpaper.id, "favorite" to !isFavorite),
                    )
                },
                modifier = Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape),
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = stringResource(R.string.toggle_favorite),
                    tint = if (isFavorite) HeartRed else Color.White,
                )
            }
        }

        // A taller scrim than the controls themselves, so the title stays readable over bright
        // wallpapers instead of sitting on the faint top edge of the gradient.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.55f)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f), Color.Black.copy(alpha = 0.9f)),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 24.dp),
        ) {
            Text(
                text = wallpaper.title,
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            if (!wallpaper.credit.isNullOrBlank()) {
                Text(
                    text = buildString {
                        append(stringResource(R.string.photo_credit, wallpaper.credit))
                        wallpaper.license?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                    },
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                TextButton(onClick = { showCollections = true }) {
                    Text(stringResource(R.string.add_to_collection), color = Color.White)
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { AppLinks.reportContent(context, wallpaper.id, wallpaper.title) }) {
                    Text(stringResource(R.string.report_content), color = Color.White.copy(alpha = 0.7f))
                }
            }
            if (AppFeatures.PHOTO_EFFECTS) LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 12.dp),
            ) {
                items(Effect.entries.toList()) { option ->
                    val locked = option != Effect.NONE && !isPro
                    FilterChip(
                        selected = effect == option,
                        onClick = {
                            if (locked) onOpenPro() else effect = option
                        },
                        label = { Text(effectLabel(option)) },
                        // These sit on the dark scrim whatever the app theme is, so the colours are
                        // fixed rather than taken from the (possibly light) Material theme.
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color.White,
                            iconColor = Color.White,
                            selectedContainerColor = Color.White,
                            selectedLabelColor = Color.Black,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = effect == option,
                            borderColor = Color.White.copy(alpha = 0.55f),
                            selectedBorderColor = Color.White,
                        ),
                        trailingIcon = if (locked) {
                            {
                                Icon(
                                    Icons.Filled.Star,
                                    contentDescription = stringResource(R.string.pro_locked_effect),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        } else null,
                    )
                }
            }
            if (AppFeatures.PHOTO_EFFECTS && effect != Effect.NONE) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.strength),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Slider(
                        value = strength,
                        onValueChange = { strength = it },
                        valueRange = 0.1f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                    )
                    Text(
                        text = "${(strength * 100).roundToInt()}%",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { showTargetDialog = true },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(painterResource(R.drawable.ic_wallpaper), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.set_wallpaper))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { showQuality = true },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White.copy(alpha = 0.16f),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(painterResource(R.drawable.ic_download), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_save))
                }
                Button(
                    onClick = { if (WebLinks.isOnWeb(wallpaper)) showShare = true else sharePicture() },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White.copy(alpha = 0.16f),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_share))
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 190.dp),
        )
    }

    if (showCollections) {
        val collections by viewModel.collections.collectAsStateWithLifecycle()
        AlertDialog(
            onDismissRequest = { showCollections = false },
            title = { Text(stringResource(R.string.add_to_collection)) },
            text = {
                Column {
                    if (collections.isEmpty()) {
                        Text(stringResource(R.string.detail_no_collections))
                    } else {
                        collections.keys.sorted().forEach { name ->
                            val checked = wallpaper.id in (collections[name] ?: emptyList())
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.toggleInCollection(name, wallpaper.id) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { viewModel.toggleInCollection(name, wallpaper.id) },
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(name)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCollections = false }) { Text(stringResource(R.string.action_done)) }
            },
        )
    }

    if (showQuality) {
        AlertDialog(
            onDismissRequest = { showQuality = false },
            title = { Text(stringResource(R.string.quality_title)) },
            text = {
                Column {
                    TargetOption(painterResource(R.drawable.ic_download), stringResource(if (wallpaper.uhd) R.string.quality_original_4k else R.string.quality_original)) {
                        download(null, if (wallpaper.uhd) "4K" else "Original")
                    }
                    TargetOption(painterResource(R.drawable.ic_download), stringResource(R.string.quality_medium)) { download(720, "720p") }
                    TargetOption(painterResource(R.drawable.ic_download), stringResource(R.string.quality_small)) { download(480, "480p") }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showQuality = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (showShare) {
        AlertDialog(
            onDismissRequest = { showShare = false },
            title = { Text(stringResource(R.string.share_wallpaper)) },
            text = {
                Column {
                    TextButton(onClick = { showShare = false; sharePicture() }) { Text(stringResource(R.string.share_picture)) }
                    TextButton(onClick = {
                        showShare = false
                        ShareUtils.shareLink(context, wallpaper.title, WebLinks.linkFor(wallpaper))
                        Analytics.log(context, Analytics.Events.WALLPAPER_SHARED, mapOf("id" to wallpaper.id, "kind" to "link"))
                    }) { Text(stringResource(R.string.share_link)) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showShare = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (showTargetDialog) {
        AlertDialog(
            onDismissRequest = { showTargetDialog = false },
            title = { Text(stringResource(R.string.set_wallpaper_dialog)) },
            text = {
                Column {
                    TargetOption(
                        rememberVectorPainter(Icons.Filled.Home),
                        stringResource(R.string.target_home),
                    ) {
                        applyTarget(WallpaperTarget.HOME)
                    }
                    TargetOption(
                        rememberVectorPainter(Icons.Filled.Lock),
                        stringResource(R.string.target_lock),
                    ) {
                        applyTarget(WallpaperTarget.LOCK)
                    }
                    TargetOption(
                        painterResource(R.drawable.ic_smartphone),
                        stringResource(R.string.target_both),
                    ) {
                        applyTarget(WallpaperTarget.BOTH)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showTargetDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun effectLabel(effect: Effect): String = stringResource(
    when (effect) {
        Effect.NONE -> R.string.effect_none
        Effect.BLUR -> R.string.effect_blur
        Effect.MONO -> R.string.effect_mono
        Effect.WARM -> R.string.effect_warm
        Effect.COOL -> R.string.effect_cool
        Effect.VIGNETTE -> R.string.effect_vignette
    },
)

@Composable
private fun TargetOption(painter: Painter, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painter, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

private class MockApp(val label: String, val icon: ImageBitmap)

/** Well-known apps first, so the preview looks like a real home screen. */
private val PREFERRED_APPS = listOf(
    "dialer", "contacts", "messaging", "messages", "mms", "camera", "gallery", "photos", "chrome", "youtube",
    "maps", "vending", "settings", "whatsapp", "instagram", "gm", "calendar", "clock", "deskclock", "music",
    "facebook", "tiktok", "telegram", "spotify", "snapchat",
)

private fun loadInstalledApps(context: android.content.Context): List<MockApp> {
    val pm = context.packageManager
    val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
    val px = (58 * context.resources.displayMetrics.density).toInt().coerceAtLeast(48)
    return runCatching {
        pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedWith(
                compareBy<android.content.pm.ResolveInfo>(
                    { r -> PREFERRED_APPS.indexOfFirst { r.activityInfo.packageName.contains(it, ignoreCase = true) }.let { if (it < 0) Int.MAX_VALUE else it } },
                    { it.loadLabel(pm).toString().lowercase() },
                ),
            )
            .take(20)
            .mapNotNull { r ->
                runCatching {
                    MockApp(r.loadLabel(pm).toString(), r.loadIcon(pm).toBitmap(px, px).asImageBitmap())
                }.getOrNull()
            }
    }.getOrDefault(emptyList())
}

/** A stand-in launcher drawn over the wallpaper, using the phone's real apps, so the user can judge how icons will sit on it. */
@Composable
private fun HomeScreenMock() {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<MockApp>>(emptyList()) }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.Default) { loadInstalledApps(context) } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.12f))) {
        Column(
            modifier = Modifier.fillMaxSize().statusBarsPadding().padding(top = 70.dp, start = 22.dp, end = 22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp)).background(Color.White.copy(alpha = 0.22f)))
            repeat(5) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    repeat(4) { col ->
                        val app = apps.getOrNull(row * 4 + col)
                        Column(Modifier.width(68.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (app != null) {
                                Image(
                                    bitmap = app.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(58.dp),
                                )
                                androidx.compose.material3.Text(
                                    app.label,
                                    modifier = Modifier.padding(top = 5.dp),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    style = androidx.compose.ui.text.TextStyle(
                                        shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 4f),
                                    ),
                                )
                            } else {
                                Box(Modifier.size(58.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
