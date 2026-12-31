package io.onlyhavenviewer.app.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.onlyhavenviewer.app.data.model.ContentFilterOption
import io.onlyhavenviewer.app.data.model.ExploreFilter
import io.onlyhavenviewer.app.data.model.GenderFilterOption
import io.onlyhavenviewer.app.data.model.ServiceFilterOption
import io.onlyhavenviewer.app.data.model.SortOption
import io.onlyhavenviewer.app.data.prefs.UserSettings
import io.onlyhavenviewer.app.ui.components.CreatorGridCard
import io.onlyhavenviewer.app.ui.components.EmptyStateBox
import io.onlyhavenviewer.app.ui.components.ErrorStateBox
import io.onlyhavenviewer.app.ui.components.LoadingStateBox
import io.onlyhavenviewer.app.ui.viewmodel.ExploreViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(
    viewModel: ExploreViewModel,
    settings: UserSettings,
    onOpenCreator: (service: String, creatorId: String) -> Unit,
    onOpenWebView: (url: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val favoriteKeys by viewModel.favoriteCreatorKeys.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var showFilterSheet by remember { mutableStateOf(false) }

    val gridState = rememberLazyGridState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val layout = gridState.layoutInfo
            val totalItems = layout.totalItemsCount
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisible >= totalItems - 6
        }
    }

    LaunchedEffect(shouldLoadMore, state.hasMore, state.isLoading, state.isLoadingMore) {
        if (shouldLoadMore && state.hasMore && !state.isLoading && !state.isLoadingMore) {
            viewModel.loadMore()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Explorar", style = MaterialTheme.typography.titleLarge)
                        if (state.total > 0) {
                            Text(
                                text = "${state.total} creadores",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showFilterSheet = true }) {
                        val activeCount = state.filter.activeFilterCount
                        if (activeCount > 0) {
                            BadgedBox(badge = { Badge { Text(activeCount.toString()) } }) {
                                Icon(Icons.Rounded.Tune, contentDescription = "Filtros")
                            }
                        } else {
                            Icon(Icons.Rounded.Tune, contentDescription = "Filtros")
                        }
                    }
                    IconButton(onClick = { viewModel.refresh(forceRefresh = true) }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Recargar")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::updateQuery,
                placeholder = { Text("Buscar creador...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    Row {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = {
                                viewModel.updateQuery("")
                                viewModel.refresh()
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Limpiar")
                            }
                        }
                        IconButton(onClick = {
                            keyboard?.hide()
                            viewModel.refresh()
                        }) {
                            Icon(Icons.Rounded.Search, contentDescription = "Buscar")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    viewModel.refresh()
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(ServiceFilterOption.entries) { serviceOpt ->
                    FilterChip(
                        selected = state.filter.service == serviceOpt,
                        onClick = {
                            viewModel.applyFilter(state.filter.copy(service = serviceOpt))
                        },
                        label = { Text(serviceOpt.label) },
                    )
                }
            }

            when {
                state.isLoading && state.items.isEmpty() -> {
                    LoadingStateBox("Cargando creadores...")
                }
                state.error != null && state.items.isEmpty() -> {
                    ErrorStateBox(
                        message = state.error.orEmpty(),
                        onRetry = { viewModel.refresh(forceRefresh = true) },
                        onOpenWebView = if (state.suggestWebView) {
                            { onOpenWebView(settings.normalizedBaseUrl) }
                        } else null,
                    )
                }
                state.items.isEmpty() -> {
                    EmptyStateBox(
                        icon = Icons.Rounded.Explore,
                        title = "Sin resultados",
                        subtitle = "Prueba con otro nombre o ajusta los filtros.",
                    )
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 156.dp),
                        state = gridState,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.items, key = { it.key }) { creator ->
                            CreatorGridCard(
                                creator = creator,
                                settings = settings,
                                isFavorite = creator.key in favoriteKeys,
                                onClick = { onOpenCreator(creator.service, creator.id) },
                                onToggleFavorite = {
                                    viewModel.toggleFavorite(creator) { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                },
                            )
                        }

                        if (state.isLoadingMore) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var draft by remember(state.filter) { mutableStateOf(state.filter) }

        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Filtros de búsqueda", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { draft = ExploreFilter() }) {
                        Text("Restablecer")
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Text("Ordenar por", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SortOption.entries.forEach { opt ->
                        FilterChip(
                            selected = draft.sort == opt,
                            onClick = { draft = draft.copy(sort = opt) },
                            label = { Text(opt.label) },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Servicio", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ServiceFilterOption.entries.forEach { opt ->
                        FilterChip(
                            selected = draft.service == opt,
                            onClick = { draft = draft.copy(service = opt) },
                            label = { Text(opt.label) },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Categoría / género", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GenderFilterOption.entries.forEach { opt ->
                        FilterChip(
                            selected = draft.gender == opt,
                            onClick = { draft = draft.copy(gender = opt) },
                            label = { Text(opt.label) },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Contenido", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ContentFilterOption.entries.forEach { opt ->
                        FilterChip(
                            selected = draft.content == opt,
                            onClick = { draft = draft.copy(content = opt) },
                            label = { Text(opt.label) },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = draft.tag,
                    onValueChange = { draft = draft.copy(tag = it) },
                    label = { Text("Tag slugs (separados por comas)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { showFilterSheet = false },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = {
                            showFilterSheet = false
                            viewModel.applyFilter(draft)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Aplicar")
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
