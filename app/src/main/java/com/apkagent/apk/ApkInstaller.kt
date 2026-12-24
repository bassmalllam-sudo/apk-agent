package com.apkagent.apk

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Installs the built APK using Android's PackageInstaller session API. */
object ApkInstaller {
    private const val ACTION = "com.apkagent.INSTALL_STATUS"

    fun install(context: Context, apk: File): Result<String> {
        val latch = CountDownLatch(1)
        val outcome = AtomicReference<Result<String>>(Result.failure(Exception("لم يكتمل التثبيت")))
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                outcome.set(
                    if (status == PackageInstaller.STATUS_SUCCESS) Result.success("تم التثبيت بنجاح")
                    else Result.failure(Exception("فشل التثبيت: $message (status=$status)"))
                )
                latch.countDown()
            }
        }
        val filter = IntentFilter(ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        return try {
            val pm = context.packageManager
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName("com.apkagent.mod")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val sessionId = pm.packageInstaller.createSession(params)
            val callbackIntent = Intent(ACTION).setPackage(context.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val pendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, flags)
            pm.packageInstaller.openSession(sessionId).use { session ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
                    session.fsync(out)
                }
                session.commit(pendingIntent.intentSender)
            }
            if (!latch.await(30, TimeUnit.SECONDS)) {
                Result.failure(Exception("انتهت مهلة التثبيت"))
            } else outcome.get()
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
}
