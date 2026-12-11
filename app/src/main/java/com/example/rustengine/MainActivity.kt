package com.example.rustengine

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.rustengine.ui.ChessboardScreen
import com.example.rustengine.ui.theme.RustEngineTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RustEngineTheme {
                ChessboardScreen()
            }
        }
    }
}
