package com.flipos.nativeos.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flipos.nativeos.model.GameApp
import com.flipos.nativeos.model.LibraryTab
import com.flipos.nativeos.ui.components.GameCardArtwork
import com.flipos.nativeos.state.FlipOsUiState
import com.flipos.nativeos.ui.theme.SteamColors

@Composable
fun LibraryScreen(
    state: FlipOsUiState,
    onTabChange: (LibraryTab) -> Unit,
    onCycleSort: () -> Unit,
    onRescan: () -> Unit,
    onFocusIndex: (Int) -> Unit,
    onOpenGame: (GameApp) -> Unit,
    onLaunchGame: (GameApp) -> Unit
) {
    val list = state.filteredLibraryGames
    val gridState = rememberLazyGridState()
    val safeFocus = state.focusedLibraryIndex.coerceIn(0, (list.size - 1).coerceAtLeast(0))

    LaunchedEffect(safeFocus, list.size) {
        if (list.isNotEmpty()) {
            gridState.animateScrollToItem(safeFocus)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SteamColors.OledBlack)
    ) {
        // SteamOS LB/RB Library Tab Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SteamColors.DeckBg)
                .border(0.5.dp, SteamColors.BorderSubtle)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                BumperTag("LB")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(LibraryTab.entries) { tab ->
                        val active = state.libraryTab == tab
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) SteamColors.SteamBlue else SteamColors.DeckSurface)
                                .clickable { onTabChange(tab) }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = tab.label,
                                color = if (active) Color.White else SteamColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
                BumperTag("RB")
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onCycleSort,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Sort, contentDescription = null, tint = SteamColors.SteamBlue, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(state.librarySort.label, color = Color.White, fontSize = 11.sp)
                }
                Button(
                    onClick = onRescan,
                    colors = ButtonDefaults.buttonColors(containerColor = SteamColors.DeckSurfaceAlt),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = SteamColors.SteamBlue, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Scan", color = Color.White, fontSize = 11.sp)
                }
            }
        }

        if (list.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (state.scanningApps) "Scanning device APKs..." else "No matching apps in this tab",
                    color = SteamColors.TextSecondary,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 152.dp),
                contentPadding = PaddingValues(18.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(list, key = { _, g -> g.packageName }) { idx, game ->
                    val focused = idx == safeFocus
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(SteamColors.DeckCard)
                            .border(
                                width = if (focused) 2.5.dp else 1.dp,
                                color = if (focused) Color.White else SteamColors.BorderSubtle,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                onFocusIndex(idx)
                                onOpenGame(game)
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(145.dp)
                        ) {
                            GameCardArtwork(app = game, modifier = Modifier.fillMaxSize())
                            if (game.favorite) {
                                Icon(
                                    Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = SteamColors.WarningAmber,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .size(17.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SteamColors.SteamGreen)
                                    .clickable { onLaunchGame(game) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(listOf(SteamColors.DeckCard, SteamColors.DeckSurface))
                                )
                                .padding(10.dp)
                        ) {
                            Text(
                                text = game.title,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${game.platform} · ${game.sizeMb} MB",
                                color = SteamColors.TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BumperTag(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Text(text, color = SteamColors.SteamBlue, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    }
}
