package io.github.numanpaf885.zeroframe.core.permissions

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat

/** How much of the user's media the app can currently read. */
enum class MediaAccess { Full, Partial, None }

/**
 * The storage permission matrix from the spec, in one place:
 * - API 24–28: READ/WRITE_EXTERNAL_STORAGE, direct file access.
 * - API 29: same, plus requestLegacyExternalStorage (manifest).
 * - API 30–32: READ_EXTERNAL_STORAGE; optional MANAGE_EXTERNAL_STORAGE ("All files access").
 * - API 33: READ_MEDIA_IMAGES + READ_MEDIA_VIDEO.
 * - API 34+: additionally READ_MEDIA_VISUAL_USER_SELECTED (partial access).
 */
object StorageAccess {

    /** Runtime permissions to request for reading (and, up to API 29, writing) media. */
    fun mediaPermissions(sdk: Int = Build.VERSION.SDK_INT): Array<String> = when {
        sdk >= 34 -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        sdk >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        sdk >= 30 -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    fun mediaAccess(context: Context): MediaAccess {
        val sdk = Build.VERSION.SDK_INT
        return when {
            sdk >= 33 && (granted(context, Manifest.permission.READ_MEDIA_IMAGES) ||
                granted(context, Manifest.permission.READ_MEDIA_VIDEO)) -> MediaAccess.Full
            sdk >= 34 && granted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> MediaAccess.Partial
            sdk < 33 && granted(context, Manifest.permission.READ_EXTERNAL_STORAGE) -> MediaAccess.Full
            else -> MediaAccess.None
        }
    }

    /**
     * True when the app can open other apps' files by path: "All files access" on API 30+,
     * WRITE_EXTERNAL_STORAGE (legacy storage) on API 24–29.
     */
    fun hasFileAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            granted(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }

    /** "All files access" exists as a separate grant only on API 30+. */
    val allFilesAccessApplies: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    /**
     * Opens the per-app "All files access" screen, falling back to the general list when a
     * device doesn't have the per-app one, and finally to the app's details page.
     */
    fun openAllFilesAccessSettings(context: Context) {
        val pkg = Uri.parse("package:${context.packageName}")
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkg))
                add(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
            add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))
        }
        startFirst(context, candidates)
    }

    fun openAppSettings(context: Context) = startFirst(
        context,
        listOf(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))),
    )

    private fun startFirst(context: Context, intents: List<Intent>) {
        for (intent in intents) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: ActivityNotFoundException) {
                // Try the next, more general screen.
            } catch (e: SecurityException) {
            }
        }
    }

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
