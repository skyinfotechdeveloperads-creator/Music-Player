package com.musicplayre.audiocutter.activities

import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.AudioPermission
import com.musicplayre.audiocutter.utils.Onboarding

class PermissionActivity : OnboardActivity() {

    private lateinit var allowButton: TextView
//    private lateinit var laterButton: TextView
    private var asked = false

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            asked = true
            if (granted) openTheme() else refreshButtons()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_permission)
        bindInsets(R.id.permission_root)
        bindBenefits()
        Animations.fadeIn(findViewById(R.id.permission_hero))
        loadAd(findViewById(R.id.permission_ad))

        allowButton = findViewById(R.id.permission_allow)
//        laterButton = findViewById(R.id.permission_later)
        Animations.pressable(allowButton)
//        Animations.pressable(laterButton)
        allowButton.setOnClickListener {
            if (AudioPermission.isGranted(this)) openTheme()
            else permissionLauncher.launch(AudioPermission.name)
        }
//        laterButton.setOnClickListener { openTheme() }
        refreshButtons()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = finishAffinity()
        })
    }

    private fun bindBenefits() {
        fun bind(rootId: Int, icon: Int, title: Int, desc: Int) {
            val root = findViewById<View>(rootId)
            root.findViewById<ImageView>(R.id.benefit_icon).setImageResource(icon)
            root.findViewById<TextView>(R.id.benefit_title).setText(title)
            root.findViewById<TextView>(R.id.benefit_desc).setText(desc)
        }
        bind(R.id.permission_benefit_library, R.drawable.ic_onboard_library, R.string.permission_benefit_library, R.string.permission_benefit_library_desc)
        bind(R.id.permission_benefit_play, R.drawable.ic_onboard_play, R.string.permission_benefit_play, R.string.permission_benefit_play_desc)
        bind(R.id.permission_benefit_privacy, R.drawable.ic_onboard_privacy, R.string.permission_benefit_privacy, R.string.permission_benefit_privacy_desc)
    }

    private fun refreshButtons() {
        val granted = AudioPermission.isGranted(this)
        allowButton.setText(if (granted) R.string.onboard_continue else R.string.permission_allow)
//        laterButton.isVisible = !granted
        if (!granted && asked) allowButton.setText(R.string.permission_allow)
    }

    private fun openTheme() {
        LibraryRepository(this).permissionStepDone = true
        startActivity(Onboarding.nextIntent(this, Onboarding.Step.PERMISSION))
        finish()
    }
}
