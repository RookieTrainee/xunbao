package com.zengzhihui.findit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.zengzhihui.findit.ui.Bg
import com.zengzhihui.findit.ui.FindItApp
import com.zengzhihui.findit.ui.FindItTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FindItTheme {
                Surface(color = Bg, modifier = Modifier.fillMaxSize()) {
                    FindItApp()
                }
            }
        }
    }
}
