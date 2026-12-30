package com.example

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.PhoneCareRoot
import com.example.ui.PhoneCareViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: PhoneCareViewModel by viewModels {
        val app = application as PhoneCareApp
        PhoneCareViewModel.Factory(app, app.container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PhoneCareRoot(viewModel = viewModel)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val label = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> "Volume Up"
            KeyEvent.KEYCODE_VOLUME_DOWN -> "Volume Down"
            else -> null
        }
        if (label != null) {
            viewModel.reportPhysicalKey(label)
        }
        return super.onKeyDown(keyCode, event)
    }
}
