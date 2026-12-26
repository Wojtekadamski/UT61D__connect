package com.wadamski.ut61dconnect

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.wadamski.ut61dconnect.ui.Ut61dScreen
import com.wadamski.ut61dconnect.ui.Ut61dViewModel
import com.wadamski.ut61dconnect.ui.theme.UT61DConnectTheme

class MainActivity : ComponentActivity() {

    private val viewModel: Ut61dViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UT61DConnectTheme {
                Ut61dScreen(viewModel = viewModel)
            }
        }
    }
}
