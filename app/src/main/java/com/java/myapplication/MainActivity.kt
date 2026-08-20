package com.java.myapplication

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.java.myapplication.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: FastbootViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        viewModel = ViewModelProvider(
            this,
            FastbootViewModel.Factory(applicationContext)
        )[FastbootViewModel::class.java]

        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                FastbootScreen(viewModel)
            }
        }
    }
}