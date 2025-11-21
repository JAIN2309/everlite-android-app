package com.example.everlite.utils

import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

object TimeUtils {
    
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateTimeFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
    
    /**
     * Formats timestamp to smart display format:
     * - Today: "14:32"
     * - Yesterday: "Yesterday 14:32"
     * - More than 2 days: "12/10/2025 14:30"
     */
    fun formatSmartTime(timestamp: Long): String {
        val now = System.currentTimeMillis()
        val diff = now - timestamp
        
        val calendar = Calendar.getInstance()
        val today = calendar.get(Calendar.DAY_OF_YEAR)
        val todayYear = calendar.get(Calendar.YEAR)
        
        calendar.timeInMillis = timestamp
        val itemDay = calendar.get(Calendar.DAY_OF_YEAR)
        val itemYear = calendar.get(Calendar.YEAR)
        
        return when {
            // Same day and year
            itemDay == today && itemYear == todayYear -> {
                timeFormat.format(Date(timestamp))
            }
            // Yesterday
            itemDay == today - 1 && itemYear == todayYear -> {
                "Yesterday ${timeFormat.format(Date(timestamp))}"
            }
            // More than 2 days ago
            else -> {
                dateTimeFormat.format(Date(timestamp))
            }
        }
    }
    
    /**
     * Formats timestamp for relative display (e.g., "Updated 2h ago", "Created yesterday")
     */
    fun formatRelativeTime(timestamp: Long, isCreated: Boolean = false): String {
        val now = System.currentTimeMillis()
        val diff = now - timestamp
        
        val prefix = if (isCreated) "Created" else "Updated"
        
        val calendar = Calendar.getInstance()
        val today = calendar.get(Calendar.DAY_OF_YEAR)
        val todayYear = calendar.get(Calendar.YEAR)
        
        calendar.timeInMillis = timestamp
        val itemDay = calendar.get(Calendar.DAY_OF_YEAR)
        val itemYear = calendar.get(Calendar.YEAR)
        
        return when {
            // Less than 1 minute
            diff < TimeUnit.MINUTES.toMillis(1) -> "$prefix just now"
            
            // Less than 1 hour
            diff < TimeUnit.HOURS.toMillis(1) -> {
                val minutes = TimeUnit.MILLISECONDS.toMinutes(diff)
                "$prefix ${minutes}m ago"
            }
            
            // Same day
            itemDay == today && itemYear == todayYear -> {
                val hours = TimeUnit.MILLISECONDS.toHours(diff)
                "$prefix ${hours}h ago"
            }
            
            // Yesterday
            itemDay == today - 1 && itemYear == todayYear -> {
                "$prefix yesterday"
            }
            
            // More than 2 days ago
            else -> {
                val days = TimeUnit.MILLISECONDS.toDays(diff)
                when {
                    days < 7 -> "$prefix ${days}d ago"
                    days < 30 -> "$prefix ${days / 7}w ago"
                    days < 365 -> "$prefix ${days / 30}mo ago"
                    else -> "$prefix ${days / 365}y ago"
                }
            }
        }
    }
}
