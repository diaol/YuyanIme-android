package com.yuyan.imemodule.ui.fragment

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.setMargins
import androidx.fragment.app.Fragment
import com.yuyan.imemodule.R
import com.yuyan.imemodule.keyboard.KeyboardManager
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.prefs.InputFeedbacks
import com.yuyan.imemodule.view.widget.FeedbackSlider
import splitties.dimensions.dp
import splitties.views.dsl.core.add
import splitties.views.dsl.core.horizontalLayout
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.verticalLayout
import splitties.views.dsl.core.wrapContent
import kotlin.math.roundToInt

class KeyboardFeedbacksFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View = with(requireContext()) {
        val ctx = requireContext()
        val soundEnable by AppPrefs.getInstance().internal.keyPressSoundEnable
        val soundLevel by AppPrefs.getInstance().internal.keyPressSoundLevel
        val vibrationEnable by AppPrefs.getInstance().internal.keyPressVibrationEnable
        val vibrationLevel by AppPrefs.getInstance().internal.keyPressVibrationLevel

        val accent = getColor(R.color.feedback_accent)
        val track = getColor(R.color.feedback_track)
        val trackOff = getColor(R.color.feedback_track_off)
        val detailColor = getColor(R.color.feedback_label)
        val titleColor = getColor(R.color.feedback_title)
        val soundLabels = resources.getStringArray(R.array.sound_labels)
        val vibrationTitles = resources.getStringArray(R.array.vibrate_labels)
        var currentVibrationLevel = vibrationLevel.coerceIn(1, 6)
        var lastPreviewVibrationLevel = currentVibrationLevel

        val soundSlider = FeedbackSlider(ctx).apply {
            minValue = 0f
            maxValue = 100f
            step = 1f
            value = soundLevel.coerceIn(0, 100).toFloat()
            accentColor = accent
            trackColor = track
            labelColor = detailColor
            isEnabled = soundEnable
        }

        val switchStates = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val soundSwitch = SwitchCompat(ctx).apply {
            isChecked = soundEnable
            trackTintList = ColorStateList(switchStates, intArrayOf(accent, trackOff))
            thumbTintList = ColorStateList(switchStates, intArrayOf(Color.WHITE, Color.WHITE))
            setOnCheckedChangeListener { _, isChecked ->
                AppPrefs.getInstance().internal.keyPressSoundEnable.setValue(isChecked)
                soundSlider.isEnabled = isChecked
                if (isChecked) {
                    InputFeedbacks.soundEffect(InputFeedbacks.SoundEffect.Standard)
                }
            }
        }

        soundSlider.onValueChanged = { value, fromUser, settled ->
            if (fromUser && settled) {
                val level = value.roundToInt().coerceIn(0, 100)
                AppPrefs.getInstance().internal.keyPressSoundLevel.setValue(level)
                if (soundSwitch.isChecked) {
                    InputFeedbacks.soundEffect(InputFeedbacks.SoundEffect.Standard)
                }
            }
        }

        val vibrationSlider = FeedbackSlider(ctx).apply {
            minValue = 1f
            maxValue = 6f
            step = 1f
            value = currentVibrationLevel.toFloat()
            labels = vibrationTitles
            accentColor = accent
            trackColor = track
            labelColor = detailColor
            isEnabled = vibrationEnable
        }

        val vibrationSwitch = SwitchCompat(ctx).apply {
            isChecked = vibrationEnable
            trackTintList = ColorStateList(switchStates, intArrayOf(accent, trackOff))
            thumbTintList = ColorStateList(switchStates, intArrayOf(Color.WHITE, Color.WHITE))
            setOnCheckedChangeListener { _, isChecked ->
                AppPrefs.getInstance().internal.keyPressVibrationEnable.setValue(isChecked)
                vibrationSlider.isEnabled = isChecked
                if (isChecked) {
                    InputFeedbacks.hapticFeedback(this)
                }
            }
        }

        vibrationSlider.onValueChanged = { value, fromUser, settled ->
            if (fromUser) {
                val level = value.roundToInt().coerceIn(1, 6)
                currentVibrationLevel = level
                if (settled) {
                    AppPrefs.getInstance().internal.keyPressVibrationLevel.setValue(level)
                    if (level != lastPreviewVibrationLevel) {
                        lastPreviewVibrationLevel = level
                        InputFeedbacks.hapticFeedback(vibrationSlider)
                    }
                }
            }
        }

        val content = verticalLayout {
            setBackgroundColor(getColor(R.color.feedback_page))
            add(View(ctx), lParams(matchParent, dp(10)))

            add(verticalLayout {
                setBackgroundColor(getColor(R.color.feedback_card))
                setPadding(dp(16), dp(12), dp(16), dp(16))
                add(horizontalLayout {
                    gravity = Gravity.CENTER_VERTICAL
                    add(textView {
                        setText(R.string.button_sound_volume)
                        textSize = 16f
                        setTextColor(titleColor)
                    }, lParams(width = 0, height = dp(44), weight = 1f))
                    add(soundSwitch, lParams(wrapContent, wrapContent))
                }, lParams(matchParent, wrapContent))
                add(horizontalLayout {
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundResource(R.drawable.feedback_slider_field_bg)
                    setPadding(dp(18), 0, dp(18), 0)
                    add(textView {
                        setText(soundLabels[0])
                        textSize = 13f
                        setTextColor(detailColor)
                    }, lParams(wrapContent, wrapContent))
                    add(soundSlider, lParams(width = 0, height = wrapContent, weight = 1f).apply {
                        setMargins(dp(11), 0, dp(12), 0)
                    })
                    add(textView {
                        setText(soundLabels[1])
                        textSize = 13f
                        setTextColor(detailColor)
                    }, lParams(wrapContent, wrapContent))
                }, lParams(matchParent, dp(60)).apply {
                    topMargin = dp(12)
                })
            }, lParams(matchParent, wrapContent))

            add(View(ctx).apply {
                setBackgroundColor(getColor(R.color.feedback_separator))
            }, lParams(matchParent, dp(1)).apply {
                setMargins(dp(12), 0, dp(12), 0)
            })

            add(verticalLayout {
                setBackgroundColor(getColor(R.color.feedback_card))
                setPadding(dp(16), dp(12), dp(16), dp(16))
                add(horizontalLayout {
                    gravity = Gravity.CENTER_VERTICAL
                    add(textView {
                        setText(R.string.button_vibration_amplitude)
                        textSize = 16f
                        setTextColor(titleColor)
                    }, lParams(width = 0, height = dp(44), weight = 1f))
                    add(vibrationSwitch, lParams(wrapContent, wrapContent))
                }, lParams(matchParent, wrapContent))
                add(verticalLayout {
                    setBackgroundResource(R.drawable.feedback_slider_field_bg)
                    setPadding(dp(18), dp(8), dp(18), dp(10))
                    add(vibrationSlider, lParams(matchParent, wrapContent))
                }, lParams(matchParent, wrapContent).apply {
                    topMargin = dp(12)
                })
            }, lParams(matchParent, wrapContent))

            add(View(ctx), lParams(matchParent, dp(10)))
        }

        ScrollView(ctx).apply {
            isFillViewport = true
            setBackgroundColor(getColor(R.color.feedback_page))
            addView(content, FrameLayout.LayoutParams(matchParent, wrapContent))
        }
    }

    override fun onResume() {
        super.onResume()
        (activity as AppCompatActivity).supportActionBar?.setTitle(R.string.keyboard_feedback)
    }

    override fun onStop() {
        super.onStop()
        KeyboardManager.instance.clearKeyboard()
    }
}
