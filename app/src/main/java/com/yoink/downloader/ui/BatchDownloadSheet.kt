package com.yoink.downloader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yoink.downloader.core.MediaKind
import com.yoink.downloader.core.UrlUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchDownloadSheet(
    onDismiss: () -> Unit,
    onEnqueueBatch: (urls: List<String>, kind: MediaKind) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(MediaKind.VIDEO) }

    val extracted = remember(text) {
        UrlUtils.extractAllUrls(text)
    }
    val validUrls = remember(extracted) {
        extracted.map { UrlUtils.normalizeUrl(it) }.filter { UrlUtils.isValidMediaUrl(it) }
    }
    val invalidCount = extracted.size - validUrls.size

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Batch downloader",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Paste one URL per line. Invalid links are skipped automatically without stopping the queue.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                minLines = 5,
                maxLines = 9,
                shape = RoundedCornerShape(14.dp),
                placeholder = { Text("https://youtube.com/watch?v=...\nhttps://youtu.be/...") },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = kind == MediaKind.VIDEO,
                    onClick = { kind = MediaKind.VIDEO },
                    label = { Text("Best MP4 (all)") },
                )
                FilterChip(
                    selected = kind == MediaKind.AUDIO,
                    onClick = { kind = MediaKind.AUDIO },
                    label = { Text("Audio only (all)") },
                )
            }

            if (extracted.isNotEmpty()) {
                Text(
                    text = "${validUrls.size} valid link${if (validUrls.size == 1) "" else "s"}" +
                        if (invalidCount > 0) " · $invalidCount skipped" else "",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(0.4f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = { onEnqueueBatch(validUrls, kind) },
                    enabled = validUrls.isNotEmpty(),
                    modifier = Modifier
                        .weight(0.6f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text("Queue ${validUrls.size}", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
