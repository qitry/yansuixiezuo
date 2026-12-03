package com.yansui.writer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.yansui.writer.R

/** Shared unlock dialog for viewer and editor. */
@Composable
fun UnlockDocumentDialog(
    wrongSecret: Boolean,
    onDismiss: () -> Unit,
    onUnlock: (secret: String, useRecoveryCode: Boolean) -> Unit,
) {
    var secret by rememberSaveable { mutableStateOf("") }
    var recoveryMode by rememberSaveable { mutableStateOf(false) }
    val errorText = if (wrongSecret) {
        stringResource(
            if (recoveryMode) R.string.workspace_wrong_recovery_code else R.string.workspace_wrong_password
        )
    } else {
        null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.encrypted_document_title)) },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.encrypted_document_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = secret,
                    onValueChange = { secret = it },
                    singleLine = true,
                    label = {
                        Text(
                            stringResource(
                                if (recoveryMode) {
                                    R.string.workspace_recovery_code
                                } else {
                                    R.string.workspace_password
                                }
                            )
                        )
                    },
                    visualTransformation = if (recoveryMode) {
                        androidx.compose.ui.text.input.VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                errorText?.let {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
                TextButton(
                    onClick = {
                        recoveryMode = !recoveryMode
                        secret = ""
                    },
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        stringResource(
                            if (recoveryMode) {
                                R.string.encrypted_use_password
                            } else {
                                R.string.encrypted_use_recovery
                            }
                        )
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (secret.isNotBlank()) onUnlock(secret, recoveryMode) },
                enabled = secret.isNotBlank()
            ) {
                Text(stringResource(R.string.encrypted_unlock))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
