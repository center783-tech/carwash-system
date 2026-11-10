package com.carwash.staff_app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.File

class MainActivity : FlutterActivity() {
    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        // App 內更新：取得目前版本號、APK 下載資料夾、開啟系統安裝畫面
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "carwash/app_update")
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "versionCode" -> result.success(currentVersionCode())
                    "downloadDir" -> result.success(updateDir().absolutePath)
                    "install" -> result.success(install(call.argument<String>("path")!!))
                    else -> result.notImplemented()
                }
            }
    }

    private fun currentVersionCode(): Int {
        val info = packageManager.getPackageInfo(packageName, 0)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            info.versionCode
        }
    }

    // 與 res/xml/update_paths.xml 的 cache-path 對應
    private fun updateDir(): File = File(cacheDir, "updates").apply {
        mkdirs()
        // 只留最新一個，舊的 APK 刪掉
        listFiles()?.forEach { it.delete() }
    }

    private fun install(path: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !packageManager.canRequestPackageInstalls()
        ) {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:$packageName"),
                )
            )
            return "needPermission"
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.update_provider", File(path))
        startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return "started"
    }
}
