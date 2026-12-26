package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.protocol.RunMode

@Composable
fun ChatInputBar(
    input: String,
    sending: Boolean,
    activeTurn: Boolean,
    enabled: Boolean,
    runMode: RunMode,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onSteer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(6.dp))
            val noticeRes = when (runMode) {
                RunMode.MANUAL -> R.string.session_sandbox_notice
                RunMode.AUTO -> R.string.session_notice_auto
                RunMode.FULL_ACCESS -> R.string.session_notice_full
            }
            Text(
                text = stringResource(noticeRes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = onInputChange,
                    modifier = Modifier.weight(1f),
                    enabled = enabled && !sending,
                    placeholder = {
                        Text(
                            stringResource(
                                if (activeTurn) R.string.session_input_steer_placeholder else R.string.session_input_placeholder,
                            ),
                        )
                    },
                    maxLines = 6,
                    shape = RoundedCornerShape(22.dp),
                )
                if (sending) {
                    FilledIconButton(onClick = {}, enabled = false, modifier = Modifier.size(48.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                } else if (activeTurn) {
                    FilledIconButton(
                        onClick = onSteer,
                        enabled = enabled && input.isNotBlank(),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.session_steer),
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onStop,
                        enabled = enabled,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = stringResource(R.string.session_stop),
                        )
                    }
                } else {
                    FilledIconButton(
                        onClick = onSend,
                        enabled = enabled && input.isNotBlank(),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.session_send),
                        )
                    }
                }
            }
        }
    }
}
