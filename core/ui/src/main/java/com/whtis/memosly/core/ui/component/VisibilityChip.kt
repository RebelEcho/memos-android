package com.whtis.memosly.core.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.whtis.memosly.core.model.Visibility
import com.whtis.memosly.core.ui.R

@Composable
fun VisibilityChip(
    visibility: Visibility,
    modifier: Modifier = Modifier,
) {
    val (label, color) = when (visibility) {
        Visibility.PUBLIC -> stringResource(R.string.visibility_public) to MaterialTheme.colorScheme.primary
        Visibility.PROTECTED -> stringResource(R.string.visibility_protected) to MaterialTheme.colorScheme.tertiary
        Visibility.PRIVATE -> stringResource(R.string.visibility_private) to MaterialTheme.colorScheme.error
        Visibility.UNKNOWN -> stringResource(R.string.visibility_unknown) to MaterialTheme.colorScheme.outline
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        color = color.copy(alpha = 0.1f),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
