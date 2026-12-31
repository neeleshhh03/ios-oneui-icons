package com.iosoneui.icons.config

import android.os.Build
import java.lang.reflect.Method

/**
 * Supported One UI Home releases.
 *
 * The version codes follow Samsung's `ro.build.version.oneui` numbering
 * (80000 = One UI 8.0, 80500 = One UI 8.5, 90000 = One UI 9.0).
 */
enum class OneUiRelease(val code: Int, val label: String) {
    ONE_UI_8_0(80000, "One UI 8.0"),
    ONE_UI_8_5(80500, "One UI 8.5"),
    ONE_UI_9_0(90000, "One UI 9.0"),
    UNKNOWN(-1, "Unsupported One UI");

    companion object {
        fun fromCode(code: Int): OneUiRelease = when (code) {
            80000 -> ONE_UI_8_0
            80500 -> ONE_UI_8_5
            90000 -> ONE_UI_9_0
            else -> UNKNOWN
        }
    }
}

/**
 * Versioned reflection targets. HoneySpace ships obfuscated helper classes
 * (`l1`, `f6.d0`, ...) whose names can move between One UI releases, so every
 * hook resolves its targets through the profile for the detected release.
 */
data class HookProfile(
    val release: OneUiRelease,
    /** `l1` - IconSource repository, constructor is hooked to retain the instance. */
    val iconSourceClass: String,
    /** `f6.d0` - in-memory icon cache / icon loader. */
    val iconCacheClass: String,
    /** `IconAndLabel(Bitmap, CharSequence)` entity. */
    val iconAndLabelClass: String,
    /** `ComponentKey` entity. */
    val componentKeyClass: String,
    /** `AppItem` entity. */
    val appItemClass: String,
    val launcherActivityInfoWrapperClass: String,
    val semWrapperClass: String,
    val packageEventOperatorClass: String,
    val liveIconSupplierClass: String,
    val liveIconSupplierCompanionClass: String,
    val liveIconManagerClass: String,
    val liveIconManagerIconClass: String,
    val liveIconManagerKeyClass: String,
    val liveIconManagerTypeClass: String,
    val drawableKtClass: String = "androidx.core.graphics.drawable.DrawableKt"
) {
    companion object {
        private const val L1 = "com.honeyspace.core.repository.l1"
        private const val CACHE = "f6.d0"
        private const val ICON_AND_LABEL = "com.honeyspace.sdk.source.entity.IconAndLabel"
        private const val COMPONENT_KEY = "com.honeyspace.sdk.source.entity.ComponentKey"
        private const val APP_ITEM = "com.honeyspace.sdk.source.entity.AppItem"
        private const val LAUNCHER_ACTIVITY_WRAPPER = "com.honeyspace.common.wrapper.LauncherActivityInfoWrapper"
        private const val SEM_WRAPPER = "com.honeyspace.sdk.SemWrapperKt"
        private const val PACKAGE_EVENT_OPERATOR = "com.honeyspace.ui.common.model.PackageEventOperator"
        private const val LIVE_SUPPLIER = "com.honeyspace.ui.common.iconview.LiveIconSupplier"
        private const val LIVE_SUPPLIER_COMPANION = "com.honeyspace.ui.common.iconview.LiveIconSupplier\$Companion"
        private const val LIVE_MANAGER = "com.honeyspace.common.iconview.LiveIconManager"
        private const val LIVE_MANAGER_ICON = "com.honeyspace.common.iconview.LiveIconManager\$Icon"
        private const val LIVE_MANAGER_KEY = "com.honeyspace.common.iconview.LiveIconManager\$LiveIconKey"
        private const val LIVE_MANAGER_TYPE = "com.honeyspace.common.iconview.LiveIconManager\$Type"

        fun forRelease(release: OneUiRelease): HookProfile? = when (release) {
            OneUiRelease.ONE_UI_8_0 -> profile(release)
            OneUiRelease.ONE_UI_8_5 -> profile(release)
            OneUiRelease.ONE_UI_9_0 -> profile(release)
            OneUiRelease.UNKNOWN -> null
        }

        private fun profile(release: OneUiRelease) = HookProfile(
            release = release,
            iconSourceClass = L1,
            iconCacheClass = CACHE,
            iconAndLabelClass = ICON_AND_LABEL,
            componentKeyClass = COMPONENT_KEY,
            appItemClass = APP_ITEM,
            launcherActivityInfoWrapperClass = LAUNCHER_ACTIVITY_WRAPPER,
            semWrapperClass = SEM_WRAPPER,
            packageEventOperatorClass = PACKAGE_EVENT_OPERATOR,
            liveIconSupplierClass = LIVE_SUPPLIER,
            liveIconSupplierCompanionClass = LIVE_SUPPLIER_COMPANION,
            liveIconManagerClass = LIVE_MANAGER,
            liveIconManagerIconClass = LIVE_MANAGER_ICON,
            liveIconManagerKeyClass = LIVE_MANAGER_KEY,
            liveIconManagerTypeClass = LIVE_MANAGER_TYPE
        )

        /**
         * Reads `ro.build.version.oneui`, falling back to `ro.build.version.sem`
         * and finally to the Android SDK level.
         */
        fun detectOneUiCode(): Int {
            readSystemProperty("ro.build.version.oneui")?.toIntOrNull()?.let { return it }
            readSystemProperty("ro.build.version.sem")?.toIntOrNull()?.let { return it }
            return when {
                Build.VERSION.SDK_INT >= 37 -> 90000
                Build.VERSION.SDK_INT == 36 -> 80000
                else -> -1
            }
        }

        private fun readSystemProperty(key: String): String? {
            return try {
                val clazz = Class.forName("android.os.SystemProperties")
                val get: Method = clazz.getMethod("get", String::class.java, String::class.java)
                val value = get.invoke(null, key, "") as? String
                value?.takeIf { it.isNotBlank() }
            } catch (_: Throwable) {
                null
            }
        }
    }
}
