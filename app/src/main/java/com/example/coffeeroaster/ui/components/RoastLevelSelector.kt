package com.example.coffeeroaster.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.coffeeroaster.data.model.RoastLevel

@Composable
fun RoastLevelSelector(
    selectedLevel: RoastLevel?,
    onLevelSelected: (RoastLevel?) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    allowDeselection: Boolean = false
) {
    val scrollState = rememberScrollState()

    val selectedIndex = remember(selectedLevel) {
        if (selectedLevel == null) -1
        else RoastLevel.entries.indexOf(selectedLevel)
    }

    LaunchedEffect(selectedLevel) {
        if (selectedIndex >= 0) {
            val totalLevels = RoastLevel.entries.size
            if (totalLevels > 1 && scrollState.maxValue > 0) {
                val targetScroll = ((selectedIndex.toFloat() / (totalLevels - 1)) * scrollState.maxValue).toInt()
                scrollState.animateScrollTo(targetScroll)
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RoastLevel.entries.forEach { level ->
                val isSelected = selectedLevel == level
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (allowDeselection && isSelected) {
                            onLevelSelected(null)
                        } else {
                            onLevelSelected(level)
                        }
                    },
                    label = {
                        Text(
                            text = level.displayName,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }
    }
}
