package com.example.myapplication

import android.os.Bundle
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowCompat
import com.yalantis.ucrop.UCropActivity

class MyUCropActivity : UCropActivity() {


    // profile image crop page

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, true)

        val root = window.decorView

        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->

            val statusBar =
                insets.getInsets(
                    WindowInsetsCompat.Type.statusBars()
                )

            view.setPadding(
                0,
                statusBar.top,
                0,
                0
            )

            insets
        }
    }
}