package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.permissions.FocusPermissionType
import com.example.domain.permissions.SmartPermissionState
import com.example.ui.theme.FocusIndigo

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartPermissionBanner(
    state: SmartPermissionState,
    onAllowClick: (FocusPermissionType) -> Unit,
    onLaterClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryMissing = state.primaryMissing
    if (!state.shouldShowBanner || primaryMissing == null) return

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = FocusIndigo.copy(alpha = 0.08f)
        ),
        border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.25f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("smart_permission_banner")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = null,
                    tint = FocusIndigo,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = state.copy.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = FocusIndigo
                )
            }

            Text(
                text = state.copy.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (state.copy.itemLabels.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.copy.itemLabels.forEach { label ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = FocusIndigo.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = FocusIndigo,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onLaterClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("smart_permission_later_btn")
                ) {
                    Text("পরে দেখবো", fontWeight = FontWeight.Medium)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { onAllowClick(primaryMissing) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("smart_permission_allow_btn")
                ) {
                    Text("চালু করুন", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
