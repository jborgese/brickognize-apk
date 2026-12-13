package com.frootsnoops.brickognize.ui.scan

import android.Manifest
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import com.frootsnoops.brickognize.R
import com.frootsnoops.brickognize.domain.model.RecognitionType
import com.frootsnoops.brickognize.domain.model.UserError
import com.frootsnoops.brickognize.ui.components.ErrorCard
import com.frootsnoops.brickognize.ui.preview.LightDarkPreviews
import com.frootsnoops.brickognize.ui.theme.BrickognizeTheme
import timber.log.Timber
import java.io.File

@Composable
fun ScanScreen(
    onNavigateBack: () -> Unit,
    onNavigateToResults: () -> Unit,
    viewModel: ScanViewModel
) {
    val uiState by viewModel.uiState.collectAsState()
    val recognitionType by viewModel.recognitionType.collectAsState()
    val autoLaunchCamera by viewModel.autoLaunchCamera.collectAsState()
    val context = LocalContext.current
    
    // State to hold the temporary camera photo URI
    var tempPhotoUri by remember { mutableStateOf<Uri?>(null) }
    
    // State to trigger camera launch after permission is granted
    var shouldLaunchCamera by remember { mutableStateOf(false) }
    
    // Camera launcher - must be declared before permission launcher
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            tempPhotoUri?.let { uri ->
                viewModel.processImage(uri)
            }
        }
        tempPhotoUri = null
    }
    
    // Camera permission launcher
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            shouldLaunchCamera = true
        }
    }
    
    // Launch camera when permission is granted
    LaunchedEffect(shouldLaunchCamera) {
        if (shouldLaunchCamera) {
            shouldLaunchCamera = false
            tempPhotoUri = createTempImageUri(context)
            tempPhotoUri?.let { uri ->
                cameraLauncher.launch(uri)
            }
        }
    }
    
    // Image picker launcher
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            viewModel.processImage(it)
        }
    }
    
    // Navigate to results on success
    LaunchedEffect(uiState) {
        if (uiState is ScanUiState.Success) {
            onNavigateToResults()
        }
    }
    
    // Auto-launch camera when coming from Results screen
    LaunchedEffect(autoLaunchCamera) {
        if (autoLaunchCamera) {
            viewModel.setAutoLaunchCamera(false)
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }
    
    ScanContent(
        uiState = uiState,
        recognitionType = recognitionType,
        onNavigateBack = onNavigateBack,
        onRecognitionTypeChange = viewModel::setRecognitionType,
        onTakePhoto = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
        onPickFromGallery = { imagePickerLauncher.launch("image/*") },
        onResetError = viewModel::resetState
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanContent(
    uiState: ScanUiState,
    recognitionType: RecognitionType,
    onNavigateBack: () -> Unit,
    onRecognitionTypeChange: (RecognitionType) -> Unit,
    onTakePhoto: () -> Unit,
    onPickFromGallery: () -> Unit,
    onResetError: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.scan_title, recognitionType.name)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentAlignment = Alignment.Center
        ) {
            when (val state = uiState) {
                is ScanUiState.Idle, is ScanUiState.Capturing -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(120.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        
                        Text(
                            text = stringResource(R.string.scan_prompt, recognitionType.apiPath),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        
                        // Recognition Mode Selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RecognitionType.entries.forEach { type ->
                                FilterChip(
                                    selected = recognitionType == type,
                                    onClick = { onRecognitionTypeChange(type) },
                                    label = { Text(type.name) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        
                        Button(
                            onClick = onTakePhoto,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.scan_take_photo))
                        }
                        
                        OutlinedButton(
                            onClick = onPickFromGallery,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.scan_select_from_gallery))
                        }
                    }
                }
                
                is ScanUiState.Processing -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.scan_recognizing),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.scan_sending_image),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                
                is ScanUiState.Error -> {
                    ErrorCard(
                        error = state.error,
                        onAction = onResetError,
                        onDismiss = onResetError,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                
                is ScanUiState.Success -> {
                    // This state is handled by LaunchedEffect
                    CircularProgressIndicator()
                }
            }
        }
    }
}

@LightDarkPreviews
@Composable
private fun ScanIdlePreview() {
    ScanContentPreview(ScanUiState.Idle)
}

@LightDarkPreviews
@Composable
private fun ScanProcessingPreview() {
    ScanContentPreview(ScanUiState.Processing)
}

@LightDarkPreviews
@Composable
private fun ScanErrorPreview() {
    ScanContentPreview(
        ScanUiState.Error(
            UserError.Network(message = "No internet connection. Please check your WiFi or mobile data and try again.")
        )
    )
}

@Composable
private fun ScanContentPreview(uiState: ScanUiState) {
    BrickognizeTheme {
        ScanContent(
            uiState = uiState,
            recognitionType = RecognitionType.PARTS,
            onNavigateBack = {},
            onRecognitionTypeChange = {},
            onTakePhoto = {},
            onPickFromGallery = {},
            onResetError = {}
        )
    }
}

/**
 * Creates a temporary URI for camera capture using FileProvider.
 */
private fun createTempImageUri(context: Context): Uri? {
    return try {
        val imageDir = File(context.cacheDir, "camera_images").apply { mkdirs() }
        val imageFile = File(imageDir, "camera_${System.currentTimeMillis()}.jpg")
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile
        )
    } catch (e: Exception) {
        Timber.e(e, "Failed to create camera URI")
        null
    }
}
