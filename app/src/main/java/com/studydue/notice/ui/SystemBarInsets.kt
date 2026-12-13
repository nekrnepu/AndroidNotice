package com.studydue.notice.ui

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/** Keeps app content below the status bar, including Android 15 edge-to-edge layout. */
object SystemBarInsets {
    fun apply(root: View) {
        val initialTop = root.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val top = insets.getInsets(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
            ).top
            view.updatePadding(top = initialTop + top)
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }
}
