package com.termux.app.activities

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import com.termux.app.ui.SettingsScreen
import com.termux.app.ui.TermuxTheme
import com.termux.shared.activity.media.AppCompatActivityUtils
import com.termux.shared.theme.NightMode

class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        AppCompatActivityUtils.setNightMode(this, NightMode.getAppNightMode().getName(), true)

        setContent {
            TermuxTheme {
                SettingsScreen()
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }
}
