package com.zengzhihui.findit.ui

import java.util.Calendar

/** 列表里那种「今天 15:26 / 昨天 / 3 天前 / 11月18日」的相对时间。 */
fun formatTime(ts: Long, now: Long = System.currentTimeMillis()): String {
    val c = Calendar.getInstance().apply { timeInMillis = ts }
    val n = Calendar.getInstance().apply { timeInMillis = now }
    val hm = String.format("%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))

    val startOfDay = { cal: Calendar ->
        Calendar.getInstance().apply {
            timeInMillis = cal.timeInMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val days = ((startOfDay(n) - startOfDay(c)) / 86_400_000L).toInt()

    return when {
        days == 0 -> "今天 $hm"
        days == 1 -> "昨天 $hm"
        days in 2..6 -> "$days 天前"
        c.get(Calendar.YEAR) == n.get(Calendar.YEAR) ->
            "${c.get(Calendar.MONTH) + 1}月${c.get(Calendar.DAY_OF_MONTH)}日"
        else ->
            "${c.get(Calendar.YEAR)}年${c.get(Calendar.MONTH) + 1}月${c.get(Calendar.DAY_OF_MONTH)}日"
    }
}

/** 编辑弹层里显示的完整日期时间。 */
fun formatDateTime(ts: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = ts }
    return String.format(
        "%d年%d月%d日 %02d:%02d",
        c.get(Calendar.YEAR),
        c.get(Calendar.MONTH) + 1,
        c.get(Calendar.DAY_OF_MONTH),
        c.get(Calendar.HOUR_OF_DAY),
        c.get(Calendar.MINUTE)
    )
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / 1024.0 / 1024.0)
    bytes >= 1024L -> "${bytes / 1024} KB"
    else -> "$bytes B"
}
