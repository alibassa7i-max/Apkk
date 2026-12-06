// MangaVoice Reader modification, independent of Mihon.
package eu.kanade.tachiyomi.ui.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.viewer.pager.R2LPagerViewer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class MangaVoiceController(private val activity: ReaderActivity) {
    val playing = mutableStateOf(false)
    val status = mutableStateOf("")
    val preview = mutableStateOf("")
    val english = mutableStateOf(false)
    val rate = mutableStateOf(1f)
    val varied = mutableStateOf(true)
    val rtl = mutableStateOf(true)
    private var recognizer: TextRecognizer? = null
    private var ready = false
    private var engine: TextToSpeech? = null
    private var page: ReaderPage? = null
    private var job: Job? = null
    private var id = 0
    private var closed = false
    private var waitingId: String? = null
    private var callback: ((Boolean) -> Unit)? = null

    init {
        engine = TextToSpeech(activity.applicationContext) { result ->
            activity.runOnUiThread { if (!closed) ready = result == TextToSpeech.SUCCESS }
        }
        engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finish(utteranceId, true)
            @Deprecated("Deprecated in Android") override fun onError(utteranceId: String?) = finish(utteranceId, false)
            override fun onStop(utteranceId: String?, interrupted: Boolean) = finish(utteranceId, false)
            private fun finish(utteranceId: String?, ok: Boolean) {
                activity.runOnUiThread {
                    if (utteranceId == waitingId) {
                        val next = callback
                        waitingId = null
                        callback = null
                        next?.invoke(ok)
                    }
                }
            }
        })
    }

    fun toggle() {
        if (playing.value) { stop(); return }
        if (!ready) { status.value = "Voix Android non disponible"; return }
        val selected = page ?: run { status.value = "Ouvre une page"; return }
        if (voices().isEmpty()) { status.value = "Installe une voix hors ligne dans Android"; return }
        try {
            if (recognizer == null) recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        } catch (e: Exception) {
            android.util.Log.e("MangaVoice", "OCR initialization failed", e)
            stop("OCR indisponible : lecture manuelle possible")
            return
        } catch (e: LinkageError) {
            android.util.Log.e("MangaVoice", "OCR linkage failed", e)
            stop("OCR incompatible : lecture manuelle possible")
            return
        }
        rtl.value = activity.viewModel.state.value.viewer is R2LPagerViewer
        playing.value = true
        read(selected)
    }

    fun selected(newPage: ReaderPage) {
        if (page === newPage) return
        page = newPage
        if (playing.value) read(newPage)
    }

    fun stop(message: String = "") {
        playing.value = false
        status.value = message
        id++
        callback = null
        waitingId = null
        job?.cancel()
        job = null
        engine?.stop()
    }

    fun close() {
        closed = true
        stop()
        engine?.shutdown()
        engine = null
        runCatching { recognizer?.close() }
        recognizer = null
    }

    private fun voices(): List<Voice> {
        val lang = if (english.value) Locale.US else Locale.FRANCE
        return engine?.voices.orEmpty().filter {
            !it.isNetworkConnectionRequired && it.locale.language == lang.language &&
                !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }.sortedWith(compareByDescending<Voice> { it.locale == lang }.thenByDescending { it.quality }.thenBy { it.name })
    }

    private suspend fun bitmap(p: ReaderPage): Bitmap = withContext(Dispatchers.IO) {
        val open = p.stream ?: error("Image non disponible")
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, opts) }
        require(opts.outWidth > 0 && opts.outHeight > 0) { "Format d'image non pris en charge" }
        var sample = 1
        while (opts.outWidth.toLong() / sample * (opts.outHeight / sample) > 8_000_000L) sample *= 2
        val decode = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        open().use { BitmapFactory.decodeStream(it, null, decode) } ?: error("Impossible de décoder la page")
    }

    private data class Line(val text: String, val x: Int, val y: Int)

    // Manga lettering often uses all caps, which some Android engines spell as initials.
    // Reconstruct words from OCR element geometry when every element is a separate glyph.
    private fun lineText(line: com.google.mlkit.vision.text.Text.Line): String {
        val parts = line.elements.sortedBy { it.boundingBox?.left ?: 0 }
        val letters = parts.count { it.text.matches(Regex("\\p{L}")) }
        if (parts.size < 3 || letters.toFloat() / parts.size < 0.65f || parts.any { it.boundingBox == null }) {
            return line.text
        }
        val widths = parts.filter { it.text.matches(Regex("\\p{L}")) }
            .map { it.boundingBox!!.width().coerceAtLeast(1) }.sorted()
        if (widths.isEmpty()) return line.text
        val typical = widths[widths.size / 2]
        val out = StringBuilder(parts.first().text)
        for (i in 1 until parts.size) {
            val a = parts[i - 1]
            val b = parts[i]
            val gap = b.boundingBox!!.left - a.boundingBox!!.right
            val adjacentLetters = a.text.matches(Regex("\\p{L}+")) && b.text.matches(Regex("\\p{L}+"))
            val punctuation = b.text.matches(Regex("[,.!?;:…]"))
            val apostrophe = a.text.endsWith("'") || a.text.endsWith("’") || b.text.startsWith("'") || b.text.startsWith("’")
            if (!punctuation && !apostrophe && (!adjacentLetters || gap > typical * 0.48f)) out.append(' ')
            out.append(b.text)
        }
        return out.toString()
    }

    private fun speechText(raw: String): String {
        val locale = if (english.value) Locale.US else Locale.FRANCE
        var s = java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFKC)
            .replace(Regex("[\\u200B-\\u200D\\uFEFF\\u00AD]"), "")
            .replace(Regex("(?<=\\p{L})-\\s*\\n\\s*(?=\\p{L})"), "")
            .replace(Regex("\\s+"), " ").trim()
        // Only join long runs of standalone letters; avoid isolated normal words.
        s = Regex("(?<!\\p{L})(?:\\p{L}\\s+){3,}\\p{L}(?!\\p{L})").replace(s) { m ->
            m.value.replace(Regex("\\s+"), "")
        }
        s = s.replace(Regex("\\s+([,.!?;:…])"), "$1")
            .replace(Regex("\\s*(['’])\\s*"), "$1")
        val letters = s.filter { it.isLetter() }
        if (letters.isNotEmpty() && letters.count { it.isUpperCase() }.toFloat() / letters.length >= 0.75f) {
            s = s.lowercase(locale)
        }
        return s
    }
    private suspend fun scan(b: Bitmap): List<Line> = suspendCancellableCoroutine { cont ->
        val band = (b.height / 16).coerceAtLeast(1)
        try {
            val client = recognizer ?: error("OCR non initialisé")
            client.process(InputImage.fromBitmap(b, 0))
                .addOnSuccessListener { result ->
                    if (cont.isActive) {
                        val lines = result.textBlocks.mapNotNull { block ->
                            val box = block.boundingBox ?: return@mapNotNull null
                            val text = speechText(block.lines.joinToString("\n") { lineText(it) }.ifBlank { block.text })
                            if (text.isBlank()) null else Line(text, box.centerX(), box.centerY())
                        }.sortedWith(compareBy<Line> { it.y / band }.thenBy { if (rtl.value) -it.x else it.x }.thenBy { it.y })
                        cont.resume(lines)
                    }
                }
                .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
                .addOnCompleteListener { b.recycle() }
        } catch (e: Exception) {
            b.recycle()
            if (cont.isActive) cont.resumeWithException(e)
        } catch (e: LinkageError) {
            b.recycle()
            if (cont.isActive) cont.resumeWithException(IllegalStateException("OCR incompatible", e))
        }
    }

    private suspend fun speak(text: String, voice: Voice, pitch: Float) {
        val tts = engine ?: error("Voix indisponible")
        tts.setLanguage(voice.locale)
        check(tts.setVoice(voice) == TextToSpeech.SUCCESS) { "Voix indisponible" }
        tts.setPitch(pitch)
        tts.setSpeechRate(rate.value)
        val key = "mv-" + (++id)
        withTimeout(120_000L) {
            suspendCancellableCoroutine<Unit> { cont ->
                waitingId = key
                callback = { ok ->
                    if (cont.isActive) {
                        if (ok) cont.resume(Unit) else cont.resumeWithException(IllegalStateException("Lecture interrompue"))
                    }
                }
                if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), key) == TextToSpeech.ERROR) {
                    waitingId = null
                    callback = null
                    if (cont.isActive) cont.resumeWithException(IllegalStateException("Erreur de voix"))
                }
            }
        }
    }

    private fun read(p: ReaderPage) {
        callback = null
        waitingId = null
        job?.cancel()
        engine?.stop()
        job = activity.lifecycleScope.launch {
            try {
                status.value = "Analyse de la page " + p.number
                val state = withTimeout(45_000L) { p.statusFlow.first { it is Page.State.Ready || it is Page.State.Error } }
                check(state is Page.State.Ready) { "Page inaccessible" }
                val lines = scan(bitmap(p))
                preview.value = lines.joinToString("\n\n") { it.text }.take(4000)
                val available = voices()
                check(available.isNotEmpty()) { "Installe une voix hors ligne dans Android" }
                if (lines.isEmpty()) {
                    status.value = "Page sans texte"
                    delay(2500)
                }
                for ((index, line) in lines.withIndex()) {
                    if (!playing.value || page !== p) return@launch
                    status.value = "Dialogue " + (index + 1) + "/" + lines.size
                    // Dialogue roles alternate; this is not character identification.
                    val role = if (varied.value) index % 3 else 0
                    val voice = available[role % available.size]
                    val pitch = if (varied.value && available.size < 3) listOf(1f, 0.85f, 1.15f)[role] else 1f
                    val max = TextToSpeech.getMaxSpeechInputLength().coerceAtMost(3000)
                    var remaining = line.text
                    while (remaining.isNotBlank()) {
                        val end = if (remaining.length <= max) remaining.length else remaining.lastIndexOf(' ', max).takeIf { it > 0 } ?: max
                        speak(remaining.substring(0, end), voice, pitch)
                        remaining = remaining.substring(end).trimStart()
                    }
                    delay(200)
                }
                if (!playing.value || page !== p) return@launch
                status.value = "Page suivante"
                delay(500)
                val pages = p.chapter.pages.orEmpty()
                val index = pages.indexOfFirst { it === p }.takeIf { it >= 0 } ?: p.index
                val next = pages.getOrNull(index + 1)
                if (next == null) {
                    stop("Fin du chapitre")
                } else {
                    activity.viewModel.state.value.viewer?.moveToPage(next) ?: error("Lecteur indisponible")
                    delay(12_000L)
                    if (page === p && playing.value) stop("Tourne la page manuellement")
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                stop("Délai dépassé : relance la lecture")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                stop("Lecture arrêtée : " + (e.message ?: "erreur"))
            }
        }
    }
}
