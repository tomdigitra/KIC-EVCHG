package com.tompark.evcharge

import android.app.Activity
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * 안드로이드 15부터 앱 화면이 상태표시줄 뒤까지 그려진다.
 * 헤더 위쪽에 상태표시줄 높이만큼, 화면 아래에 내비게이션 바/키보드 높이만큼 여백을 준다.
 */
fun Activity.applyInsets(root: View, header: View) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    WindowCompat.getInsetsController(window, root).isAppearanceLightStatusBars = false
    val headerTop = header.paddingTop
    ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
        header.updatePadding(top = headerTop + bars.top)
        v.updatePadding(left = bars.left, right = bars.right, bottom = maxOf(bars.bottom, ime.bottom))
        WindowInsetsCompat.CONSUMED
    }
}
