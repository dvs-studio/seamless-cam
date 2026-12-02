package com.seamlesstexture.studio.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seamlesstexture.studio.model.SavedProjectRecord
import com.seamlesstexture.studio.model.WipStage
import com.seamlesstexture.studio.model.WorkspaceTab
import com.seamlesstexture.studio.ui.theme.StudioColors
import com.seamlesstexture.studio.viewmodel.StudioUiState
import com.seamlesstexture.studio.viewmodel.StudioViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ProjectSortOrder(val label: String) {
    NEWEST("Newest"),
    NAME_ASC("Name A–Z")
}

@Composable
fun ProjectsScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val formatter = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.US) }
    var searchQuery by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf(ProjectSortOrder.NEWEST) }
    var pendingDeleteProject by remember { mutableStateOf<SavedProjectRecord?>(null) }
    var showDiscardActiveWipDialog by remember { mutableStateOf(false) }

    val importPackageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importMaterialPackageArchive(uri)
    }

    val filteredProjects = remember(state.savedProjects, searchQuery, sortOrder) {
        val q = searchQuery.trim().lowercase(Locale.US)
        val filtered = if (q.isEmpty()) {
            state.savedProjects
        } else {
            state.savedProjects.filter { rec ->
                rec.name.lowercase(Locale.US).contains(q) ||
                    rec.cropSpec.aspectRatio.label.lowercase(Locale.US).contains(q)
            }
        }
        when (sortOrder) {
            ProjectSortOrder.NEWEST -> filtered.sortedByDescending { it.updatedAtEpochMs }
            ProjectSortOrder.NAME_ASC -> filtered.sortedBy { it.name.lowercase(Locale.US) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Projects & Active WIP",
                    color = StudioColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Local atomic WIP recovery plus saved material presets",
                    color = StudioColors.TextMuted,
                    fontSize = 12.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { importPackageLauncher.launch(arrayOf("*/*")) },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, tint = StudioColors.AccentCyan, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(".ssmat/.zip", color = StudioColors.AccentCyan, fontSize = 11.sp)
                }
                Button(
                    onClick = { viewModel.saveCurrentProject() },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, tint = StudioColors.BgCharcoal, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save Current", color = StudioColors.BgCharcoal, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Recoverable unresumed WIP or Active WIP card
        val pendingWip = state.recoverableWipPrompt
        if (pendingWip != null) {
            Surface(
                color = StudioColors.AccentAmber.copy(alpha = 0.12f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, StudioColors.AccentAmber),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, tint = StudioColors.AccentAmber, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Recoverable WIP Session Found",
                            color = StudioColors.AccentAmber,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "${pendingWip.materialTitle} • ${pendingWip.sourceWidth}×${pendingWip.sourceHeight} (${pendingWip.detectedFormat}) • ${pendingWip.stage.name}",
                        color = StudioColors.TextPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.resumeRecoverableWip() },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan),
                            modifier = Modifier.weight(1f).height(34.dp)
                        ) {
                            Text("Resume WIP", color = StudioColors.BgCharcoal, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { viewModel.discardRecoverableWip() },
                            border = BorderStroke(1.dp, StudioColors.AccentAmber),
                            modifier = Modifier.weight(1f).height(34.dp)
                        ) {
                            Text("Discard WIP", color = StudioColors.AccentAmber, fontSize = 11.sp)
                        }
                    }
                }
            }
        } else if (state.hasImportedSource && state.wipStage != WipStage.NONE) {
            Surface(
                color = StudioColors.SurfaceGraphite,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, StudioColors.AccentCyan.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val activeThumb = state.editProcessedPreviewBitmap ?: state.editSourcePreviewBitmap
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioColors.BgCharcoal)
                            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(6.dp))
                    ) {
                        if (activeThumb != null && !activeThumb.isRecycled) {
                            val img = remember(activeThumb) { activeThumb.asImageBitmap() }
                            Image(
                                bitmap = img,
                                contentDescription = state.materialTitle,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        val dim = state.editSourceDimensions?.let { "${it.first}×${it.second}" } ?: ""
                        Text(
                            text = "Active WIP: ${state.materialTitle}",
                            color = StudioColors.AccentCyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${state.wipStage.name} • $dim ${state.activeDetectedFormat} • r${state.activeSourceRevision}",
                            color = StudioColors.TextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.selectTab(
                                if (state.wipStage == WipStage.PBR_READY || state.wipStage == WipStage.SAVED) WorkspaceTab.PBR
                                else WorkspaceTab.EDIT
                            )
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("Open", fontSize = 11.sp, color = StudioColors.AccentCyan)
                    }
                    IconButton(
                        onClick = { showDiscardActiveWipDialog = true },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Discard Active WIP", tint = StudioColors.TextMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Search & Sort Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search saved projects…", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = true,
                onClick = {
                    sortOrder = if (sortOrder == ProjectSortOrder.NEWEST) ProjectSortOrder.NAME_ASC else ProjectSortOrder.NEWEST
                },
                leadingIcon = { Icon(Icons.Default.Sort, contentDescription = null, modifier = Modifier.size(14.dp)) },
                label = { Text(sortOrder.label, fontSize = 11.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = StudioColors.SurfaceElevated,
                    selectedLabelColor = StudioColors.AccentCyan
                )
            )
        }

        if (filteredProjects.isEmpty()) {
            Surface(
                color = StudioColors.SurfaceGraphite,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, tint = StudioColors.TextMuted, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (state.savedProjects.isEmpty()) "No saved materials yet" else "No matching projects",
                        color = StudioColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (state.savedProjects.isEmpty()) {
                            "Capture a surface or import a photo to save projects locally."
                        } else {
                            "Try clearing the search filter."
                        },
                        color = StudioColors.TextMuted,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredProjects, key = { it.id }) { project ->
                    val thumb = state.projectThumbnails[project.id]
                    Surface(
                        color = StudioColors.SurfaceGraphite,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.openSavedProject(project) }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(StudioColors.BgCharcoal)
                                    .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(6.dp))
                            ) {
                                if (thumb != null && !thumb.isRecycled) {
                                    val img = remember(thumb) { thumb.asImageBitmap() }
                                    Image(
                                        bitmap = img,
                                        contentDescription = project.name,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(project.name, color = StudioColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                val xformFlag = if (project.transformSpec.isIdentity) "" else " • Xform"
                                Text(
                                    text = "${project.sourceWidth}×${project.sourceHeight} • ${project.cropSpec.aspectRatio.label} • L${project.seamlessParams.seamBlendLevel}$xformFlag",
                                    color = StudioColors.AccentCyan,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = "Updated ${formatter.format(Date(project.updatedAtEpochMs))}",
                                    color = StudioColors.TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            IconButton(onClick = { pendingDeleteProject = project }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete project", tint = StudioColors.TextMuted)
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteProject?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteProject = null },
            containerColor = StudioColors.SurfaceGraphite,
            title = { Text("Delete Saved Project?", color = StudioColors.TextPrimary) },
            text = {
                Text(
                    text = "Remove \"${target.name}\" (${target.sourceWidth}×${target.sourceHeight}) from local storage? This cannot be undone.",
                    color = StudioColors.TextMuted,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSavedProject(target.id)
                        pendingDeleteProject = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.DangerRed)
                ) {
                    Text("Delete", color = StudioColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteProject = null }) {
                    Text("Cancel", color = StudioColors.AccentCyan)
                }
            }
        )
    }

    if (showDiscardActiveWipDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardActiveWipDialog = false },
            containerColor = StudioColors.SurfaceGraphite,
            title = { Text("Discard Active WIP?", color = StudioColors.TextPrimary) },
            text = {
                Text(
                    text = "Discard current unsaved active session \"${state.materialTitle}\"? Saved library projects remain intact.",
                    color = StudioColors.TextMuted,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardActiveWipDialog = false
                        viewModel.discardActiveWip()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.DangerRed)
                ) {
                    Text("Discard WIP", color = StudioColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardActiveWipDialog = false }) {
                    Text("Keep", color = StudioColors.AccentCyan)
                }
            }
        )
    }
}
