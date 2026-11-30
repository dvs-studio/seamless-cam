package com.seamlesstexture.studio

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.seamlesstexture.studio.model.WipManifest
import com.seamlesstexture.studio.model.WipStage
import com.seamlesstexture.studio.model.WorkspaceTab
import com.seamlesstexture.studio.ui.screens.CaptureScreen
import com.seamlesstexture.studio.ui.screens.EditScreen
import com.seamlesstexture.studio.ui.screens.PbrScreen
import com.seamlesstexture.studio.ui.screens.ProjectsScreen
import com.seamlesstexture.studio.ui.theme.SeamlessTextureStudioTheme
import com.seamlesstexture.studio.ui.theme.StudioColors
import com.seamlesstexture.studio.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SeamlessTextureStudioTheme {
                SeamlessTextureStudioApp()
            }
        }
    }
}

@Composable
fun SeamlessTextureStudioApp(viewModel: StudioViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val hasUnsavedWip = state.hasImportedSource &&
        state.wipStage != WipStage.NONE &&
        state.wipStage != WipStage.SAVED
    val isProcessingActive = state.isBusy || state.generatingMaps.isNotEmpty() || state.isEditCanonicalStale

    Scaffold(
        containerColor = StudioColors.BgCharcoal,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.BgCharcoal)
            .safeDrawingPadding()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Compact Top Workstation Navigation
                TopWorkspaceBar(
                    activeTab = state.activeTab,
                    hasUnsavedWip = hasUnsavedWip,
                    hasRecoverableWip = state.recoverableWipPrompt != null,
                    isProcessing = isProcessingActive,
                    onSelectTab = { viewModel.selectTab(it) }
                )

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (state.activeTab) {
                        WorkspaceTab.CAPTURE -> CaptureScreen(state = state, viewModel = viewModel)
                        WorkspaceTab.EDIT -> EditScreen(state = state, viewModel = viewModel)
                        WorkspaceTab.PBR -> PbrScreen(state = state, viewModel = viewModel)
                        WorkspaceTab.PROJECTS -> ProjectsScreen(state = state, viewModel = viewModel)
                    }
                }
            }

            // Real Background Processing Progress Overlay
            if (state.isBusy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StudioColors.BgCharcoal.copy(alpha = 0.78f))
                        .clickable(enabled = false) {},
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = StudioColors.SurfaceGraphite,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, StudioColors.AccentCyan),
                        modifier = Modifier
                            .fillMaxWidth(0.8f)
                            .padding(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = state.busyLabel.ifEmpty { "Processing…" },
                                color = StudioColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            LinearProgressIndicator(
                                progress = { state.busyProgress.coerceIn(0f, 1f) },
                                color = StudioColors.AccentCyan,
                                trackColor = StudioColors.BorderSubtle,
                                modifier = Modifier.fillMaxWidth().height(6.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    val pendingWip = state.recoverableWipPrompt
    if (pendingWip != null && !state.isBusy) {
        RecoverableWipStartupDialog(
            manifest = pendingWip,
            onResume = { viewModel.resumeRecoverableWip() },
            onDiscard = { viewModel.discardRecoverableWip() }
        )
    }
}

@Composable
private fun RecoverableWipStartupDialog(
    manifest: WipManifest,
    onResume: () -> Unit,
    onDiscard: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onResume,
        containerColor = StudioColors.SurfaceGraphite,
        title = {
            Text(
                text = "Resume Unfinished Session?",
                color = StudioColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "A recoverable local session was found on disk:",
                    color = StudioColors.TextMuted,
                    fontSize = 12.sp
                )
                Surface(
                    color = StudioColors.SurfaceElevated,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = manifest.materialTitle,
                            color = StudioColors.AccentCyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${manifest.originalFilename} (${manifest.detectedFormat})",
                            color = StudioColors.TextPrimary,
                            fontSize = 11.sp
                        )
                        Text(
                            text = "${manifest.sourceWidth}×${manifest.sourceHeight} • Stage: ${manifest.stage.name} • rev ${manifest.sourceRevision}",
                            color = StudioColors.TextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onResume,
                colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan)
            ) {
                Text("Resume WIP", color = StudioColors.BgCharcoal, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDiscard,
                border = BorderStroke(1.dp, StudioColors.AccentAmber)
            ) {
                Text("Discard WIP", color = StudioColors.AccentAmber, fontSize = 12.sp)
            }
        }
    )
}

@Composable
private fun TopWorkspaceBar(
    activeTab: WorkspaceTab,
    hasUnsavedWip: Boolean,
    hasRecoverableWip: Boolean,
    isProcessing: Boolean,
    onSelectTab: (WorkspaceTab) -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    Surface(
        color = StudioColors.SurfaceGraphite,
        border = BorderStroke(1.dp, StudioColors.BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.app_logo),
                    contentDescription = "Seamless Texture Studio Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
                IconButton(
                    onClick = {
                        val activity = context as? Activity
                        activity?.requestedOrientation = if (isLandscape) {
                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        }
                    },
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioColors.SurfaceElevated)
                ) {
                    Icon(
                        imageVector = Icons.Default.ScreenRotation,
                        contentDescription = if (isLandscape) "Switch to Portrait" else "Switch to Landscape",
                        tint = StudioColors.AccentCyan,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WorkspaceTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val showDot = when (tab) {
                        WorkspaceTab.EDIT -> hasUnsavedWip
                        WorkspaceTab.PBR -> isProcessing
                        WorkspaceTab.PROJECTS -> hasRecoverableWip
                        else -> false
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (selected) StudioColors.AccentCyan.copy(alpha = 0.18f)
                                else StudioColors.SurfaceElevated
                            )
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = tab.label,
                                color = if (selected) StudioColors.AccentCyan else StudioColors.TextMuted,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1
                            )
                            if (showDot) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(StudioColors.AccentAmber)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
