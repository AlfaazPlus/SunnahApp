package com.alfaazplus.sunnah.ui.helpers

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.net.toUri
import com.alfaazplus.sunnah.BuildConfig
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.api.ApiConfig
import com.alfaazplus.sunnah.ui.models.QuranReference
import com.alfaazplus.sunnah.ui.utils.browseLink

object NavigationHelper {
    const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.alfaazplus.sunnah"
    private const val PLAY_STORE_PACKAGE = "com.android.vending"

    @Volatile
    private var cachedUpdateTarget: AppUpdateTarget? = null

    /**
     * Open Quran reference in the QuranApp if installed, otherwise throw/prompt the user to install it.
     */
    fun openQuranReference(context: Context, reference: QuranReference) {
        try {
            val intent = Intent(QuranAppContract.ACTION_SHOW_POPUP).apply {
                putExtra(QuranAppContract.EXTRA_CHAPTER_NUMBER, reference.chapterNo)
                putExtra(
                    QuranAppContract.EXTRA_VERSES, when (reference) {
                        is QuranReference.Single -> "${reference.verseNo}"
                        is QuranReference.Range -> "${reference.fromVerseNo}-${reference.toVerseNo}"
                        is QuranReference.Discrete -> reference.verses
                            .sorted()
                            .joinToString(",")
                    }
                )
            }

            context.startActivity(intent)
        } catch (_: Exception) {
            val intent = Intent(QuranAppContract.ACTION_OPEN_READER).apply {
                putExtra(QuranAppContract.EXTRA_CHAPTER_NUMBER, reference.chapterNo)
                when (reference) {
                    is QuranReference.Single -> {
                        putExtra(QuranAppContract.EXTRA_VERSE_NO, reference.verseNo)
                    }

                    is QuranReference.Range -> {
                        putExtra(
                            QuranAppContract.EXTRA_VERSES,
                            intArrayOf(reference.fromVerseNo, reference.toVerseNo),
                        )
                    }

                    is QuranReference.Discrete -> {
                        putExtra(
                            QuranAppContract.EXTRA_VERSES,
                            reference.verses
                                .sorted()
                                .toIntArray(),
                        )
                    }
                }
            }

            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun openGithubRepo(context: Context) {
        browseLink(context, ApiConfig.GITHUB_REPOSITORY_URL)
    }

    fun openGithubIssuesHadithReport(context: Context) {
        browseLink(context, ApiConfig.GITHUB_ISSUES_HADITH_REPORT_URL)
    }

    fun openPlayStoreListing(context: Context) {
        browseLink(context, PLAY_STORE_URL)
    }

    fun openAppUpdateListing(context: Context) {
        val target = resolveAppUpdateTarget(context)

        if (target.play) {
            openPlayStoreListing(context)
            return
        }

        val storePackage = target.storePackage
        if (storePackage != null && openStoreListing(context, storePackage)) return

        browseLink(context, ApiConfig.GITHUB_RELEASES_LATEST_URL)
    }

    fun openQuranAppPlayStoreListing(context: Context) {
        browseLink(context, "https://play.google.com/store/apps/details?id=com.quranapp.android")
    }

    fun openQuranAppGitHub(context: Context) {
        browseLink(context, "https://github.com/AlfaazPlus/QuranApp")
    }

    fun openAboutUs(context: Context) {
        browseLink(context, "https://sunnah.alfaazplus.com/about")
    }

    fun openPrivacyPolicy(context: Context) {
        browseLink(context, "https://sunnah.alfaazplus.com/privacy")
    }

    fun openDonationPage(context: Context) {
        browseLink(context, "https://donate.alfaazplus.com?ref=sunnahapp")
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = android.net.Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Logger.saveError(e, "openAppSettings")
        }
    }

    fun shareApp(context: Context) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                context.getString(R.string.share_app_msg, PLAY_STORE_URL),
            )
        }

        context.startActivity(
            Intent.createChooser(intent, context.getString(R.string.share_via))
        )
    }

    private fun resolveAppUpdateTarget(context: Context): AppUpdateTarget {
        cachedUpdateTarget?.let { return it }

        val target = if (BuildConfig.IS_PLAY_BUILD) {
            AppUpdateTarget(play = true)
        } else {
            resolveNonPlayUpdateTarget(context)
        }

        cachedUpdateTarget = target
        return target
    }

    private fun resolveNonPlayUpdateTarget(context: Context): AppUpdateTarget {
        val appPackage = context.packageName
        val names = arrayOfNulls<String>(3)
        var count = 0

        try {
            val pm = context.packageManager

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val info = pm.getInstallSourceInfo(appPackage)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    names[count++] = info.updateOwnerPackageName
                }

                names[count++] = info.installingPackageName
                names[count++] = info.initiatingPackageName
            } else {
                @Suppress("DEPRECATION")
                names[count++] = pm.getInstallerPackageName(appPackage)
            }
        } catch (_: Exception) {
            return AppUpdateTarget()
        }

        var fromPlay = false
        var storePackage: String? = null

        for (i in 0 until count) {
            val raw = names[i] ?: continue
            val name = normalizeStorePackage(raw)

            if (name == PLAY_STORE_PACKAGE) {
                fromPlay = true
                break
            }

            if (storePackage == null && isStoreCandidate(name, appPackage)) {
                storePackage = name
            }
        }

        return if (fromPlay) {
            AppUpdateTarget(play = true)
        } else {
            AppUpdateTarget(storePackage = storePackage)
        }
    }

    private fun normalizeStorePackage(packageName: String): String {
        return when (packageName) {
            "org.fdroid.fdroid.privileged" -> "org.fdroid.fdroid"
            "com.aurora.services" -> "com.aurora.store"
            else -> packageName
        }
    }

    private fun isStoreCandidate(packageName: String, appPackage: String): Boolean {
        if (packageName.isBlank() || packageName == appPackage) return false
        if (packageName == "com.android.shell") return false

        return !packageName.endsWith(".packageinstaller")
    }

    private fun openStoreListing(context: Context, storePackage: String): Boolean {
        val intent = Intent(
            Intent.ACTION_VIEW,
            "market://details?id=${context.packageName}".toUri(),
        ).setPackage(storePackage)

        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}

private class AppUpdateTarget(
    val play: Boolean = false,
    val storePackage: String? = null,
)

object QuranAppContract {
    const val PACKAGE_NAME = "com.quranapp.android"
    const val POPUP_ACTIVITY = "com.quranapp.android.activities.popup.PopupQuranActivity"

    const val ACTION_SHOW_POPUP = "com.quranapp.android.action.SHOW_POPUP"
    const val ACTION_OPEN_READER = "com.quranapp.android.action.OPEN_READER"
    const val EXTRA_CHAPTER_NUMBER = "chapterNo"
    const val EXTRA_VERSE_NO = "verseNo"
    const val EXTRA_VERSES = "verses"
    const val EXTRA_TRANSLATION_SLUGS = "translationSlugs"
}
