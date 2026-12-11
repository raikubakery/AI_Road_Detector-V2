package com.airoad.detector

import android.content.Context
import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Malaysian number plate reader. Vehicles come from the YOLO tracker; the lower part of each
 * vehicle crop is read with on-device ML Kit OCR and checked against the Malaysian plate format.
 * Confidence is a heuristic from repeated agreeing reads (it is NOT an OCR probability);
 * below 70% a plate is flagged UNCERTAIN so the user can verify or edit it.
 */
class Anpr(private val store: Store) {

    @Volatile var enabled = false

    private class TrackState {
        val reads = HashMap<String, Int>()
        var dbId = -1L
        var done = false
        var lastTryMs = 0L
    }

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val exec = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)
    private val states = HashMap<Int, TrackState>()
    private val plateRegex = Regex("^[A-Z]{1,3}[0-9]{1,4}[A-Z]?$")

    fun wantsOcr(track: Track, now: Long): Boolean {
        if (!enabled || busy.get()) return false
        val st = synchronized(states) { states[track.id] }
        return st == null || (!st.done && now - st.lastTryMs > 700)
    }

    /** [vehicleCrop] is owned by this class from now on. */
    fun submit(vehicleCrop: Bitmap, track: Track, lat: Double?, lon: Double?, now: Long, filesDir: Context) {
        if (!busy.compareAndSet(false, true)) { vehicleCrop.recycle(); return }
        val st = synchronized(states) {
            if (states.size > 300) states.clear()
            states.getOrPut(track.id) { TrackState() }
        }
        st.lastTryMs = now
        exec.execute {
            var plateCrop: Bitmap? = null
            try {
                val top = (vehicleCrop.height * 0.35f).toInt()
                plateCrop = Bitmap.createBitmap(vehicleCrop, 0, top, vehicleCrop.width, vehicleCrop.height - top)
                val text = Tasks.await(recognizer.process(InputImage.fromBitmap(plateCrop, 0)))
                val lines = text.textBlocks.flatMap { it.lines }.map { normalize(it.text) }
                val candidates = ArrayList<String>(lines)
                for (i in 0 until lines.size - 1) candidates.add(lines[i] + lines[i + 1])
                val valid = candidates.filter { it.length >= 4 && plateRegex.matches(it) && it.any { c -> c.isDigit() } }.distinct()
                if (valid.isNotEmpty()) record(valid, st, track, vehicleCrop, lat, lon, now, filesDir)
            } catch (_: Throwable) {
            } finally {
                plateCrop?.recycle()
                vehicleCrop.recycle()
                busy.set(false)
            }
        }
    }

    private fun normalize(s: String) = s.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }

    private fun record(
        valid: List<String>, st: TrackState, track: Track, crop: Bitmap,
        lat: Double?, lon: Double?, now: Long, ctx: Context
    ) {
        for (p in valid) st.reads[p] = (st.reads[p] ?: 0) + 1
        val best = st.reads.maxByOrNull { it.value } ?: return
        val total = st.reads.values.sum()
        val conf = (40 + 15 * best.value - 10 * (total - best.value)).coerceIn(25, 95)

        if (st.dbId < 0) {
            val recent = store.recentPlateId(best.key, now - 120_000)
            if (recent != null) {
                st.dbId = recent
                store.updatePlate(recent, best.key, conf, true)
            } else {
                st.dbId = store.insertPlate(best.key, conf, track.label, now, lat, lon, saveThumb(crop, now, ctx))
            }
        } else {
            store.updatePlate(st.dbId, best.key, conf, false)
        }
        if (best.value >= 4) st.done = true
    }

    private fun saveThumb(crop: Bitmap, now: Long, ctx: Context): String? = try {
        val f = File(store.imageDir("plates"), "plate_$now.jpg")
        val w = 360
        val scaled = if (crop.width > w) Bitmap.createScaledBitmap(crop, w, (crop.height * w / crop.width.toFloat()).toInt().coerceAtLeast(1), true) else crop
        FileOutputStream(f).use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        if (scaled !== crop) scaled.recycle()
        f.absolutePath
    } catch (_: Throwable) { null }
}
