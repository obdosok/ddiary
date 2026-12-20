package com.ddiary.app.store

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ddiary.ui.theme.DdiaryTheme

/**
 * Shown by Health Connect for "why does this app read my data" (docs/specs/0005-ingestion-and-platform.md
 * section 3). It reads nothing and uses no network: a fixed text and a close button.
 */
class HealthConnectRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DdiaryTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        Text(stringResource(R.string.health_connect_rationale_text))
                        Button(onClick = { finish() }) {
                            Text(stringResource(R.string.health_connect_rationale_close))
                        }
                    }
                }
            }
        }
    }
}
