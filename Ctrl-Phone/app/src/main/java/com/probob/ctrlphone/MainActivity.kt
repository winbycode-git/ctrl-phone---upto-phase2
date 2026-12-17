package com.probob.ctrlphone

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.probob.ctrlphone.ui.navigation.ReplockAppRoot
import com.probob.ctrlphone.ui.theme.CtrlPhoneTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CtrlPhoneTheme {
                ReplockAppRoot()
            }
        }
    }
}
