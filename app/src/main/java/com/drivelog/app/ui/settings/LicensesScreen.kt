package com.drivelog.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import com.drivelog.app.R
import com.drivelog.app.ui.glass.BackButton
import com.drivelog.app.ui.glass.FloatingRowHeight
import com.drivelog.app.ui.glass.GlassBackground
import com.drivelog.app.ui.glass.GlassScene
import com.drivelog.app.ui.glass.PageTitle
import com.drivelog.app.ui.glass.fadeAtTop
import com.drivelog.app.ui.glass.forPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The notices that the licenses of the libraries ask for. */
@Composable
fun LicensesScreen(contentPadding: PaddingValues, onBack: () -> Unit) {
    val resources = LocalResources.current
    val paragraphs by produceState<List<String>?>(null) {
        value = withContext(Dispatchers.IO) {
            resources.openRawResource(R.raw.licenses).bufferedReader().use { it.readText() }
                .split(Regex("\\n{2,}"))
        }
    }
    GlassScene(
        content = {
            GlassBackground()
            // An empty list would forget how far it was scrolled before a rotation.
            val loaded = paragraphs ?: return@GlassScene
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = contentPadding.calculateTopPadding())
                    .fadeAtTop(),
                contentPadding = contentPadding.forPage(top = FloatingRowHeight),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { PageTitle(R.string.licenses) }
                items(loaded) { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        },
    ) {
        BackButton(onBack, contentPadding)
    }
}
