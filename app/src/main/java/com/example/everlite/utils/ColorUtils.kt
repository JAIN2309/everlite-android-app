package com.example.everlite.utils

import android.graphics.Color

object ColorUtils {
    /**
     * Check if the color is dark (suitable for white text)
     */
    fun isColorDark(color: Int): Boolean {
        val darkness = 1 - (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255
        return darkness >= 0.5
    }
    
    /**
     * Generate a color from a string (useful for generating consistent colors for tags/categories)
     */
    fun getColorFromString(str: String): Int {
        var hash = 0
        for (i in str.indices) {
            hash = str[i].code + ((hash shl 5) - hash)
        }
        
        // Generate pastel colors by keeping the hue but reducing saturation and increasing lightness
        val h = (hash % 360).toFloat()
        return Color.HSVToColor(floatArrayOf(h, 0.3f, 0.95f))
    }
    
    /**
     * Adjust the alpha of a color
     */
    fun adjustAlpha(color: Int, alpha: Int): Int {
        return Color.argb(
            alpha,
            Color.red(color),
            Color.green(color),
            Color.blue(color)
        )
    }
}
