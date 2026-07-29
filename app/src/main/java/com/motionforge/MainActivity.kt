package com.motionforge

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.motionforge.ui.navigation.MotionForgeNavHost
import com.motionforge.ui.theme.MotionForgeTheme
import timber.log.Timber

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        Timber.d("MainActivity: onCreate")

        setContent {
            MotionForgeTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    MotionForgeNavHost(navController = navController)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Timber.d("MainActivity: onResume")
    }

    override fun onPause() {
        super.onPause()
        Timber.d("MainActivity: onPause")
    }

    override fun onDestroy() {
        super.onDestroy()
        Timber.d("MainActivity: onDestroy")
    }
}
