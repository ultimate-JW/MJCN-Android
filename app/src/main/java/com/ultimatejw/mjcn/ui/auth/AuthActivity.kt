package com.ultimatejw.mjcn.ui.auth

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.ultimatejw.mjcn.databinding.ActivityAuthBinding
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class AuthActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAuthBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAuthBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.ultimatejw.mjcn.ui.common.applySystemBarInsets(binding.root)
    }
}
