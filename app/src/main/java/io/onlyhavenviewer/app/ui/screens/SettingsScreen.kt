package io.onlyhavenviewer.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.onlyhavenviewer.app.BuildConfig
import io.onlyhavenviewer.app.data.prefs.ReaderMode
import io.onlyhavenviewer.app.data.prefs.UserSettings
import io.onlyhavenviewer.app.ui.components.AngelBrandMark
import io.onlyhavenviewer.app.ui.components.BrandHeaderRow
import io.onlyhavenviewer.app.ui.components.PillSegmentSelector
import io.onlyhavenviewer.app.ui.components.StatusPill
import io.onlyhavenviewer.app.ui.components.formatRelativeTime
import io.onlyhavenviewer.app.ui.theme.Creme
import io.onlyhavenviewer.app.ui.theme.OnlyHavenRadius
import io.onlyhavenviewer.app.ui.theme.OnlyHavenTokens
import io.onlyhavenviewer.app.ui.theme.OutlineSoft
import io.onlyhavenviewer.app.ui.theme.OutlineSubtle
import io.onlyhavenviewer.app.ui.theme.PureBlack
import io.onlyhavenviewer.app.ui.theme.Scarlet
import io.onlyhavenviewer.app.ui.theme.SuccessGreen
import io.onlyhavenviewer.app.ui.theme.Surface0
import io.onlyhavenviewer.app.ui.theme.Surface2
import io.onlyhavenviewer.app.ui.theme.Surface3
import io.onlyhavenviewer.app.ui.theme.TextMuted
import io.onlyhavenviewer.app.ui.theme.TextPrimary
import io.onlyhavenviewer.app.ui.theme.TextSecondary
import io.onlyhavenviewer.app.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    settings: UserSettings,
    onOpenLogin: () -> Unit,
    onOpenHistory: () -> Unit,
    onPickFolder: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val hasSession = remember(settings.lastAccountSyncMs, settings.baseUrl) {
        viewModel.hasActiveSession()
    }

    var showDomainDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val raw = viewModel.exportFavoritesJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(raw.toByteArray(Charsets.UTF_8))
                    } ?: error("No se pudo escribir el respaldo")
                }
            }.onSuccess { onMessage("Respaldo exportado") }
                .onFailure { onMessage("Error al exportar: ${it.message}") }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        inp.readBytes().toString(Charsets.UTF_8)
                    } ?: error("No se pudo leer el archivo")
                }
            }.onSuccess { raw -> viewModel.importFavoritesJson(raw, onMessage) }
                .onFailure { onMessage("Error al leer: ${it.message}") }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Surface0)
            .statusBarsPadding(),
    ) {
        BrandHeaderRow(
            title = "Ajustes",
            subtitle = "Cuenta, carpeta de descargas y lector",
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = OnlyHavenTokens.FloatingBarSafeBottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Cuenta y sincronización
            item(key = "sec_account") {
                SettingsGroupCard(title = "Cuenta y sincronización") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Estado de sesión", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                text = if (settings.lastAccountSyncMs > 0L) {
                                    "Última sync: ${formatRelativeTime(settings.lastAccountSyncMs)}"
                                } else {
                                    "Usa tus cookies del WebView para sincronizar favoritos"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        StatusPill(
                            text = if (hasSession) "Activa" else "Sin sesión",
                            containerColor = if (hasSession) Color(0xFF132919) else Surface3,
                            contentColor = if (hasSession) SuccessGreen else Creme,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onOpenLogin,
                            shape = OnlyHavenRadius.Pill,
                            colors = ButtonDefaults.buttonColors(containerColor = Scarlet, contentColor = PureBlack),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Iniciar sesión")
                        }
                        Surface(
                            onClick = { viewModel.syncAccount(onMessage) },
                            shape = OnlyHavenRadius.Pill,
                            color = Surface3,
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(color = Creme, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, tint = Creme, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Sincronizar", style = MaterialTheme.typography.labelLarge, color = Creme)
                            }
                        }
                    }
                }
            }

            // Descargas
            item(key = "sec_downloads") {
                SettingsGroupCard(title = "Descargas y optimización") {
                    SettingsActionRow(
                        icon = Icons.Rounded.FolderOpen,
                        title = "Carpeta de descargas",
                        subtitle = if (settings.hasCustomDownloadFolder) {
                            settings.downloadFolderLabel
                        } else {
                            "Galería / OnlyHavenViewer (predeterminada)"
                        },
                        onClick = onPickFolder,
                    )
                    if (settings.hasCustomDownloadFolder) {
                        TextButton(
                            onClick = { viewModel.setDownloadFolder(null, onMessage) },
                            modifier = Modifier.padding(start = 46.dp, bottom = 4.dp),
                        ) {
                            Text("Restaurar carpeta predeterminada", color = Creme, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    HorizontalDivider(color = OutlineSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Rounded.VideoSettings,
                        title = "Comprimir videos >500 MB",
                        subtitle = "Optimiza automáticamente a <400 MB usando Media3",
                        checked = settings.compressLargeVideos,
                        onCheckedChange = { viewModel.setCompressLargeVideos(it) },
                    )
                }
            }

            // Lector y Feed
            item(key = "sec_reader") {
                SettingsGroupCard(title = "Lector y Feed") {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text("Modo de lectura predeterminado", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Spacer(Modifier.height(8.dp))
                        PillSegmentSelector(
                            options = listOf("Vertical", "Horizontal"),
                            selectedIndex = if (settings.readerMode == ReaderMode.VERTICAL) 0 else 1,
                            onSelect = { idx ->
                                viewModel.setReaderMode(if (idx == 0) ReaderMode.VERTICAL else ReaderMode.HORIZONTAL)
                            },
                        )
                    }
                    HorizontalDivider(color = OutlineSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Rounded.PlayArrow,
                        title = "Reproducción automática",
                        subtitle = "Inicia el primer video al abrir una publicación",
                        checked = settings.autoPlayVideos,
                        onCheckedChange = { viewModel.setAutoPlayVideos(it) },
                    )
                    HorizontalDivider(color = OutlineSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Rounded.VisibilityOff,
                        title = "Ocultar posts sin multimedia",
                        subtitle = "Solo muestra publicaciones con imágenes o videos",
                        checked = settings.hidePostsWithoutImages,
                        onCheckedChange = { viewModel.setHidePostsWithoutImages(it) },
                    )
                    HorizontalDivider(color = OutlineSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Posts por perfil en el Feed", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("${settings.feedPostsPerCreator}", style = MaterialTheme.typography.labelLarge, color = Scarlet)
                        }
                        Slider(
                            value = settings.feedPostsPerCreator.toFloat(),
                            onValueChange = { viewModel.setFeedPostsPerCreator(it.toInt()) },
                            valueRange = 3f..30f,
                            steps = 26,
                            colors = SliderDefaults.colors(thumbColor = Scarlet, activeTrackColor = Scarlet, inactiveTrackColor = Surface3),
                        )
                    }
                }
            }

            // Servidor, Respaldo e Historial
            item(key = "sec_system") {
                SettingsGroupCard(title = "Servidor y datos") {
                    SettingsActionRow(
                        icon = Icons.Rounded.Dns,
                        title = "Dominio base",
                        subtitle = settings.normalizedBaseUrl,
                        onClick = { showDomainDialog = true },
                    )
                    HorizontalDivider(color = OutlineSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Rounded.History,
                        title = "Historial de navegación",
                        subtitle = "Consulta o limpia perfiles y posts visitados",
                        onClick = onOpenHistory,
                    )
                    HorizontalDivider(color = OutlineSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Rounded.FileUpload,
                        title = "Exportar favoritos (JSON)",
                        subtitle = "Guarda una copia de tus perfiles y carpetas",
                        onClick = { exportLauncher.launch("onlyhaven_favoritos.json") },
                    )
                    HorizontalDivider(color = OutlineSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Rounded.FileDownload,
                        title = "Importar favoritos (JSON)",
                        subtitle = "Fusiona un respaldo existente sin perder datos",
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    )
                    HorizontalDivider(color = OutlineSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Rounded.CleaningServices,
                        title = "Limpiar caché y cookies",
                        subtitle = "Cierra sesión en el WebView y vacía la caché HTTP",
                        onClick = { viewModel.clearCacheAndCookies(onMessage) },
                    )
                }
            }

            // Pie de marca
            item(key = "brand_footer") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AngelBrandMark(size = 44.dp)
                    Spacer(Modifier.height(6.dp))
                    Text("OnlyHavenViewer v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelMedium, color = Creme)
                    Text("Prefijos automáticos · Optimización <400 MB", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
        }
    }

    if (showDomainDialog) {
        var domainDraft by remember(settings.normalizedBaseUrl) { mutableStateOf(settings.normalizedBaseUrl) }
        AlertDialog(
            onDismissRequest = { showDomainDialog = false },
            containerColor = Surface2,
            titleContentColor = TextPrimary,
            title = { Text("Dominio base") },
            text = {
                OutlinedTextField(
                    value = domainDraft,
                    onValueChange = { domainDraft = it },
                    singleLine = true,
                    shape = OnlyHavenRadius.Pill,
                    placeholder = { Text("https://cum.st", color = TextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Surface3,
                        unfocusedContainerColor = Surface3,
                        focusedBorderColor = Scarlet,
                        unfocusedBorderColor = OutlineSoft,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDomainDialog = false
                        viewModel.setBaseUrl(domainDraft, onMessage)
                    },
                ) { Text("Guardar", color = Scarlet) }
            },
            dismissButton = {
                TextButton(onClick = { showDomainDialog = false }) { Text("Cancelar", color = Creme) }
            },
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = Creme,
            modifier = Modifier.padding(start = 6.dp),
        )
        Surface(
            shape = OnlyHavenRadius.Card,
            color = Surface2,
            border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(onClick = onClick, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = Scarlet, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextMuted)
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Scarlet, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PureBlack,
                checkedTrackColor = Scarlet,
                uncheckedThumbColor = Creme,
                uncheckedTrackColor = Surface3,
                uncheckedBorderColor = OutlineSoft,
            ),
        )
    }
}
