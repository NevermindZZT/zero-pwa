package com.letter.zeropwa.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.letter.zeropwa.BuildConfig
import com.letter.zeropwa.R
import com.letter.zeropwa.data.AppLanguage
import com.letter.zeropwa.data.AppLanguageOption
import com.letter.zeropwa.data.AppPreferences
import com.letter.zeropwa.data.AppThemeMode
import com.letter.zeropwa.data.AppThemeState
import com.letter.zeropwa.data.PwaSortOrder
import com.letter.zeropwa.data.db.PwaRepository
import com.letter.zeropwa.ui.components.ExpressiveBrandGradient
import com.letter.zeropwa.ui.components.ExpressiveCard
import com.letter.zeropwa.ui.components.ExpressiveChoice
import com.letter.zeropwa.ui.components.ExpressiveChoiceGroup
import com.letter.zeropwa.ui.components.ExpressiveDivider
import com.letter.zeropwa.ui.components.ExpressiveIconBadge
import com.letter.zeropwa.ui.components.ExpressiveIconButton
import com.letter.zeropwa.ui.components.ExpressiveOverlayScreen
import com.letter.zeropwa.ui.components.ExpressivePageHeader
import com.letter.zeropwa.ui.components.ExpressivePillTag
import com.letter.zeropwa.ui.components.ExpressiveSectionHeader
import com.letter.zeropwa.ui.components.ExpressiveSwitchRow
import kotlinx.coroutines.launch

private const val GITHUB_REPO_URL = "https://github.com/NevermindZZT/zero-pwa"

@Composable
fun SettingsScreen(
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    var selectedLanguage by remember(configuration) { mutableStateOf(AppLanguage.currentOption(context)) }
    val prefs = remember { AppPreferences(context) }

    val themeMode by AppThemeState.themeMode.collectAsState()
    val dynamicColor by AppThemeState.dynamicColor.collectAsState()
    val pwaSortOrder by AppThemeState.pwaSortOrder.collectAsState()
    val shortcutMenuEnabled by AppThemeState.shortcutMenuEnabled.collectAsState()

    val repository = remember { PwaRepository.getInstance(context) }
    val pwaList by repository.pwaList.collectAsState()
    val scope = rememberCoroutineScope()
    val includedCount = pwaList.count { it.isPinnedToShortcuts }

    var defaultImmersive by remember { mutableStateOf(prefs.defaultImmersiveStatusBar) }
    var defaultAllowMulti by remember { mutableStateOf(prefs.defaultAllowMultipleWindows) }
    var defaultFloatingHandle by remember { mutableStateOf(prefs.defaultFloatingToolHandle) }
    var defaultSplash by remember { mutableStateOf(prefs.defaultSplashScreen) }

    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    var isIgnoringBattery by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
            } else true
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    isIgnoringBattery = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val languageOptions = listOf(
        ExpressiveChoice(AppLanguageOption.SYSTEM, stringResource(R.string.language_system)),
        ExpressiveChoice(AppLanguageOption.SIMPLIFIED_CHINESE, stringResource(R.string.language_chinese)),
        ExpressiveChoice(AppLanguageOption.ENGLISH, stringResource(R.string.language_english))
    )
    val themeOptions = listOf(
        ExpressiveChoice(AppThemeMode.FOLLOW_SYSTEM, stringResource(R.string.pref_theme_system)),
        ExpressiveChoice(AppThemeMode.LIGHT, stringResource(R.string.pref_theme_light)),
        ExpressiveChoice(AppThemeMode.DARK, stringResource(R.string.pref_theme_dark))
    )
    val sortRowOne = listOf(
        ExpressiveChoice(PwaSortOrder.MANUAL, stringResource(R.string.sort_manual)),
        ExpressiveChoice(PwaSortOrder.LAST_OPENED, stringResource(R.string.sort_last_opened))
    )
    val sortRowTwo = listOf(
        ExpressiveChoice(PwaSortOrder.NAME, stringResource(R.string.sort_name)),
        ExpressiveChoice(PwaSortOrder.CREATED_AT, stringResource(R.string.sort_created_at))
    )

    ExpressiveOverlayScreen(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        titleBar = {
            ExpressivePageHeader(
                title = stringResource(R.string.settings_title),
                onBack = onBack
            )
        }
    ) { overlayPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(
                    top = overlayPadding.calculateTopPadding() + 4.dp,
                    bottom = 32.dp
                ),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            ProjectHeroCard(
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE,
                repoUrl = GITHUB_REPO_URL,
                onOpenRepo = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_REPO_URL)))
                    } catch (_: Exception) {}
                },
                onCopyRepo = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Zero PWA Repo", GITHUB_REPO_URL))
                    Toast.makeText(context, context.getString(R.string.settings_repo_copied), Toast.LENGTH_SHORT).show()
                }
            )

            ExpressiveSectionHeader(
                title = stringResource(R.string.language_title),
                icon = Icons.Default.Language
            )
            ExpressiveCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.language_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ExpressiveChoiceGroup(
                        options = languageOptions,
                        selected = selectedLanguage,
                        onSelected = { option ->
                            selectedLanguage = option
                            AppLanguage.set(context, option)
                        }
                    )
                }
            }

            ExpressiveSectionHeader(
                title = stringResource(R.string.settings_appearance),
                icon = Icons.Default.Palette
            )
            ExpressiveCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_theme_mode),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    ExpressiveChoiceGroup(
                        options = themeOptions,
                        selected = themeMode,
                        onSelected = { mode -> AppThemeState.setThemeMode(context, mode) }
                    )
                    ExpressiveDivider()
                    ExpressiveSwitchRow(
                        title = stringResource(R.string.settings_dynamic_color),
                        subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            stringResource(R.string.settings_dynamic_color_desc)
                        } else {
                            stringResource(R.string.settings_dynamic_color_req)
                        },
                        icon = Icons.Default.ColorLens,
                        checked = dynamicColor,
                        enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                        onCheckedChange = { AppThemeState.setDynamicColor(context, it) }
                    )
                }
            }

            ExpressiveSectionHeader(
                title = stringResource(R.string.settings_pwa_defaults),
                icon = Icons.Default.Tune
            )
            ExpressiveCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ExpressiveSwitchRow(
                        title = stringResource(R.string.settings_def_immersive),
                        subtitle = stringResource(R.string.settings_def_immersive_desc),
                        icon = Icons.Default.Layers,
                        checked = defaultImmersive,
                        onCheckedChange = {
                            defaultImmersive = it
                            prefs.defaultImmersiveStatusBar = it
                        }
                    )
                    ExpressiveDivider()
                    ExpressiveSwitchRow(
                        title = stringResource(R.string.settings_def_floating),
                        subtitle = stringResource(R.string.settings_def_floating_desc),
                        icon = Icons.Default.Tune,
                        checked = defaultFloatingHandle,
                        onCheckedChange = {
                            defaultFloatingHandle = it
                            prefs.defaultFloatingToolHandle = it
                        }
                    )
                    ExpressiveDivider()
                    ExpressiveSwitchRow(
                        title = stringResource(R.string.settings_def_splash),
                        subtitle = stringResource(R.string.settings_def_splash_desc),
                        icon = Icons.Default.HourglassEmpty,
                        checked = defaultSplash,
                        onCheckedChange = {
                            defaultSplash = it
                            prefs.defaultSplashScreen = it
                        }
                    )
                    ExpressiveDivider()
                    ExpressiveSwitchRow(
                        title = stringResource(R.string.settings_def_multi_window),
                        subtitle = stringResource(R.string.settings_def_multi_window_desc),
                        icon = Icons.Default.OpenInBrowser,
                        checked = defaultAllowMulti,
                        onCheckedChange = {
                            defaultAllowMulti = it
                            prefs.defaultAllowMultipleWindows = it
                        }
                    )
                    ExpressiveDivider()
                    Text(
                        text = stringResource(R.string.settings_def_sort_order),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.settings_def_sort_order_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ExpressiveChoiceGroup(
                        options = sortRowOne,
                        selected = pwaSortOrder,
                        onSelected = { order -> AppThemeState.setSortOrder(context, order) }
                    )
                    ExpressiveChoiceGroup(
                        options = sortRowTwo,
                        selected = pwaSortOrder,
                        onSelected = { order -> AppThemeState.setSortOrder(context, order) }
                    )
                }
            }

            ExpressiveSectionHeader(
                title = stringResource(R.string.settings_shortcut_menu),
                icon = Icons.Default.TouchApp
            )
            ExpressiveCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ExpressiveSwitchRow(
                        title = stringResource(R.string.settings_enable_shortcut_menu),
                        subtitle = stringResource(R.string.settings_enable_shortcut_menu_desc),
                        icon = Icons.Default.TouchApp,
                        checked = shortcutMenuEnabled,
                        onCheckedChange = { AppThemeState.setShortcutMenuEnabled(context, it) }
                    )
                    ExpressiveDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.settings_shortcut_menu_count, includedCount, pwaList.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (includedCount > 0) {
                            ExpressivePillTag(
                                text = "$includedCount / ${pwaList.size}",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.settings_shortcut_menu_tip),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { scope.launch { repository.setAllPinnedToShortcuts(true) } },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            enabled = shortcutMenuEnabled && pwaList.any { !it.isPinnedToShortcuts },
                            shape = CircleShape
                        ) {
                            Text(
                                text = stringResource(R.string.settings_shortcut_add_all),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = { scope.launch { repository.setAllPinnedToShortcuts(false) } },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            enabled = shortcutMenuEnabled && includedCount > 0,
                            shape = CircleShape
                        ) {
                            Text(
                                text = stringResource(R.string.settings_shortcut_remove_all),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    }
                    if (shortcutMenuEnabled && includedCount == 0 && pwaList.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.settings_shortcut_menu_empty),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            ExpressiveSectionHeader(
                title = stringResource(R.string.settings_bg_keepalive),
                icon = Icons.Default.BatteryChargingFull
            )
            ExpressiveCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { requestIgnoreBatteryOptimization(context, isIgnoringBattery) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ExpressiveIconBadge(
                            icon = if (isIgnoringBattery) Icons.Default.CheckCircle else Icons.Default.Bolt,
                            size = 40.dp,
                            iconSize = 20.dp,
                            shape = RoundedCornerShape(14.dp),
                            containerColor = if (isIgnoringBattery) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = if (isIgnoringBattery) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stringResource(R.string.settings_ignore_battery),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isIgnoringBattery) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    ExpressivePillTag(
                                        text = stringResource(R.string.settings_ignore_battery_active),
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            Text(
                                text = if (isIgnoringBattery) {
                                    stringResource(R.string.settings_ignore_battery_active_desc)
                                } else {
                                    stringResource(R.string.settings_ignore_battery_inactive_desc)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isIgnoringBattery,
                            onCheckedChange = { requestIgnoreBatteryOptimization(context, false) }
                        )
                    }
                    ExpressiveDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ExpressiveIconBadge(
                            icon = Icons.Default.Tune,
                            size = 40.dp,
                            iconSize = 20.dp,
                            shape = RoundedCornerShape(14.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_pulse_title),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.settings_pulse_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ExpressivePillTag(
                            text = stringResource(R.string.settings_built_in),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            ExpressiveSectionHeader(
                title = stringResource(R.string.settings_about),
                icon = Icons.Default.Info
            )
            ExpressiveCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AboutInfoRow(title = stringResource(R.string.settings_developer), value = "Letter (NevermindZZT)")
                    ExpressiveDivider()
                    AboutInfoRow(title = stringResource(R.string.settings_arch), value = "Compose · Material 3 Expressive · Kotlin 2.2")
                    ExpressiveDivider()
                    AboutInfoRow(title = stringResource(R.string.settings_build_env), value = "AGP 9.1.1 · Gradle 9.3.1 · SDK 37")
                    ExpressiveDivider()
                    AboutInfoRow(title = stringResource(R.string.settings_license), value = "MIT License")
                }
            }
        }
    }
}

private fun requestIgnoreBatteryOptimization(context: Context, alreadyIgnoring: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
    if (alreadyIgnoring) {
        Toast.makeText(context, context.getString(R.string.settings_battery_active_toast), Toast.LENGTH_SHORT).show()
        return
    }
    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (_: Exception) {}
    }
}

@Composable
private fun ProjectHeroCard(
    versionName: String,
    versionCode: Int,
    repoUrl: String,
    onOpenRepo: () -> Unit,
    onCopyRepo: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(ExpressiveBrandGradient)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 16.dp)
                .size(132.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.11f))
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Web,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    ExpressivePillTag(
                        text = "v$versionName ($versionCode)",
                        containerColor = Color.White.copy(alpha = 0.18f),
                        contentColor = Color.White
                    )
                }
            }
            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.88f)
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpenRepo),
                shape = RoundedCornerShape(22.dp),
                color = Color.White.copy(alpha = 0.16f),
                contentColor = Color.White
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Code,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_repo_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = repoUrl,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    ExpressiveIconButton(
                        icon = Icons.Default.ContentCopy,
                        contentDescription = stringResource(R.string.handle_copy),
                        onClick = onCopyRepo,
                        size = 36.dp,
                        iconSize = 18.dp,
                        shape = CircleShape,
                        containerColor = Color.White.copy(alpha = 0.16f),
                        contentColor = Color.White
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    ExpressiveIconButton(
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.handle_browser),
                        onClick = onOpenRepo,
                        size = 36.dp,
                        iconSize = 18.dp,
                        shape = CircleShape,
                        containerColor = Color.White.copy(alpha = 0.16f),
                        contentColor = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutInfoRow(
    title: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = androidx.compose.ui.text.style.TextAlign.End
        )
    }
}
