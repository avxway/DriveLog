package com.drivelog.app.ui.glass

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.drivelog.app.R

/** Room to leave below the status bar for the buttons that float there. */
val FloatingRowHeight = 72.dp

/** Place it in the top start corner of a [GlassScene]. */
@Composable
fun BackButton(onBack: () -> Unit, contentPadding: PaddingValues) {
    GlassIconButton(
        icon = R.drawable.ic_arrow_back,
        label = R.string.back,
        onClick = onBack,
        modifier = Modifier.padding(contentPadding.forPage(contentPadding.calculateTopPadding() + 8.dp)),
    )
}

@Composable
fun GlassIconButton(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassButton(onClick, modifier) { Icon(painterResource(icon), stringResource(label)) }
}
