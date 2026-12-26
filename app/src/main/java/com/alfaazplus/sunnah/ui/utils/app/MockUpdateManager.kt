package com.alfaazplus.sunnah.ui.utils.app

import com.alfaazplus.sunnah.BuildConfig
import com.alfaazplus.sunnah.api.models.AppUpdate

/**
 * Local-only debug helper for visually testing the consolidated update banner,
 * What's New sheet, resource update rows, and major/critical update dialogs without
 * modifying remote JSON files.
 *
 * Set [enabled] to `true` and pick a [scenario] while testing locally.
 */
object MockUpdateManager {
    data class ResourceCounts(
        val translations: Int = 0,
    )

    enum class Scenario {
        AppAndResources,
        AppOnlyWithNotes,
        AppOnlyWithoutNotes,
        MajorWithNotes,
        ResourcesOnly,
        CriticalWithNotes,
    }

    var enabled: Boolean = false
        get() = BuildConfig.DEBUG && field

    var scenario: Scenario = Scenario.AppAndResources

    fun mockUpdates(): List<AppUpdate>? {
        if (!enabled) return null

        val baseVersion = BuildConfig.VERSION_CODE.toLong()

        return when (scenario) {
            Scenario.AppAndResources,
            Scenario.AppOnlyWithNotes,
            -> listOf(
                AppUpdate(
                    version = baseVersion + 2,
                    priority = UpdateManager.MODERATE,
                    versionName = "v1.2.0",
                    updateNotes = mapOf(
                        "en" to """
                            ## Highlights
                            - **Unified update banner** on the Home screen
                            - Faster startup with deferred update checks
                            - Rich **Markdown** release notes with images and links

                            > Tap **Update** below to get the latest improvements.

                            ![QuranApp Banner](https://raw.githubusercontent.com/AlfaazPlus/QuranApp/master/fastlane/metadata/android/en-US/images/featureGraphic.png)

                            More details on [GitHub Releases](https://github.com/AlfaazPlus/SunnahApp/releases).
                        """.trimIndent(),
                        "ur" to """
                            ## اہم تبدیلیاں
                            - ہوم اسکرین پر **متحد اپ ڈیٹ بینر**
                            - ایپ کی تیز رفتار شروعات
                            - ریلیز نوٹس اب ایپ کے اندر صاف انداز میں دستیاب

                            مزید تفصیلات [GitHub Releases](https://github.com/AlfaazPlus/SunnahApp/releases) پر دیکھیں۔
                        """.trimIndent(),
                        "ar" to """
                            ## أبرز المزايا
                            - **شريط تحديثات موحد** في الشاشة الرئيسية
                            - تشغيل أسرع للتطبيق
                            - عرض ملاحظات الإصدار بوضوح داخل التطبيق

                            لمزيد من التفاصيل: [GitHub Releases](https://github.com/AlfaazPlus/SunnahApp/releases).
                        """.trimIndent(),
                    ),
                ),
                AppUpdate(
                    version = baseVersion + 1,
                    priority = UpdateManager.MINOR,
                    versionName = "v1.1.1",
                    updateNotes = mapOf(
                        "en" to """
                            - Reduced memory allocations during reader scrolling
                            - Improved translation download reliability
                            - Reduced memory allocations during reader scrolling
                            - Improved translation download reliability
                            - Reduced memory allocations during reader scrolling
                            - Improved translation download reliability
                            - Reduced memory allocations during reader scrolling
                            - Improved translation download reliability
                            - Reduced memory allocations during reader scrolling
                            - Improved translation download reliability
                            - Reduced memory allocations during reader scrolling
                            - Improved translation download reliability
                        """.trimIndent(),
                    ),
                ),
            )

            Scenario.MajorWithNotes -> listOf(
                AppUpdate(
                    version = baseVersion + 1,
                    priority = UpdateManager.MAJOR,
                    versionName = "v2.0.0",
                    updateNotes = mapOf(
                        "en" to """
                            ## Major Update
                            - **New granular update engine** for translations and assets
                            - Improved offline search performance
                        """.trimIndent(),
                        "ar" to """
                            ## تحديث رئيسي
                            - **محرك تحديثات جديد** للترجمات والخطوط
                            - تحسين أداء البحث دون إنترنت
                        """.trimIndent(),
                    ),
                ),
            )

            Scenario.AppOnlyWithoutNotes -> listOf(
                AppUpdate(
                    version = baseVersion + 1,
                    priority = UpdateManager.MODERATE,
                    versionName = "v1.2.0",
                ),
            )

            Scenario.ResourcesOnly -> emptyList()

            Scenario.CriticalWithNotes -> listOf(
                AppUpdate(
                    version = baseVersion + 1,
                    priority = UpdateManager.CRITICAL,
                    versionName = "v2.0.0",
                    updateNotes = mapOf(
                        "en" to """
                            ## Why this update is required
                            - Fixes a **critical compatibility issue** with newer translation packs
                            - Please update from the Play Store to continue using SunnahApp

                            More details on [GitHub Releases](https://github.com/AlfaazPlus/SunnahApp/releases).
                        """.trimIndent(),
                        "ar" to """
                            ## سبب إلزامية هذا التحديث
                            - إصلاح **مشكلة توافق حرجة** مع حزم الترجمة الجديدة
                            - يرجى التحديث من متجر Google Play لمواصلة استخدام التطبيق

                            لمزيد من التفاصيل: [GitHub Releases](https://github.com/AlfaazPlus/SunnahApp/releases).
                        """.trimIndent(),
                    ),
                ),
            )
        }
    }

    fun mockResourceCounts(): ResourceCounts? {
        if (!enabled) return null

        return when (scenario) {
            Scenario.AppAndResources,
            Scenario.ResourcesOnly,
            -> ResourceCounts(translations = 2)

            Scenario.AppOnlyWithNotes,
            Scenario.AppOnlyWithoutNotes,
            Scenario.MajorWithNotes,
            Scenario.CriticalWithNotes,
            -> ResourceCounts()
        }
    }
}
