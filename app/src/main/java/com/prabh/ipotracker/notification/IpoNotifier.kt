package com.prabh.ipotracker.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.prabh.ipotracker.MainActivity
import com.prabh.ipotracker.R
import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.core.util.Formatters
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.TimelineStage

/** Posts IPO reminders. */
class IpoNotifier(private val context: Context) {

    companion object {
        const val CHANNEL_LIFECYCLE = "ipo_lifecycle"
        const val CHANNEL_WATCHLIST = "ipo_watchlist"
    }

    private val manager = NotificationManagerCompat.from(context)

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val lifecycle = NotificationChannel(
            CHANNEL_LIFECYCLE,
            context.getString(R.string.channel_ipo_lifecycle_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.channel_ipo_lifecycle_desc)
        }

        val watchlist = NotificationChannel(
            CHANNEL_WATCHLIST,
            context.getString(R.string.channel_watchlist_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.channel_watchlist_desc)
        }

        manager.createNotificationChannel(lifecycle)
        manager.createNotificationChannel(watchlist)
    }

    /** POST_NOTIFICATIONS is runtime-granted from Android 13; below that it is implicit. */
    fun canPostNotifications(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            manager.areNotificationsEnabled()
        }

    fun notifyMilestone(ipo: Ipo, stage: TimelineStage) {
        if (!canPostNotifications()) return

        val (title, body) = copyFor(ipo, stage)

        val notification = NotificationCompat.Builder(context, CHANNEL_LIFECYCLE)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(title)
            .setContentText(body)
            // The body carries dates and price bands that get truncated on one line.
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(deepLinkIntent(ipo.symbol))
            .build()

        runCatching { manager.notify(notificationId(ipo.symbol, stage), notification) }
    }

    fun notifySubscriptionMilestone(ipo: Ipo, times: Double) {
        if (!canPostNotifications()) return

        val notification = NotificationCompat.Builder(context, CHANNEL_WATCHLIST)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle("${ipo.companyName} is ${Formatters.times(times)} subscribed")
            .setContentText("Bidding closes ${DateUtils.format(ipo.closeDate)}.")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(deepLinkIntent(ipo.symbol))
            .build()

        runCatching {
            manager.notify(notificationId(ipo.symbol, TimelineStage.CLOSE) + 1, notification)
        }
    }

    private fun copyFor(ipo: Ipo, stage: TimelineStage): Pair<String, String> = when (stage) {
        TimelineStage.OPEN -> "${ipo.companyName} IPO is open" to buildString {
            append("Bidding is live")
            ipo.closeDate?.let { append(" until ${DateUtils.format(it)}") }
            append(". Price band ")
            append(Formatters.priceBand(ipo.priceBand.min, ipo.priceBand.max))
            ipo.lotSize?.let { append(", lot of $it shares") }
            append(".")
        }

        TimelineStage.CLOSE -> "${ipo.companyName} closes today" to buildString {
            append("Last day to apply. ")
            ipo.overallSubscription?.let {
                append("Currently subscribed ${Formatters.times(it)}. ")
            }
            append("UPI mandates must be approved by 5:00 PM.")
        }

        TimelineStage.ALLOTMENT ->
            "${ipo.companyName} allotment expected" to buildString {
                append("The basis of allotment is expected today")
                ipo.registrarName?.let { append(" — check with $it") }
                append(".")
            }

        TimelineStage.LISTING -> "${ipo.companyName} lists today" to buildString {
            append("Shares are expected to debut today")
            ipo.exchange?.let { append(" on $it") }
            append(".")
        }

        TimelineStage.REFUND -> "${ipo.companyName} refunds initiated" to
            "Unblocked funds should return to your account today."

        TimelineStage.DEMAT_CREDIT -> "${ipo.companyName} shares credited" to
            "Allotted shares are expected in your demat account today."
    }

    /** Opens the app straight to the issue. */
    private fun deepLinkIntent(symbol: String): PendingIntent {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse(AppConfig.DeepLink.forSymbol(symbol)),
            context,
            MainActivity::class.java,
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        return PendingIntent.getActivity(
            context,
            symbol.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Stable per symbol+stage, so re-posting updates rather than duplicates. */
    private fun notificationId(symbol: String, stage: TimelineStage): Int =
        (symbol.hashCode() * 31 + stage.ordinal) and 0x7FFFFFFF
}
