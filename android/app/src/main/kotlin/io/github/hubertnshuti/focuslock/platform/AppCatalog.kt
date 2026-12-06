package io.github.hubertnshuti.focuslock.platform

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import java.io.ByteArrayOutputStream

/** Lists apps that have a launcher icon, which is everything a person can open and get distracted by. */
class AppCatalog(private val context: Context, private val guard: ProtectedPackages, private val policy: AndroidPolicyGateway) {

    fun list(): List<Map<String, Any?>> {
        val pm = context.packageManager
        val protectedReasons = guard.reasons()
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .map { info ->
                mapOf(
                    "package" to info.packageName,
                    "label" to info.loadLabel(pm).toString(),
                    "icon" to runCatching { toPng(info.loadIcon(pm)) }.getOrNull(),
                    "system" to (info.flags and ApplicationInfo.FLAG_SYSTEM != 0),
                    "protectedReason" to protectedReasons[info.packageName],
                    "suspended" to policy.isSuspended(info.packageName),
                )
            }
            .sortedBy { (it["label"] as String).lowercase() }
    }

    private fun toPng(drawable: Drawable, size: Int = 96): ByteArray {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            bitmap.recycle()
            out.toByteArray()
        }
    }
}
