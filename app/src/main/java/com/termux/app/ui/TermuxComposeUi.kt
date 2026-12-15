package com.termux.app.ui

import androidx.activity.compose.setContent
import com.termux.app.TermuxActivity

/** Entry point called from the Java [TermuxActivity]. */
object TermuxComposeUi {
    @JvmStatic
    fun attach(activity: TermuxActivity) {
        activity.setContent {
            TermuxMainScreen(activity)
        }
    }
}
