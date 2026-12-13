package com.ddiary.app.store

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ddiary.common.AppLocale
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.locale.resolveLocale
import com.ddiary.ui.screen.manualglucose.ManualGlucoseScreen
import com.ddiary.ui.screen.manualglucose.ManualGlucoseViewModel
import com.ddiary.ui.screen.manualglucose.manualGlucoseViewModelFactory
import com.ddiary.ui.theme.DdiaryTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The composition root resolves the device locale and the EP01 display unit, so the
        // :ui-core state holder never reads either (docs/specs/0006-ui-core.md).
        val factory = manualGlucoseViewModelFactory(
            resources = resources,
            dependencies = (application as DdiaryApplication).manualGlucose,
            locale = resolveLocale(AppLocale.SystemDefault, resources.configuration.locales[0]),
            displayUnit = DisplayUnit.MG_DL,
        )
        setContent {
            DdiaryTheme {
                val viewModel: ManualGlucoseViewModel = viewModel(factory = factory)
                ManualGlucoseScreen(viewModel)
            }
        }
    }
}
