package io.onlyhavenviewer.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.onlyhavenviewer.app.data.model.ContentFilterOption
import io.onlyhavenviewer.app.data.model.CreatorSummary
import io.onlyhavenviewer.app.data.model.ExploreFilter
import io.onlyhavenviewer.app.data.model.GenderFilterOption
import io.onlyhavenviewer.app.data.model.ServiceFilterOption
import io.onlyhavenviewer.app.data.model.SortOption
import io.onlyhavenviewer.app.data.model.resolveMediaUrl
import io.onlyhavenviewer.app.data.prefs.UserSettings
import io.onlyhavenviewer.app.ui.components.BrandHeaderRow
import io.onlyhavenviewer.app.ui.components.EmptyStateBox
import io.onlyhavenviewer.app.ui.components.ErrorStateBox
import io.onlyhavenviewer.app.ui.components.LoadingStateBox
import io.onlyhavenviewer.app.ui.components.ProfileAvatar
import io.onlyhavenviewer.app.ui.components.ServiceBadgePill
import io.onlyhavenviewer.app.ui.components.formatCountCompact
import io.onlyhavenviewer.app.ui.theme.Creme
import io.onlyhavenviewer.app.ui.theme.OnlyHavenRadius
import io.onlyhavenviewer.app.ui.theme.OnlyHavenTokens
import io.onlyhavenviewer.app.ui.theme.OutlineSoft
import io.onlyhavenviewer.app.ui.theme.PureBlack
import io.onlyhavenviewer.app.ui.theme.Scarlet
import io.onlyhavenviewer.app.ui.theme.ScarletContainer
import io.onlyhavenviewer.app.ui.theme.Surface0
import io.onlyhavenviewer.app.ui.theme.Surface1
import io.onlyhavenviewer.app.ui.theme.Surface2
import io.onlyhavenviewer.app.ui.theme.Surface3
import io.onlyhavenviewer.app.ui.theme.TextMuted
import io.onlyhavenviewer.app.ui.theme.TextPrimary
import io.onlyhavenviewer.app.ui.theme.TextSecondary
import io.onlyhavenviewer.app.ui.viewmodel.ExploreViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    viewModel: ExploreViewModel,
    settings: UserSettings,
    onOpenCreator: (service: String, creatorId: String) -> Unit,
    onOpenHistory: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val favKeys by viewModel.favoriteCreatorKeys.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    var showFiltersSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Surface0)
            .statusBarsPadding(),
    ) {
        BrandHeaderRow(
            title = "Explorar",
            subtitle = if (uiState.total > 0) "${formatCountCompact(uiState.total)} perfiles indexados" else "Busca perfiles y creadores",
            actions = {
                IconButton(onClick = onOpenHistory) {
                    Icon(Icons.Rounded.History, contentDescription = "Historial", tint = Creme)
                }
            },
        )

        // Barra de búsqueda tipo píldora + botón de filtros
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = uiState.query,
                onValueChange = { viewModel.updateQuery(it) },
                placeholder = { Text("Nombre o @usuario…", color = TextMuted) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Creme) },
                trailingIcon = {
                    if (uiState.query.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                viewModel.updateQuery("")
                                viewModel.search(reset = true)
                            },
                        ) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Limpiar", tint = TextSecondary)
                        }
                    }
                },
                singleLine = true,
                shape = OnlyHavenRadius.Pill,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus()
                        viewModel.search(reset = true, forceRefresh = true)
                    },
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Surface2,
                    unfocusedContainerColor = Surface2,
                    focusedBorderColor = Scarlet,
                    unfocusedBorderColor = OutlineSoft,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = Scarlet,
                ),
                modifier = Modifier.weight(1f),
            )

            Surface(
                onClick = { showFiltersSheet = true },
                shape = CircleShape,
                color = if (uiState.filter.activeFilterCount > 0) Scarlet else Surface2,
                border = BorderStroke(
                    OnlyHavenTokens.HairlineBorder,
                    if (uiState.filter.activeFilterCount > 0) Scarlet else OutlineSoft,
                ),
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Filtros",
                        tint = if (uiState.filter.activeFilterCount > 0) PureBlack else TextPrimary,
                    )
                }
            }
        }

        // Chips rápidos de servicio
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(ServiceFilterOption.entries) { serviceOpt ->
                val selected = uiState.filter.service == serviceOpt
                FilterChip(
                    selected = selected,
                    onClick = {
                        viewModel.applyFilter(uiState.filter.copy(service = serviceOpt))
                    },
                    label = { Text(serviceOpt.label) },
                    shape = OnlyHavenRadius.Pill,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Surface2,
                        labelColor = TextSecondary,
                        selectedContainerColor = ScarletContainer,
                        selectedLabelColor = Scarlet,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = OutlineSoft,
                        selectedBorderColor = Scarlet,
                    ),
                )
            }
            if (uiState.filter.activeFilterCount > 0) {
                item {
                    TextButton(onClick = { viewModel.resetFilters() }) {
                        Text("Limpiar (${uiState.filter.activeFilterCount})", color = Creme)
                    }
                }
            }
        }

        when {
            uiState.isLoading && uiState.items.isEmpty() -> LoadingStateBox(label = "Buscando perfiles…")
            !uiState.error.isNullOrBlank() && uiState.items.isEmpty() -> ErrorStateBox(
                message = uiState.error.orEmpty(),
                onRetry = { viewModel.search(reset = true, forceRefresh = true) },
                modifier = Modifier.padding(bottom = OnlyHavenTokens.FloatingBarSafeBottomPadding),
            )
            uiState.items.isEmpty() -> EmptyStateBox(
                icon = Icons.Rounded.Search,
                title = "Sin resultados",
                subtitle = "Prueba con otro nombre o ajusta los filtros activos.",
                primaryActionLabel = "Restablecer filtros",
                onPrimaryAction = {
                    viewModel.updateQuery("")
                    viewModel.resetFilters()
                },
                modifier = Modifier.padding(bottom = OnlyHavenTokens.FloatingBarSafeBottomPadding),
            )
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = OnlyHavenTokens.FloatingBarSafeBottomPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(uiState.items, key = { it.key }) { creator ->
                        CreatorRowCard(
                            creator = creator,
                            settings = settings,
                            isFavorite = favKeys.contains(creator.key),
                            onClick = { onOpenCreator(creator.service, creator.id) },
                            onToggleFavorite = { viewModel.toggleCreatorFavorite(creator, onMessage) },
                        )
                    }

                    if (uiState.hasMore) {
                        item(key = "load_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (uiState.isLoadingMore) {
                                    CircularProgressIndicator(
                                        color = Scarlet,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(28.dp),
                                    )
                                } else {
                                    Button(
                                        onClick = { viewModel.search(reset = false) },
                                        shape = OnlyHavenRadius.Pill,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Surface2,
                                            contentColor = Creme,
                                        ),
                                        border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
                                    ) {
                                        Text("Cargar más perfiles")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFiltersSheet) {
        ExploreFilterSheet(
            currentFilter = uiState.filter,
            onDismiss = { showFiltersSheet = false },
            onApply = { next ->
                showFiltersSheet = false
                viewModel.applyFilter(next)
            },
        )
    }
}

@Composable
private fun CreatorRowCard(
    creator: CreatorSummary,
    settings: UserSettings,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val avatarUrl = resolveMediaUrl(
        creator.avatarPath,
        settings.normalizedBaseUrl,
        settings.imgUrl,
        settings.cdnUrl,
    )
    Surface(
        onClick = onClick,
        shape = OnlyHavenRadius.CardCompact,
        color = Surface2,
        border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileAvatar(url = avatarUrl, name = creator.name, size = 54.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = creator.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!creator.handle.isNullOrBlank()) {
                    Text(
                        text = "@${creator.handle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ServiceBadgePill(service = creator.service)
                    if (creator.postCount != null && creator.postCount > 0) {
                        Text(
                            text = "${creator.postCount} posts",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                }
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = "Favorito",
                    tint = if (isFavorite) Scarlet else Creme,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ExploreFilterSheet(
    currentFilter: ExploreFilter,
    onDismiss: () -> Unit,
    onApply: (ExploreFilter) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(currentFilter) { mutableStateOf(currentFilter) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = OnlyHavenRadius.BottomSheet,
        containerColor = Surface1,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Filtros de búsqueda", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                TextButton(onClick = { draft = ExploreFilter() }) {
                    Text("Reiniciar", color = Creme)
                }
            }

            FilterSectionLabel("Ordenar por")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SortOption.entries.forEach { opt ->
                    SelectableFilterPill(
                        label = opt.label,
                        selected = draft.sort == opt,
                        onClick = { draft = draft.copy(sort = opt) },
                    )
                }
            }

            FilterSectionLabel("Servicio")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ServiceFilterOption.entries.forEach { opt ->
                    SelectableFilterPill(
                        label = opt.label,
                        selected = draft.service == opt,
                        onClick = { draft = draft.copy(service = opt) },
                    )
                }
            }

            FilterSectionLabel("Categoría")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GenderFilterOption.entries.forEach { opt ->
                    SelectableFilterPill(
                        label = opt.label,
                        selected = draft.gender == opt,
                        onClick = { draft = draft.copy(gender = opt) },
                    )
                }
            }

            FilterSectionLabel("Contenido")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ContentFilterOption.entries.forEach { opt ->
                    SelectableFilterPill(
                        label = opt.label,
                        selected = draft.content == opt,
                        onClick = { draft = draft.copy(content = opt) },
                    )
                }
            }

            FilterSectionLabel("Etiqueta (tag exacto)")
            OutlinedTextField(
                value = draft.tag,
                onValueChange = { draft = draft.copy(tag = it) },
                placeholder = { Text("Ej: cosplay, fitness…", color = TextMuted) },
                singleLine = true,
                shape = OnlyHavenRadius.Pill,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Surface2,
                    unfocusedContainerColor = Surface2,
                    focusedBorderColor = Scarlet,
                    unfocusedBorderColor = OutlineSoft,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = { onApply(draft) },
                shape = OnlyHavenRadius.Pill,
                colors = ButtonDefaults.buttonColors(containerColor = Scarlet, contentColor = PureBlack),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text("Aplicar filtros")
            }
        }
    }
}

@Composable
private fun FilterSectionLabel(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleSmall, color = Creme)
}

@Composable
private fun SelectableFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = OnlyHavenRadius.Pill,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Surface2,
            labelColor = TextSecondary,
            selectedContainerColor = Scarlet,
            selectedLabelColor = PureBlack,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = OutlineSoft,
            selectedBorderColor = Scarlet,
        ),
    )
}
