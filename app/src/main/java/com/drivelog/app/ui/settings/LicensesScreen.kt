package com.drivelog.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.drivelog.app.R
import com.drivelog.app.ui.glass.BackButton
import com.drivelog.app.ui.glass.FloatingRowHeight
import com.drivelog.app.ui.glass.GlassBackground
import com.drivelog.app.ui.glass.GlassScene
import com.drivelog.app.ui.glass.PageTitle
import com.drivelog.app.ui.glass.fadeAtTop
import com.drivelog.app.ui.glass.flatGlass
import com.drivelog.app.ui.glass.forPage

/** What the app is made of, and the name of the license of each. */
private val Licenses = listOf(
    R.string.app_name to R.string.license_app,
    R.string.licensed_android to R.string.license_apache,
    R.string.licensed_libraries to R.string.license_apache,
    R.string.licensed_icons to R.string.license_apache,
    R.string.licensed_maplibre to R.string.license_bsd,
    R.string.licensed_maplibre_parts to R.string.license_maplibre_parts,
    R.string.licensed_map_styles to R.string.license_map_styles,
    R.string.licensed_map_data to R.string.license_map_data,
)

/** Only the names. The full texts are in `res/raw/licenses.txt`, which is part of the app but not shown. */
@Composable
fun LicensesScreen(contentPadding: PaddingValues, onBack: () -> Unit) {
    GlassScene(
        content = {
            GlassBackground()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = contentPadding.calculateTopPadding())
                    .fadeAtTop()
                    .verticalScroll(rememberScrollState())
                    .padding(contentPadding.forPage(top = FloatingRowHeight)),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                PageTitle(R.string.licenses)
                Column(Modifier.fillMaxWidth().flatGlass()) {
                    Licenses.forEachIndexed { index, (work, license) ->
                        if (index > 0) Divider()
                        SettingRow(work, license)
                    }
                }
            }
        },
    ) {
        BackButton(onBack, contentPadding)
    }
}
