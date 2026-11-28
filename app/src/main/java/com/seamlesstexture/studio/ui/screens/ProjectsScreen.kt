package com.seamlesstexture.studio.ui.screens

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
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seamlesstexture.studio.ui.theme.StudioColors
import com.seamlesstexture.studio.viewmodel.StudioUiState
import com.seamlesstexture.studio.viewmodel.StudioViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProjectsScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val formatter = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.US) }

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
            Column {
                Text(
                    text = "Saved Material Projects",
                    color = StudioColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Stored locally with crop, seed, seamless & PBR parameters",
                    color = StudioColors.TextMuted,
                    fontSize = 12.sp
                )
            }
            Button(
                onClick = { viewModel.saveCurrentProject() },
                colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan)
            ) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = null, tint = StudioColors.BgCharcoal, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save Current", color = StudioColors.BgCharcoal, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (state.savedProjects.isEmpty()) {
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
                    Text("No saved materials yet", color = StudioColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Text("Capture a surface or import a photo to save projects locally.", color = StudioColors.TextMuted, fontSize = 12.sp)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.savedProjects, key = { it.id }) { project ->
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
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(project.name, color = StudioColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${project.sourceWidth}×${project.sourceHeight} • ${project.cropSpec.aspectRatio.label} • Blend L${project.seamlessParams.seamBlendLevel}",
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
                            IconButton(onClick = { viewModel.deleteSavedProject(project.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete project", tint = StudioColors.TextMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}
