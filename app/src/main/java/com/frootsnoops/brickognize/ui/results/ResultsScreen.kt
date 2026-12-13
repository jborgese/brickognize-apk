package com.frootsnoops.brickognize.ui.results

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.hilt.navigation.compose.hiltViewModel
import android.graphics.Bitmap
import com.frootsnoops.brickognize.R
import com.frootsnoops.brickognize.domain.model.BinLocation
import com.frootsnoops.brickognize.domain.model.BrickItem
import com.frootsnoops.brickognize.domain.model.RecognitionResult
import com.frootsnoops.brickognize.ui.components.BrickPartImage
import com.frootsnoops.brickognize.ui.components.ErrorCard
import com.frootsnoops.brickognize.ui.preview.LightDarkPreviews
import com.frootsnoops.brickognize.ui.preview.PreviewSamples
import com.frootsnoops.brickognize.ui.theme.BrickognizeTheme
import com.frootsnoops.brickognize.util.naturalSortComparator
import java.util.Locale

enum class BinSortOption {
    ALPHABETICAL, LAST_MODIFIED
}

@Composable
fun ResultsScreen(
    onNavigateBack: () -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateToScan: () -> Unit,
    recognitionResult: RecognitionResult? = null,
    viewModel: ResultsViewModel = hiltViewModel()
) {
    // Set the recognition result when the screen is composed
    LaunchedEffect(recognitionResult) {
        recognitionResult?.let { result ->
            viewModel.setRecognitionResult(result)
        }
    }
    
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    // Keep system back behavior aligned with the app bar back action.
    BackHandler(enabled = !uiState.showBinPicker) {
        onNavigateBack()
    }
    
    // Show success message when present
    LaunchedEffect(uiState.feedbackMessage) {
        uiState.feedbackMessage?.let { msg ->
            snackbarHostState.showSnackbar(message = msg)
            viewModel.clearFeedbackMessage()
        }
    }

    ResultsContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onNavigateHome = onNavigateHome,
        onNavigateToScan = onNavigateToScan,
        onAssignBin = { partId -> viewModel.showBinPicker(partId) },
        onFeedback = { item, isCorrect -> viewModel.submitFeedbackForItem(item, isCorrect) },
        onDismissError = { viewModel.clearError() },
        onHideBinPicker = { viewModel.hideBinPicker() },
        onApplyBins = { selectedBinIds -> viewModel.assignBinsToPart(selectedBinIds) },
        onCreateBin = { label, description, selectedBinIds ->
            viewModel.assignBinsToPart(selectedBinIds, label, description)
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResultsContent(
    uiState: ResultsUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateToScan: () -> Unit,
    onAssignBin: (String) -> Unit,
    onFeedback: (BrickItem, Boolean) -> Unit,
    onDismissError: () -> Unit,
    onHideBinPicker: () -> Unit,
    onApplyBins: (Set<Long>) -> Unit,
    onCreateBin: (String, String?, Set<Long>) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.results_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = onNavigateToScan) {
                        Icon(Icons.Default.CameraAlt, contentDescription = stringResource(R.string.results_scan_again))
                    }
                    IconButton(onClick = onNavigateHome) {
                        Icon(Icons.Default.Home, contentDescription = stringResource(R.string.home))
                    }
                }
            )
        },
        snackbarHost = {
            val error = uiState.error
            if (error != null) {
                ErrorCard(error = error, onDismiss = onDismissError)
            } else {
                SnackbarHost(hostState = snackbarHostState)
            }
        }
    ) { paddingValues ->
        uiState.recognitionResult?.let { result ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top candidate
                result.topCandidate?.let { topItem ->
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.results_top_match),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                
                                BrickItemCard(
                                    item = topItem,
                                    isTopResult = true,
                                    onAssignBin = { onAssignBin(topItem.id) },
                                    onFeedback = { isCorrect -> onFeedback(topItem, isCorrect) },
                                    isCoolingDown = (uiState.feedbackCooldownUntil ?: 0L) > System.currentTimeMillis(),
                                    cooldownUntil = uiState.feedbackCooldownUntil
                                )
                            }
                        }
                    }
                }
                
                // Other candidates
                if (result.candidates.size > 1) {
                    item {
                        Text(
                            text = stringResource(R.string.results_other_matches),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    
                    items(result.candidates.drop(1)) { item ->
                        BrickItemCard(
                            item = item,
                            isTopResult = false,
                            onAssignBin = { onAssignBin(item.id) },
                            onFeedback = { isCorrect -> onFeedback(item, isCorrect) },
                            isCoolingDown = (uiState.feedbackCooldownUntil ?: 0L) > System.currentTimeMillis(),
                            cooldownUntil = uiState.feedbackCooldownUntil
                        )
                    }
                }
            }
            
            // Bin picker dialog
            if (uiState.showBinPicker) {
                BinPickerDialog(
                    availableBins = uiState.availableBins,
                    binLastModifiedAt = uiState.binLastModifiedAt,
                    selectedBinIds = uiState.selectedBinIds,
                    onDismiss = onHideBinPicker,
                    onApplyBins = onApplyBins,
                    onCreateNewBin = onCreateBin
                )
            }
        } ?: run {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.results_empty))
            }
        }
    }
}

@Composable
fun BrickItemCard(
    item: BrickItem,
    isTopResult: Boolean,
    onAssignBin: () -> Unit,
    onFeedback: (Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") isCoolingDown: Boolean,
    cooldownUntil: Long?
) {
    val context = LocalContext.current
    val assignedBins = if (item.binLocations.isNotEmpty()) {
        item.binLocations
    } else {
        item.binLocation?.let { listOf(it) }.orEmpty()
    }
    val binSummary = when (assignedBins.size) {
        0 -> stringResource(R.string.results_no_bins)
        1 -> assignedBins.first().label.uppercase(Locale.getDefault())
        else -> {
            val visibleLabels = assignedBins
                .take(2)
                .joinToString(", ") { it.label.uppercase(Locale.getDefault()) }
            if (assignedBins.size > 2) {
                stringResource(R.string.results_bin_summary_more, visibleLabels, assignedBins.size - 2)
            } else {
                visibleLabels
            }
        }
    }
    
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Image
            Card(
                modifier = Modifier.size(80.dp)
            ) {
                val sizePx = with(androidx.compose.ui.platform.LocalDensity.current) { 80.dp.roundToPx() }
                BrickPartImage(
                    part = item,
                    modifier = Modifier.fillMaxSize(),
                    sizePx = sizePx,
                    bitmapConfig = if (isTopResult) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
                )
            }
            
            // Details
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Part name and BrickLink icon row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    
                    // BrickLink icon button
                    IconButton(
                        onClick = {
                            val url = "https://www.bricklink.com/v2/catalog/catalogitem.page?P=${item.id}#T=C"
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            context.startActivity(intent)
                        },
                        modifier = Modifier.size(32.dp * 1.1f)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.bricklink_icon),
                            contentDescription = stringResource(R.string.view_on_bricklink),
                            tint = Color.Unspecified
                        )
                    }
                }
                
                // Bin assignment - moved below Part name and doubled size
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Inventory2,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = binSummary,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (assignedBins.isNotEmpty())
                            MaterialTheme.colorScheme.tertiary 
                        else 
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                
                Text(
                    text = stringResource(R.string.part_id, item.id),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                
                item.score?.let { score ->
                    Text(
                        text = stringResource(R.string.results_confidence, (score * 100).toInt()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                
                // Change/Assign Bin button - now full width to match feedback buttons
                OutlinedButton(
                    onClick = onAssignBin,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .height(48.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = if (assignedBins.isNotEmpty()) Icons.Default.Edit else Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (assignedBins.isNotEmpty()) R.string.results_edit_bins else R.string.results_assign_bins
                        ),
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                // Feedback buttons
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(top = 8.dp)
                ) {
                    var remainingMs by remember { mutableStateOf(0L) }
                    LaunchedEffect(cooldownUntil) {
                        if (cooldownUntil != null && cooldownUntil > System.currentTimeMillis()) {
                            while (cooldownUntil > System.currentTimeMillis()) {
                                remainingMs = cooldownUntil - System.currentTimeMillis()
                                kotlinx.coroutines.delay(200)
                            }
                        }
                        remainingMs = 0L
                    }
                    val disabled = remainingMs > 0
                    
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onFeedback(true) },
                            enabled = !disabled,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                Icons.Default.ThumbUp,
                                contentDescription = stringResource(R.string.results_feedback_correct),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        OutlinedButton(
                            onClick = { onFeedback(false) },
                            enabled = !disabled,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                Icons.Default.ThumbDown,
                                contentDescription = stringResource(R.string.results_feedback_incorrect),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (disabled) {
                            val secs = ((remainingMs + 999) / 1000).toInt()
                            AssistChip(
                                onClick = {},
                                enabled = false,
                                label = {
                                    Text(
                                        stringResource(R.string.results_cooldown_seconds, secs),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                leadingIcon = {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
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
fun BinPickerDialog(
    availableBins: List<BinLocation>,
    binLastModifiedAt: Map<Long, Long>,
    selectedBinIds: Set<Long>,
    onDismiss: () -> Unit,
    onApplyBins: (Set<Long>) -> Unit,
    onCreateNewBin: (String, String?, Set<Long>) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var newBinLabel by remember { mutableStateOf("") }
    var newBinDescription by remember { mutableStateOf("") }
    var workingSelection by remember(selectedBinIds, availableBins) {
        mutableStateOf(
            selectedBinIds.filter { selectedId ->
                availableBins.any { it.id == selectedId }
            }.toSet()
        )
    }
    
    // Sort option states
    var selectedSort by remember { mutableStateOf(BinSortOption.LAST_MODIFIED) }
    
    // Check if bin name already exists (case-insensitive)
    val isDuplicateBin = remember(newBinLabel, availableBins) {
        newBinLabel.isNotBlank() && 
        availableBins.any { it.label.equals(newBinLabel, ignoreCase = true) }
    }
    
    // Sort bins based on selected option
    val sortedBins = remember(availableBins, binLastModifiedAt, selectedSort) {
        when (selectedSort) {
            BinSortOption.ALPHABETICAL -> availableBins.sortedWith(compareBy(naturalSortComparator) { it.label })
            BinSortOption.LAST_MODIFIED -> availableBins.sortedByDescending { bin ->
                binLastModifiedAt[bin.id] ?: bin.createdAt
            }
        }
    }
    
    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(stringResource(R.string.bin_picker_create_new)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newBinLabel,
                        onValueChange = { newBinLabel = it },
                        label = { Text(stringResource(R.string.bin_picker_label)) },
                        placeholder = { Text(stringResource(R.string.bin_picker_label_placeholder)) },
                        singleLine = true,
                        isError = isDuplicateBin,
                        supportingText = if (isDuplicateBin) {
                            { Text(stringResource(R.string.bin_picker_duplicate_label)) }
                        } else null
                    )
                    OutlinedTextField(
                        value = newBinDescription,
                        onValueChange = { newBinDescription = it },
                        label = { Text(stringResource(R.string.bin_picker_description)) },
                        maxLines = 3
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newBinLabel.isNotBlank() && !isDuplicateBin) {
                            onCreateNewBin(
                                newBinLabel,
                                newBinDescription.takeIf { it.isNotBlank() },
                                workingSelection
                            )
                            showCreateDialog = false
                            onDismiss()
                        }
                    },
                    enabled = newBinLabel.isNotBlank() && !isDuplicateBin
                ) {
                    Text(stringResource(R.string.bin_picker_create))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.bin_picker_title)) },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Button(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.bin_picker_create_new))
                        }
                    }
                    
                    if (availableBins.isNotEmpty()) {
                        item {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        }
                        
                        // Sort options
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                        selected = selectedSort == BinSortOption.LAST_MODIFIED,
                                        onClick = { selectedSort = BinSortOption.LAST_MODIFIED },
                                        label = { Text(stringResource(R.string.sort_last_modified)) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilterChip(
                                        selected = selectedSort == BinSortOption.ALPHABETICAL,
                                        onClick = { selectedSort = BinSortOption.ALPHABETICAL },
                                        label = { Text(stringResource(R.string.sort_alphabetical)) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        
                        item {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        }

                        item {
                            TextButton(
                                onClick = { workingSelection = emptySet() },
                                enabled = workingSelection.isNotEmpty()
                            ) {
                                Text(stringResource(R.string.bin_picker_clear_selection))
                            }
                        }

                        items(sortedBins) { bin ->
                            Card(
                                onClick = {
                                    workingSelection = if (workingSelection.contains(bin.id)) {
                                        workingSelection - bin.id
                                    } else {
                                        workingSelection + bin.id
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = workingSelection.contains(bin.id),
                                        onCheckedChange = { checked ->
                                            workingSelection = if (checked) {
                                                workingSelection + bin.id
                                            } else {
                                                workingSelection - bin.id
                                            }
                                        }
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = bin.label.uppercase(Locale.getDefault()),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        bin.description?.let { desc ->
                                            Text(
                                                text = desc,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onApplyBins(workingSelection)
                        onDismiss()
                    }
                ) {
                    Text(stringResource(R.string.bin_picker_apply))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@LightDarkPreviews
@Composable
private fun ResultsContentPreview() {
    ResultsPreview(ResultsUiState(recognitionResult = PreviewSamples.recognitionResult))
}

@LightDarkPreviews
@Composable
private fun ResultsEmptyPreview() {
    ResultsPreview(ResultsUiState())
}

@Composable
private fun ResultsPreview(uiState: ResultsUiState) {
    BrickognizeTheme {
        ResultsContent(
            uiState = uiState,
            snackbarHostState = remember { SnackbarHostState() },
            onNavigateBack = {},
            onNavigateHome = {},
            onNavigateToScan = {},
            onAssignBin = {},
            onFeedback = { _, _ -> },
            onDismissError = {},
            onHideBinPicker = {},
            onApplyBins = {},
            onCreateBin = { _, _, _ -> }
        )
    }
}
