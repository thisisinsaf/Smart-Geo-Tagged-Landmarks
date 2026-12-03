// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/MainActivity.kt
package com.example.landmarks.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.landmarks.BuildConfig
import com.example.landmarks.R
import com.example.landmarks.databinding.ActivityMainBinding

/**
 * Step 1 placeholder MainActivity to verify Gradle setup, ViewBinding,
 * Material 3 theme, and BuildConfig.API_KEY injection before building the 4-tab UI in Step 5.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Mask the API key when displaying status so the secret is verified without leaking it on screen.
        val keyStatus = if (BuildConfig.API_KEY.isBlank() || BuildConfig.API_KEY == "YOUR_API_KEY_HERE") {
            getString(R.string.setup_key_missing)
        } else {
            getString(R.string.setup_key_configured, BuildConfig.API_KEY.length)
        }
        binding.tvSetupStatus.text = getString(R.string.setup_status_template, keyStatus)
    }
}
