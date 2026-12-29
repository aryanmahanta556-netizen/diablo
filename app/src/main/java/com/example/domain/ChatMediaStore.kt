package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Manages chat-attached photo files under app-private internal storage and
 * parses unambiguous local photo edit commands so basic edits run instantly
 * offline via [ImageEditorEngine], while creative/semantic edits route to Gemini.
 */
object ChatMediaStore {

    private const val DIR_NAME = "chat_images"

    private fun imageDir(context: Context): File {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun saveBitmap(context: Context, bitmap: Bitmap, prefix: String = "img"): String {
        val file = File(imageDir(context), "${prefix}_${UUID.randomUUID()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        return file.absolutePath
    }

    fun loadBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    fun saveToGalleryFromPath(context: Context, path: String): String {
        val bitmap = loadBitmap(path)
            ?: throw IllegalStateException("Edited photo file could not be loaded.")
        return ImageEditorEngine.saveToGallery(context, bitmap)
    }

    /**
     * Distinguishes photo *questions / analysis* ("what is this?", "read this", "explain")
     * from photo *edit* commands. Matches user rule: an attached photo plus any message
     * is treated as an edit, EXCEPT when the user asks a question or asks to analyze it.
     */
    fun isPhotoEditRequest(rawInstruction: String): Boolean {
        val text = rawInstruction.trim()
        if (text.isEmpty()) return false
        val lower = text.lowercase()

        // Unambiguous local edits always count as edit requests.
        if (tryParseLocalEdit(text) != null) return true

        // Clear question / analysis cues without strong edit commands -> analyze instead of edit.
        val questionStarts = listOf(
            "what ", "what's", "whats ", "who ", "where ", "when ", "why ", "how ",
            "which ", "is this", "is there", "are these", "are there", "can you tell",
            "can you read", "can you explain", "can you describe", "describe", "explain",
            "identify", "analyze", "analyse", "read ", "transcribe", "translate",
            "summarize", "summarise", "solve", "check ", "count ", "tell me", "list ",
            "ocr", "caption this", "meaning of", "what does", "does this", "do you see"
        )
        val explicitEditPhrases = listOf(
            "edit ", "edit this", "remove ", "erase ", "delete ", "replace ", "change the",
            "swap ", "crop ", "rotate ", "flip ", "resize ", "blur ", "sharpen ", "upscale",
            "restore ", "colorize", "recolor", "retouch", "enhance ", "brighten ", "darken ",
            "apply ", "filter", "put a ", "put the ", "add a ", "add an ", "add text",
            "add watermark", "turn this into", "turn into", "make it ", "make this ",
            "make the ", "transform ", "convert to ", "draw ", "paint ", "cartoonize",
            "background to", "change background", "replace background", "remove background",
            "fix the lighting", "remove object", "remove people", "remove text"
        )

        val hasEditCue = explicitEditPhrases.any { lower.contains(it) }
        val looksLikeQuestion = text.endsWith("?") || questionStarts.any { lower.startsWith(it) || lower.contains(" $it") }

        // "Can you remove the background?" -> explicit edit verb overrides trailing '?'
        if (hasEditCue) {
            val isPureQuestionAboutEdit = lower.startsWith("why ") ||
                lower.startsWith("how do i ") ||
                lower.startsWith("how can i ") ||
                lower.startsWith("should i ")
            return !isPureQuestionAboutEdit
        }
        if (looksLikeQuestion) return false
        return true
    }

    /**
     * Returns an [ImageEditState] ONLY when the user's instruction maps cleanly
     * to DIABLO's offline [ImageEditorEngine] operations. Any generative/semantic
     * or mixed request returns null so it routes to Gemini (`gemini-nano-banana-2.1`).
     */
    fun tryParseLocalEdit(rawInstruction: String): ImageEditState? {
        val text = rawInstruction.trim()
        if (text.isEmpty()) return null
        val lower = text.lowercase()

        // If the prompt contains clear generative / semantic edit verbs, always use Gemini AI.
        val aiKeywords = listOf(
            "remove", "erase", "delete", "replace", "add a ", "add an ", "put ", "background",
            "sky", "sunset", "sunrise", "night", "clothes", "shirt", "dress", "jacket", "hair",
            "face", "smile", "eyes", "person", "people", "cartoon", "anime", "sketch", "painting",
            "watercolor", "3d", "blur", "bokeh", "sharpen", "upscale", "restore", "colorize",
            "make it look", "turn into", "change the", "style of", "cyberpunk", "cinematic",
            "glow", "neon", "object", "water", "snow", "rain", "fire", "clouds", "beach", "studio"
        )
        if (aiKeywords.any { lower.contains(it) }) return null

        var rotation = 0
        var crop = CropMode.FULL
        var brightness = 0f
        var contrast = 1f
        var filter = ImageFilter.ORIGINAL
        var overlayText = ""
        var textAtBottom = true
        var textIsCyan = true
        var matchedAny = false

        // Rotation
        when {
            Regex("\\b(rotate|turn)\\b.*\\b(180|upside down)\\b").containsMatchIn(lower) ||
                lower == "flip upside down" -> {
                rotation = 180; matchedAny = true
            }
            Regex("\\b(rotate|turn)\\b.*\\b(left|270|counter[- ]?clockwise|ccw)\\b").containsMatchIn(lower) -> {
                rotation = 270; matchedAny = true
            }
            Regex("\\b(rotate|turn)\\b.*\\b(right|90|clockwise|cw)\\b").containsMatchIn(lower) ||
                lower == "rotate" -> {
                rotation = 90; matchedAny = true
            }
        }

        // Crop ratios
        when {
            Regex("\\b(1:1|square)\\b").containsMatchIn(lower) && (lower.contains("crop") || lower.contains("make") || lower == "square" || lower == "1:1") -> {
                crop = CropMode.SQUARE; matchedAny = true
            }
            Regex("\\b(4:5|portrait)\\b").containsMatchIn(lower) && (lower.contains("crop") || lower.contains("make") || lower == "4:5" || lower == "portrait") -> {
                crop = CropMode.PORTRAIT; matchedAny = true
            }
            Regex("\\b(16:9|wide|widescreen|landscape)\\b").containsMatchIn(lower) && (lower.contains("crop") || lower.contains("make") || lower == "16:9" || lower == "wide") -> {
                crop = CropMode.WIDE; matchedAny = true
            }
        }

        // Filters
        when {
            Regex("\\b(black\\s*&?\\s*white|black and white|b&w|bw|grayscale|greyscale|monochrome|noir)\\b").containsMatchIn(lower) -> {
                filter = ImageFilter.NOIR; matchedAny = true
            }
            Regex("\\b(cyber|cool blue|blue tint|cyan filter)\\b").containsMatchIn(lower) -> {
                filter = ImageFilter.CYBER; matchedAny = true
            }
            Regex("\\b(warm|warmer|golden|warm filter)\\b").containsMatchIn(lower) -> {
                filter = ImageFilter.WARM; matchedAny = true
            }
            Regex("\\b(vivid|vibrant|saturate|saturated|pop)\\b").containsMatchIn(lower) -> {
                filter = ImageFilter.VIVID; matchedAny = true
            }
            Regex("\\b(crimson|red tint|red filter)\\b").containsMatchIn(lower) -> {
                filter = ImageFilter.CRIMSON; matchedAny = true
            }
        }

        // Brightness
        when {
            Regex("\\b(much brighter|very bright|increase brightness a lot)\\b").containsMatchIn(lower) -> {
                brightness = 55f; matchedAny = true
            }
            Regex("\\b(brighter|brighten|lighter|lighten|increase brightness|more bright)\\b").containsMatchIn(lower) -> {
                brightness = 30f; matchedAny = true
            }
            Regex("\\b(much darker|very dark|decrease brightness a lot)\\b").containsMatchIn(lower) -> {
                brightness = -55f; matchedAny = true
            }
            Regex("\\b(darker|darken|dimmer|decrease brightness|less bright|lower brightness)\\b").containsMatchIn(lower) -> {
                brightness = -30f; matchedAny = true
            }
        }

        // Contrast
        when {
            Regex("\\b(higher contrast|more contrast|high contrast|increase contrast|boost contrast)\\b").containsMatchIn(lower) -> {
                contrast = 1.35f; matchedAny = true
            }
            Regex("\\b(lower contrast|less contrast|low contrast|decrease contrast|softer contrast)\\b").containsMatchIn(lower) -> {
                contrast = 0.78f; matchedAny = true
            }
        }

        // Text / caption overlay (quoted or after "caption:" / "add text:")
        val quotedMatch = Regex("""(?:add\s+(?:text|caption|watermark)|caption|text|label|write)\s*:?\s*["']([^"']{1,48})["']""", RegexOption.IGNORE_CASE)
            .find(text)
            ?: Regex("""(?:caption|text)\s*:\s*(.{1,48})$""", RegexOption.IGNORE_CASE).find(text)
        if (quotedMatch != null) {
            overlayText = quotedMatch.groupValues[1].trim()
            if (lower.contains("at top") || lower.contains("on top")) textAtBottom = false
            if (lower.contains("white text") || lower.contains("in white")) textIsCyan = false
            matchedAny = true
        }

        if (!matchedAny) return null
        return ImageEditState(
            rotationDegrees = rotation,
            cropMode = crop,
            brightness = brightness,
            contrast = contrast,
            filter = filter,
            overlayText = overlayText,
            textAtBottom = textAtBottom,
            textIsCyan = textIsCyan
        )
    }
}
