package com.yuyan.imemodule.singleton

import android.content.Context
import com.yuyan.imemodule.application.Launcher
import com.yuyan.imemodule.data.theme.ThemeManager.prefs
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.utils.DevicesUtils
import kotlin.math.max
import kotlin.math.min

/**
 * Global environment configurations for showing soft keyboard and candidate
 * view. All original dimension values are defined in float, and the real size
 * is calculated from the float values of and screen size. In this way, this
 * input method can work even when screen size is changed.
 * 该类保存布局的一些尺寸。比如：屏幕的宽度、屏幕的高度
 * 、按键的高度、候选词区域的高度、按键气泡宽度比按键宽度大的差值、按键气泡高度比按键高度大的差值、正常按键中文本的大小
 * 、功能按键中文本的大小、正常按键气泡中文本的大小、功能按键气泡中文本的大小。
 */
class EnvironmentSingleton private constructor() {
    var systemNavbarWindowsBottom = 0 // 导航栏高度
    var mScreenWidth = 0 // 屏幕的宽度
    var mScreenHeight = 0 // 屏幕的高度
    var inputAreaHeight = 0 // 键盘区域高度
    var inputAreaWidth = 0 // 键盘区域宽度
    var skbWidth = 0 // 键盘按键区域、候选词区域宽度
        private set
    var skbHeight = 0 // 键盘按键区高度
        private set
    var holderWidth = 0 // 单手模式下键盘占位区域宽度
        private set
    var heightForCandidatesArea = 0 // 候选词区域的高度
    var heightForcomposing = 0 // 候选词拼音区域的高度
    var heightForCandidates = 0 // 候选词区域的高度
    var heightForFullDisplayBar = 0 // 智能导航栏高度
    var heightForKeyboardMove = 0 // 悬浮键盘移动条高度
    var toolbarIconSize = 0 // 候选栏工具栏图标尺寸（固定，不随候选词字号缩放）
        private set
    var keyTextSize = 0 // 正常按键中文本的大小
    var keyTextSmallSize = 0 // 正常按键中文本的大小,小值
    var candidateTextSize = 0f // 候选词字体大小
    var composingTextSize = 0f // 候选词字体大小
    var isLandscape = false //键盘是否横屏
    var keyXMargin = 0 //键盘按键水平间距
    var keyYMargin = 0 //键盘按键垂直间距
    // 按键 + 候选词+拼音总高度，值是相对于竖屏宽度，横屏高度。
    private var keyboardHeightRatio = 0f
    private var keyboardWidthRatio = 0f
    private var keyboardOffsetXRatio = 0f
    var keyboardAvailableWidth = 0 // 键盘可用于布局的宽度（已扣除单手模式占位）
        private set
    private var keyboardScreenHeight = 0 // 计算键盘高度比例的基准尺寸
    var keyboardOffsetX = 0 // 非悬浮键盘相对居中位置的水平偏移（px）
        private set

    init {
        initData()
    }

    fun initData(context: Context = Launcher.instance.context) {
        val resources = context.resources
        val dm = resources.displayMetrics
        mScreenWidth = dm.widthPixels
        mScreenHeight = dm.heightPixels
        isLandscape = mScreenHeight <= mScreenWidth
        var screenWidthVertical = mScreenWidth
        keyboardScreenHeight = mScreenHeight
        if (keyboardModeFloat) {
            screenWidthVertical = (min(dm.widthPixels, dm.heightPixels) * 3f / 4).toInt()
            keyboardScreenHeight = (max(dm.widthPixels, dm.heightPixels) * 3f / 4).toInt()
        }
        val oneHandedMod = AppPrefs.getInstance().keyboardSetting.oneHandedModSwitch.getValue()
        // 键盘占位宽度（用于单手模式），值是相对于竖屏宽度，横屏高度。
        holderWidth = if (oneHandedMod) (screenWidthVertical * 0.2f).toInt() else 0
        keyboardAvailableWidth = screenWidthVertical - holderWidth
        inputAreaWidth = keyboardAvailableWidth

        val internal = AppPrefs.getInstance().internal
        keyboardHeightRatio = (if (isLandscape) internal.keyboardHeightRatioLandscape else internal.keyboardHeightRatio).getValue()
        keyboardWidthRatio = widthRatioPref().getValue()
        keyboardOffsetXRatio = offsetRatioPref().getValue()
        updateGeometry()
    }

    /**
     * 按比例更新键盘高度/宽度/水平偏移并重新计算派生尺寸，persist 为 true 时写入偏好。
     */
    fun updateGeometry(heightRatio: Float = keyboardHeightRatio, widthRatio: Float = keyboardWidthRatio, offsetRatio: Float = keyboardOffsetXRatio, persist: Boolean = false) {
        keyboardHeightRatio = heightRatio.coerceIn(if (isLandscape) 0.25f else 0.18f, if (isLandscape) 0.75f else 0.48f)
        val minWidth = keyboardMinWidthRatio
        keyboardWidthRatio = widthRatio.coerceIn(minWidth, 1f)
        keyboardOffsetXRatio = if (keyboardModeFloat) 0f else offsetRatio.coerceIn(-1f, 1f)
        skbWidth = (keyboardAvailableWidth * keyboardWidthRatio).toInt().coerceAtLeast(1)
        skbHeight = (keyboardScreenHeight * keyboardHeightRatio).toInt().coerceAtLeast(1)
        candidateTextSize = AppPrefs.getInstance().keyboardSetting.candidateTextSize.getValue().toFloat()
        heightForCandidatesArea = DevicesUtils.dip2px(candidateTextSize * 2.1f).coerceIn(DevicesUtils.dip2px(42), DevicesUtils.dip2px(84))
        heightForCandidates = (heightForCandidatesArea * 0.66f).toInt()
        heightForcomposing = heightForCandidatesArea - heightForCandidates
        composingTextSize = candidateTextSize * 0.53f
        toolbarIconSize = DevicesUtils.dip2px(40)
        heightForFullDisplayBar = max(
            (skbHeight * AppPrefs.getInstance().internal.fullDisplayBarHeightRatio.getValue()).toInt(), DevicesUtils.dip2px(36)
        )
        heightForKeyboardMove = (heightForCandidatesArea * 0.2f).toInt()
        val keyboardFontSizeRatio = prefs.keyboardFontSize.getValue()/100f
        keyTextSize = (skbHeight * 0.06f * keyboardFontSizeRatio).toInt()
        keyTextSmallSize = (skbHeight * 0.04f * keyboardFontSizeRatio).toInt()
        keyXMargin = (prefs.keyXMargin.getValue() / 1000f * skbWidth).toInt()
        keyYMargin = (prefs.keyYMargin.getValue() / 1000f * skbHeight).toInt()
        inputAreaHeight = skbHeight + heightForCandidatesArea
        keyboardOffsetX = (keyboardOffsetXRatio * maxHorizontalOffset).toInt()
        if (persist) {
            (if (isLandscape) AppPrefs.getInstance().internal.keyboardHeightRatioLandscape
            else AppPrefs.getInstance().internal.keyboardHeightRatio).setValue(keyboardHeightRatio)
            widthRatioPref().setValue(keyboardWidthRatio)
            offsetRatioPref().setValue(keyboardOffsetXRatio)
        }
    }

    fun resetGeometry() {
        val internal = AppPrefs.getInstance().internal
        (if (isLandscape) internal.keyboardHeightRatioLandscape else internal.keyboardHeightRatio)
            .setValue(if (isLandscape) 0.5f else 0.3f)
        widthRatioPref().setValue(if (isLandscape && !keyboardModeFloat) 0.7f else 1f)
        offsetRatioPref().setValue(0f)
        internal.keyboardBottomPaddingFloat.setValue(DevicesUtils.dip2px(100))
        internal.keyboardBottomPaddingLandscapeFloat.setValue(DevicesUtils.dip2px(50))
        internal.keyboardRightPaddingFloat.setValue(DevicesUtils.dip2px(20))
        internal.keyboardRightPaddingLandscapeFloat.setValue(DevicesUtils.dip2px(20))
        internal.keyboardBottomPadding.setValue(0)
        internal.keyboardRightPadding.setValue(0)
        initData()
    }

    private fun widthRatioPref() = AppPrefs.getInstance().internal.let {
        when {
            keyboardModeFloat && isLandscape -> it.keyboardWidthRatioLandscapeFloat
            keyboardModeFloat -> it.keyboardWidthRatioFloat
            isLandscape -> it.keyboardWidthRatioLandscape
            else -> it.keyboardWidthRatio
        }
    }

    private fun offsetRatioPref() = AppPrefs.getInstance().internal.let {
        if (isLandscape) it.keyboardOffsetXRatioLandscape else it.keyboardOffsetXRatio
    }

    val keyboardHeightBasePx: Int
        get() = keyboardScreenHeight

    val maxHorizontalOffset: Int
        get() = ((inputAreaWidth - skbWidth) / 2).coerceAtLeast(0)

    val keyboardMinWidthRatio: Float
        get() = max(if (keyboardModeFloat || isLandscape) 0.5f else 0.65f,
            DevicesUtils.dip2px(300f).toFloat() / keyboardAvailableWidth.coerceAtLeast(1)
        ).coerceAtMost(1f)

    val keyboardOffsetRatio: Float
        get() = keyboardOffsetXRatio

    val keyBoardHeightRatio: Float
        get() = keyboardHeightRatio

    val keyBoardWidthRatio: Float
        get() = keyboardWidthRatio

    var keyboardModeFloat:Boolean  // 悬浮键盘模式
        get() = if (isLandscape)AppPrefs.getInstance().internal.keyboardModeFloatLandscape.getValue() else AppPrefs.getInstance().internal.keyboardModeFloat.getValue()
        set(isFloatMode) {
            if(isLandscape) AppPrefs.getInstance().internal.keyboardModeFloatLandscape.setValue(isFloatMode)
            else AppPrefs.getInstance().internal.keyboardModeFloat.setValue(isFloatMode)
        }

    val skbAreaHeight:Int
        get() = instance.inputAreaHeight + if(!instance.keyboardModeFloat) {
            AppPrefs.getInstance().internal.keyboardBottomPadding.getValue() + instance.systemNavbarWindowsBottom +
            if(AppPrefs.getInstance().internal.fullDisplayKeyboardEnable.getValue()) instance.heightForFullDisplayBar else 0
        } else instance.heightForKeyboardMove

    val leftMarginWidth:Int
        get() = (instance.inputAreaWidth - instance.skbWidth)/2

    companion object {
        private var mInstance: EnvironmentSingleton? = null
        @JvmStatic
			val instance: EnvironmentSingleton
            get() {
                if (null == mInstance) {
                    mInstance = EnvironmentSingleton()
                }
                return mInstance!!
            }
    }
}
