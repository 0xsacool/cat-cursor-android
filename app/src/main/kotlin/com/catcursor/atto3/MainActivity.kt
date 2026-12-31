package com.catcursor.atto3

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.catcursor.atto3.ui.main.MainScreen
import com.catcursor.atto3.ui.theme.CatCursorAtto3Theme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CatCursorAtto3Theme {
                MainScreen()
            }
        }
    }
}
