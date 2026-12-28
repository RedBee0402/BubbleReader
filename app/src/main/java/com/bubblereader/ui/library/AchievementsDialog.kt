@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.bubblereader.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bubblereader.data.achievements.AchievementCategory
import com.bubblereader.data.achievements.AchievementDef
import com.bubblereader.data.achievements.AchievementInput
import com.bubblereader.data.achievements.AchievementTier
import com.bubblereader.data.achievements.Achievements
import com.bubblereader.data.db.UnlockedAchievementEntity
import com.bubblereader.ui.theme.Spacing
import com.bubblereader.ui.theme.monoSmallStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AchievementsDialog(
    input: AchievementInput,
    unlocked: List<UnlockedAchievementEntity>,
    onDismiss: () -> Unit,
) {
    val unlockedById = remember(unlocked) { unlocked.associateBy { it.id } }
    val unlockedCount = remember(unlockedById) { Achievements.all.count { it.id in unlockedById } }
    val dateFormat = remember { SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()) }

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
                    .widthIn(max = 720.dp)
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
                            Text("Достижения", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = "Открыто $unlockedCount из ${Achievements.TOTAL_COUNT} • комикс-стиль",
                                style = monoSmallStyle(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Закрыть") }
                    }
                    LinearProgressIndicator(
                        progress = { unlockedCount.toFloat() / Achievements.TOTAL_COUNT.toFloat() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.xl, vertical = Spacing.xs)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                    )
                    HorizontalDivider(modifier = Modifier.padding(top = Spacing.xs))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(
                            start = Spacing.l,
                            end = Spacing.l,
                            top = Spacing.m,
                            bottom = Spacing.xxl,
                        ),
                        verticalArrangement = Arrangement.spacedBy(Spacing.s),
                    ) {
                        AchievementCategory.entries.forEach { category ->
                            val defs = Achievements.all.filter { it.category == category }
                            val openedInCategory = defs.count { it.id in unlockedById }
                            item(key = "category_${category.name}") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = Spacing.xs, end = Spacing.xs, top = Spacing.s, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                                ) {
                                    Text(
                                        text = category.label,
                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "$openedInCategory / ${defs.size}",
                                        style = monoSmallStyle(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            items(defs, key = { it.id }) { def ->
                                AchievementRow(
                                    def = def,
                                    input = input,
                                    unlock = unlockedById[def.id],
                                    dateFormat = dateFormat,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AchievementRow(
    def: AchievementDef,
    input: AchievementInput,
    unlock: UnlockedAchievementEntity?,
    dateFormat: SimpleDateFormat,
) {
    val unlocked = unlock != null
    val tierColor = tierColor(def.tier)
    val rawProgress = Achievements.rawProgress(def, input)
    val fraction = (rawProgress.toFloat() / def.target.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (unlocked) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.m),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(tierColor.copy(alpha = if (unlocked) 0.26f else 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = def.icon,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.alpha(if (unlocked) 1f else 0.5f),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    Text(
                        text = def.title,
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                        color = if (unlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = tierColor.copy(alpha = if (unlocked) 0.22f else 0.10f),
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ) {
                        Text(
                            text = def.tier.label,
                            modifier = Modifier.padding(horizontal = Spacing.xs, vertical = 1.dp),
                            style = monoSmallStyle(),
                        )
                    }
                }
                Text(
                    text = def.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (unlocked) {
                    Text(
                        text = "🏆 Открыто ${dateFormat.format(Date(unlock.unlockedAt))}",
                        style = monoSmallStyle(),
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    Spacer(Modifier.height(2.dp))
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = tierColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                    Text(
                        text = "${rawProgress.coerceAtMost(def.target)} / ${def.target}",
                        style = monoSmallStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun tierColor(tier: AchievementTier): Color = when (tier) {
    AchievementTier.BRONZE -> Color(0xFFC0763B)
    AchievementTier.SILVER -> Color(0xFF9AA8BA)
    AchievementTier.GOLD -> Color(0xFFE0A800)
    AchievementTier.LEGENDARY -> Color(0xFF9B5CF6)
}
