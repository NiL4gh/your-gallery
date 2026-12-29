package com.yourgallery.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import com.yourgallery.app.Album

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumGrid(
    albums: List<Album>,
    imageLoader: ImageLoader,
    gridState: LazyGridState,
    onAlbumClick: (Album) -> Unit,
    onAlbumLongClick: (Album) -> Unit,
    onUtilityClick: (String) -> Unit,
    onCreateAlbumClick: () -> Unit,
    utilityCounts: Map<String, Int> = emptyMap()
) {
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("My Albums", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }
        
        if (albums.isEmpty()) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                    Text("No albums found", color = Color.Gray)
                }
            }
        } else {
            items(albums.size, key = { "album_${albums[it].name}" }) { idx ->
                val album = albums[idx]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .clip(RoundedCornerShape(16.dp))
                        .combinedClickable(
                            onClick = { onAlbumClick(album) },
                            onLongClick = { onAlbumLongClick(album) }
                        )
                ) {
                    val coverModifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.05f)
                        .clip(RoundedCornerShape(16.dp))
                        .border(
                            width = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(16.dp)
                        )
                    if (album.coverMedia != null) {
                        AsyncImage(
                            model = album.coverMedia.uri,
                            imageLoader = imageLoader,
                            contentDescription = album.name,
                            contentScale = ContentScale.Crop,
                            modifier = coverModifier
                        )
                    } else {
                        Box(
                            modifier = coverModifier.background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        album.name,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                    Text(
                        "${album.mediaCount} items",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }
            }
        }

        // Utilities Section (iOS / Samsung grouped card style)
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
                Text(
                    "Utilities",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 12.dp, start = 4.dp)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    UtilityRow(Icons.Filled.Favorite, "Favorites", count = utilityCounts["favorites"], onClick = { onUtilityClick("favorites") })
                    HorizontalDivider(Modifier.padding(start = 52.dp), color = dividerColor, thickness = 0.5.dp)
                    UtilityRow(Icons.Filled.VideoLibrary, "Videos", count = utilityCounts["videos"], onClick = { onUtilityClick("videos") })
                    HorizontalDivider(Modifier.padding(start = 52.dp), color = dividerColor, thickness = 0.5.dp)
                    UtilityRow(Icons.Filled.Edit, "Edited", count = utilityCounts["edited"], onClick = { onUtilityClick("edited") })
                    HorizontalDivider(Modifier.padding(start = 52.dp), color = dividerColor, thickness = 0.5.dp)
                    UtilityRow(Icons.Filled.Lock, "Locked Vault", count = utilityCounts["vault"], onClick = { onUtilityClick("vault") })
                    HorizontalDivider(Modifier.padding(start = 52.dp), color = dividerColor, thickness = 0.5.dp)
                    UtilityRow(Icons.Filled.Delete, "Recently Deleted", count = utilityCounts["trash"], onClick = { onUtilityClick("trash") })
                    HorizontalDivider(Modifier.padding(start = 52.dp), color = dividerColor, thickness = 0.5.dp)
                    UtilityRow(Icons.Filled.AutoAwesome, "Themes & Smart Tools", onClick = { onUtilityClick("themes") })
                }
            }
        }
    }
}

@Composable
fun UtilityRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    count: Int? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.weight(1f))
        if (count != null && count > 0) {
            Text(
                count.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.padding(end = 8.dp)
            )
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.Gray.copy(alpha = 0.6f))
    }
}
