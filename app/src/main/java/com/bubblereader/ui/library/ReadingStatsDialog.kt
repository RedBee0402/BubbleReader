@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.bubblereader.ui.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bubblereader.data.stats.ReadingStats
import com.bubblereader.ui.theme.Spacing
import com.bubblereader.ui.theme.monoLabelStyle
import com.bubblereader.ui.theme.monoSmallStyle
import java.time.LocalDate
import kotlin.math.min

@Composable
fun ReadingStatsDialog(stats: ReadingStats, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(Spacing.m),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.94f),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 3.dp,
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = Spacing.xl, end = Spacing.s, top = Spacing.m, bottom = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Статистика чтения", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = "Считается локально по вашим перелистываниям",
                                style = monoSmallStyle(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Закрыть") }
                    }
                    HorizontalDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = Spacing.xl, vertical = Spacing.l),
                        verticalArrangement = Arrangement.spacedBy(Spacing.l),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), modifier = Modifier.fillMaxWidth()) {
                            StatCard("Страниц прочитано", stats.totalPages.toString(), Modifier.weight(1f))
                            StatCard("Дней с чтением", stats.activeDays.toString(), Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), modifier = Modifier.fillMaxWidth()) {
                            StatCard("Серия дней", stats.currentStreak.toString(), Modifier.weight(1f))
                            StatCard("Лучшая серия", stats.longestStreak.toString(), Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), modifier = Modifier.fillMaxWidth()) {
                            StatCard("Сегодня", "${stats.pagesToday} стр.", Modifier.weight(1f))
                            StatCard(
                                "Любимая серия",
                                stats.topSeries.firstOrNull()?.first ?: "—",
                                Modifier.weight(1f),
                                smallValue = true,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Text("Активность за 12 недель", style = MaterialTheme.typography.titleMediumEmphasized)
                            ActivityHeatmap(stats = stats)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("меньше", style = monoSmallStyle(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.size(6.dp))
                                HeatLegendSwatch(LegendLevel.Empty)
                                HeatLegendSwatch(LegendLevel.Low)
                                HeatLegendSwatch(LegendLevel.Medium)
                                HeatLegendSwatch(LegendLevel.High)
                                HeatLegendSwatch(LegendLevel.Max)
                                Spacer(Modifier.size(6.dp))
                                Text("больше", style = monoSmallStyle(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        if (stats.topSeries.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                                Text("Любимые серии", style = MaterialTheme.typography.titleMediumEmphasized)
                                stats.topSeries.forEachIndexed { index, (title, pages) ->
                                    TopItemRow(rank = index + 1, title = title, pages = pages, maxPages = stats.topSeries.first().second)
                                }
                            }
                        }
                        if (stats.topComics.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                                Text("Чаще всего читали", style = MaterialTheme.typography.titleMediumEmphasized)
                                stats.topComics.forEachIndexed { index, (title, pages) ->
                                    TopItemRow(rank = index + 1, title = title, pages = pages, maxPages = stats.topComics.first().second)
                                }
                            }
                        }
                        if (stats.totalPages == 0) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = Spacing.xl),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(Spacing.s),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "Пока нет данных. Откройте любой комикс и перелистните пару страниц — график и серии появятся здесь.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(Spacing.s))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier, smallValue: Boolean = false) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(modifier = Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = value,
                style = if (smallValue) MaterialTheme.typography.titleMediumEmphasized else MaterialTheme.typography.headlineMedium,
                maxLines = if (smallValue) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private enum class LegendLevel { Empty, Low, Medium, High, Max }

@Composable
private fun HeatLegendSwatch(level: LegendLevel) {
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val primary = MaterialTheme.colorScheme.primary
    val color = when (level) {
        LegendLevel.Empty -> empty
        LegendLevel.Low -> primary.copy(alpha = 0.28f)
        LegendLevel.Medium -> primary.copy(alpha = 0.5f)
        LegendLevel.High -> primary.copy(alpha = 0.75f)
        LegendLevel.Max -> primary
    }
    Canvas(modifier = Modifier.padding(horizontal = 2.dp).size(12.dp)) {
        drawRoundRect(color = color, cornerRadius = CornerRadius(3f, 3f))
    }
}

@Composable
private fun ActivityHeatmap(stats: ReadingStats) {
    val emptyColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val primary = MaterialTheme.colorScheme.primary
    val today = remember { LocalDate.now().toEpochDay() }
    val weeks = 12
    val startDay = today - (weeks * 7L - 1L)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(108.dp),
    ) {
        val cols = weeks
        val rows = 7
        val cellW = size.width / cols
        val cellH = size.height / rows
        val gap = min(cellW, cellH) * 0.16f
        for (col in 0 until cols) {
            for (row in 0 until rows) {
                val day = startDay + col * 7L + row
                if (day > today) continue
                val count = stats.dailyCounts[day] ?: 0
                val color = when {
                    count <= 0 -> emptyColor
                    count <= 2 -> primary.copy(alpha = 0.28f)
                    count <= 5 -> primary.copy(alpha = 0.5f)
                    count <= 10 -> primary.copy(alpha = 0.75f)
                    else -> primary
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(col * cellW + gap / 2f, row * cellH + gap / 2f),
                    size = Size((cellW - gap).coerceAtLeast(1f), (cellH - gap).coerceAtLeast(1f)),
                    cornerRadius = CornerRadius(gap, gap),
                )
            }
        }
    }
}

@Composable
private fun TopItemRow(rank: Int, title: String, pages: Int, maxPages: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "$rank",
                style = monoLabelStyle(),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.widthIn(min = 22.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.size(Spacing.s))
            Text("$pages стр.", style = monoSmallStyle(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val fraction = if (maxPages > 0) pages.toFloat() / maxPages.toFloat() else 0f
        val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        val barColor = MaterialTheme.colorScheme.primary
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp)
                .height(4.dp),
        ) {
            drawRoundRect(
                color = trackColor,
                cornerRadius = CornerRadius(4f, 4f),
            )
            drawRoundRect(
                color = barColor,
                size = Size(size.width * fraction.coerceIn(0f, 1f), size.height),
                cornerRadius = CornerRadius(4f, 4f),
            )
        }
    }
}
