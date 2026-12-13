package com.frootsnoops.brickognize.ui.bins

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.frootsnoops.brickognize.R
import com.frootsnoops.brickognize.domain.model.BinLocation
import com.frootsnoops.brickognize.domain.model.BrickItem
import com.frootsnoops.brickognize.ui.components.BrickPartImage
import com.frootsnoops.brickognize.ui.components.ErrorCard
import com.frootsnoops.brickognize.ui.components.PartCard
import com.frootsnoops.brickognize.ui.preview.LightDarkPreviews
import com.frootsnoops.brickognize.ui.preview.PreviewSamples
import com.frootsnoops.brickognize.ui.theme.BrickognizeTheme
import java.util.Locale
import com.frootsnoops.brickognize.util.naturalSortComparator

enum class BinListSortOption {
    ALPHABETICAL,
    LAST_MODIFIED
}

@Composable
fun BinsScreen(
    onNavigateBack: () -> Unit,
    viewModel: BinsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val exportSubject = stringResource(R.string.bins_export_subject)
    val exportChooserTitle = stringResource(R.string.bins_export_chooser_title)

    BackHandler(enabled = uiState.selectedBin != null) {
        viewModel.clearSelection()
    }
    
    // File picker for import
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { viewModel.importBinLocations(it) }
    }
    
    // Handle export messages
    LaunchedEffect(uiState.exportMessage) {
        uiState.exportMessage?.let {
            viewModel.clearExportMessage()
        }
    }

    LaunchedEffect(uiState.exportFileUri) {
        uiState.exportFileUri?.let { uri ->
            context.startActivity(exportShareChooser(uri, exportSubject, exportChooserTitle))
            viewModel.clearExportFileUri()
        }
    }
    
    // Show import message
    uiState.importMessage?.let { message ->
        LaunchedEffect(message) {
            kotlinx.coroutines.delay(3000)
            viewModel.clearImportMessage()
        }
    }

    BinsContent(
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        onExport = { viewModel.exportBinLocations() },
        onImport = { importLauncher.launch("application/json") },
        onDismissError = { viewModel.clearError() },
        onSelectBin = { viewModel.selectBin(it) },
        onDeleteBin = { viewModel.deleteBin(it) },
        onClearSelection = { viewModel.clearSelection() },
        onDeletePart = { viewModel.deletePart(it) }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BinsContent(
    uiState: BinsUiState,
    onNavigateBack: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onDismissError: () -> Unit,
    onSelectBin: (BinLocation) -> Unit,
    onDeleteBin: (BinLocation) -> Unit,
    onClearSelection: () -> Unit,
    onDeletePart: (BrickItem) -> Unit
) {
    val binsListState = rememberLazyListState()
    var showMenu by remember { mutableStateOf(false) }
    var selectedSort by rememberSaveable { mutableStateOf(BinListSortOption.ALPHABETICAL) }
    val sortedBins = remember(uiState.bins, uiState.binLastModifiedAt, selectedSort) {
        when (selectedSort) {
            BinListSortOption.ALPHABETICAL -> uiState.bins.sortedWith(compareBy(naturalSortComparator) { it.binLocation.label })
            BinListSortOption.LAST_MODIFIED -> uiState.bins.sortedByDescending { binWithCount ->
                uiState.binLastModifiedAt[binWithCount.binLocation.id] ?: binWithCount.binLocation.createdAt
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.bin_locations)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.bins_export)) },
                            onClick = {
                                showMenu = false
                                onExport()
                            },
                            leadingIcon = {
                                Icon(Icons.Default.FileUpload, contentDescription = null)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.bins_import)) },
                            onClick = {
                                showMenu = false
                                onImport()
                            },
                            leadingIcon = {
                                Icon(Icons.Default.FileDownload, contentDescription = null)
                            }
                        )
                    }
                }
            )
        },
        snackbarHost = {
            val error = uiState.error
            if (error != null) {
                ErrorCard(error = error, onDismiss = onDismissError)
            } else {
                uiState.importMessage?.let { message ->
                    Snackbar(
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(message)
                    }
                }
            }
        }
    ) { paddingValues ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            
            uiState.bins.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Inventory2,
                            contentDescription = null,
                            modifier = Modifier.size(80.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.bins_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.bins_empty_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            
            else -> {
                val selectedBin = uiState.selectedBin
                if (selectedBin != null) {
                    // Show parts in selected bin
                    BinDetailsView(
                        bin = selectedBin,
                        parts = uiState.partsInSelectedBin,
                        isLoadingParts = uiState.isLoadingBinParts,
                        onBack = onClearSelection,
                        onDeletePart = onDeletePart
                    )
                } else {
                    // Show bins list
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues),
                        state = binsListState,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.sort_by),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    FilterChip(
                                        selected = selectedSort == BinListSortOption.ALPHABETICAL,
                                        onClick = { selectedSort = BinListSortOption.ALPHABETICAL },
                                        label = { Text(stringResource(R.string.sort_alphabetical)) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilterChip(
                                        selected = selectedSort == BinListSortOption.LAST_MODIFIED,
                                        onClick = { selectedSort = BinListSortOption.LAST_MODIFIED },
                                        label = { Text(stringResource(R.string.sort_last_modified)) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                HorizontalDivider()
                            }
                        }

                        items(sortedBins) { binWithCount ->
                            BinCard(
                                bin = binWithCount.binLocation,
                                partCount = binWithCount.partCount,
                                previewParts = binWithCount.previewParts,
                                onClick = { onSelectBin(binWithCount.binLocation) },
                                onDelete = { onDeleteBin(binWithCount.binLocation) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Helper function to share the exported JSON file
 */
private fun exportShareChooser(uri: Uri, subject: String, chooserTitle: String): Intent {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, subject)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return Intent.createChooser(shareIntent, chooserTitle)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BinCard(
    bin: BinLocation,
    partCount: Int,
    previewParts: List<BrickItem> = emptyList(),
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }
    
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.bins_delete_title)) },
            text = { 
                Text(stringResource(R.string.bins_delete_message, bin.label.uppercase(Locale.getDefault())))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete()
                        showDeleteConfirm = false
                    }
                ) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    showDeleteConfirm = true
                }
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (previewParts.isNotEmpty()) 12.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Inventory2,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = bin.label.uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    bin.description?.let { desc ->
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    
                    Text(
                        text = pluralStringResource(R.plurals.bins_part_count, partCount, partCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }

                IconButton(
                    onClick = { showDeleteConfirm = true }
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.bins_delete_bin, bin.label),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            
            // Preview images of parts (limited to 5)
            if (previewParts.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    previewParts.forEach { part ->
                        Card(
                            modifier = Modifier.size(50.dp),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            val sizePx = with(androidx.compose.ui.platform.LocalDensity.current) { 50.dp.roundToPx() }
                            BrickPartImage(
                                part = part,
                                modifier = Modifier.fillMaxSize(),
                                sizePx = sizePx
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BinDetailsView(
    bin: BinLocation,
    parts: List<BrickItem>,
    isLoadingParts: Boolean,
    onBack: () -> Unit,
    onDeletePart: (BrickItem) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(bin.label.uppercase(Locale.getDefault())) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            bin.description?.let { desc ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        )
                    ) {
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            
            if (isLoadingParts) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (parts.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.bins_detail_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(parts) { part ->
                    PartCard(part = part, onDelete = { onDeletePart(part) })
                }
            }
        }
    }
}

@LightDarkPreviews
@Composable
private fun BinsListPreview() {
    BinsContentPreview(
        BinsUiState(
            bins = listOf(
                BinWithCount(PreviewSamples.binA1, partCount = 3, previewParts = PreviewSamples.parts.take(2)),
                BinWithCount(PreviewSamples.binA2, partCount = 1, previewParts = listOf(PreviewSamples.plate1x2)),
                BinWithCount(PreviewSamples.drawer3, partCount = 1, previewParts = listOf(PreviewSamples.fishingRod))
            )
        )
    )
}

@LightDarkPreviews
@Composable
private fun BinsEmptyPreview() {
    BinsContentPreview(BinsUiState())
}

@LightDarkPreviews
@Composable
private fun BinDetailsPreview() {
    BinsContentPreview(
        BinsUiState(
            bins = listOf(BinWithCount(PreviewSamples.binA1, partCount = 3)),
            selectedBin = PreviewSamples.binA1,
            partsInSelectedBin = PreviewSamples.parts.take(3)
        )
    )
}

@Composable
private fun BinsContentPreview(uiState: BinsUiState) {
    BrickognizeTheme {
        BinsContent(
            uiState = uiState,
            onNavigateBack = {},
            onExport = {},
            onImport = {},
            onDismissError = {},
            onSelectBin = {},
            onDeleteBin = {},
            onClearSelection = {},
            onDeletePart = {}
        )
    }
}
