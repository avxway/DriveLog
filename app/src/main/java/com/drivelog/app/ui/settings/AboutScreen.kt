package com.drivelog.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.drivelog.app.BuildConfig
import com.drivelog.app.R
import com.drivelog.app.ui.glass.BackButton
import com.drivelog.app.ui.glass.FloatingRowHeight
import com.drivelog.app.ui.glass.GlassBackground
import com.drivelog.app.ui.glass.GlassScene
import com.drivelog.app.ui.glass.PageTitle
import com.drivelog.app.ui.glass.fadeAtTop
import com.drivelog.app.ui.glass.flatGlass
import com.drivelog.app.ui.glass.forPage

@Composable
fun AboutScreen(contentPadding: PaddingValues, onBack: () -> Unit) {
    val context = LocalContext.current
    val email = stringResource(R.string.about_email_address)
    val gitHub = stringResource(R.string.about_github_url)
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
                Column {
                    PageTitle(R.string.app_name)
                    Text(
                        text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(Modifier.fillMaxWidth().flatGlass()) {
                    SettingRow(R.string.about_developer, R.string.about_developer_name)
                    Divider()
                    SettingAction(R.string.about_email, R.string.about_email_address) {
                        // Only email apps answer to this action.
                        val intent = Intent(Intent.ACTION_SENDTO, "mailto:$email".toUri())
                        context.open(intent, R.string.no_email_app)
                    }
                    Divider()
                    SettingAction(R.string.about_github, R.string.about_github_url) {
                        context.open(Intent(Intent.ACTION_VIEW, gitHub.toUri()), R.string.no_browser)
                    }
                }
            }
        },
    ) {
        BackButton(onBack, contentPadding)
    }
}

/** Shows [failure] if no app can open it. */
private fun Context.open(intent: Intent, @StringRes failure: Int) = try {
    startActivity(intent)
} catch (_: ActivityNotFoundException) {
    Toast.makeText(this, failure, Toast.LENGTH_LONG).show()
}
