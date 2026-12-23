package com.whtis.memosly.core.ui.component

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/**
 * Image captcha challenge returned by Artalk when a comment is rejected with `403`.
 *
 * The characters are shown as a `data:image/png;base64,…` payload, so no extra
 * network request is needed to render the dialog.
 */
@Composable
fun CaptchaDialog(
    imageDataUrl: String,
    isSubmitting: Boolean,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var code by remember(imageDataUrl) { mutableStateOf("") }
    val bitmap = remember(imageDataUrl) { decodeCaptcha(imageDataUrl) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text(text = "请输入验证码") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "验证码",
                        modifier = Modifier.height(60.dp),
                        contentScale = ContentScale.Fit,
                    )
                } else {
                    Text(
                        text = "验证码图片加载失败，可在网站端完成校验后再试",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !isSubmitting,
                    placeholder = { Text(text = "图中字符") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (code.isNotBlank() && !isSubmitting) onSubmit(code.trim())
                        },
                    ),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "评论站启用了图片验证码，校验通过后本条评论会自动发送",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(code.trim()) },
                enabled = code.isNotBlank() && !isSubmitting,
            ) {
                Text(text = if (isSubmitting) "校验中…" else "确认")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text(text = "取消")
            }
        },
    )
}

/** Decodes an inline `data:image/...;base64,…` string into a drawable bitmap. */
private fun decodeCaptcha(dataUrl: String): ImageBitmap? {
    if (dataUrl.isBlank()) return null
    val payload = dataUrl.substringAfter("base64,", dataUrl)
    return runCatching {
        val bytes = Base64.decode(payload, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}
