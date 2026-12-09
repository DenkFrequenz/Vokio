/* Copyright (C) 2025 The FlorisBoard Contributors; Sparky downstream changes 2026.
 * Licensed under the Apache License, Version 2.0. See LICENSE. */
package dev.patrickgold.florisboard.ime.text.gestures

import android.content.Context
import de.sascha.voice.SparkyInputMethodService
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.nlp.WordSuggestionCandidate
import dev.patrickgold.florisboard.ime.text.keyboard.TextKey
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.florisboard.nlpManager
import dev.patrickgold.florisboard.subtypeManager
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

/** Serial worker owns classifier/index state. UI only collects points and renders current results. */
class GlideTypingManager(context: Context) : GlideTypingGesture.Listener {
    private val prefs by FlorisPreferenceStore
    private val keyboardManager by context.keyboardManager()
    private val nlpManager by context.nlpManager()
    private val subtypeManager by context.subtypeManager()
    private val scope = CoroutineScope(Dispatchers.Default.limitedParallelism(1) + SupervisorJob())
    private val classifier = StatisticalGlideTypingClassifier(context)
    private val points = ArrayList<GlideTypingGesture.Detector.Position>()
    private val previewInFlight = AtomicBoolean(false)
    private var gestureSerial = 0L
    private var gestureEditor = 0L
    private var lastPreview = 0L
    private var cancelGeneration = 0L
    override fun onGlideAddPoint(point: GlideTypingGesture.Detector.Position) {
        if (points.isEmpty()) {
            gestureSerial++
            gestureEditor = SparkyInputMethodService.glideGeneration()
            SparkyInputMethodService.invalidateCurrent()
        }
        if (points.size < 2048) points.add(GlideTypingGesture.Detector.Position(point.x, point.y))
        val now = android.os.SystemClock.uptimeMillis()
        if (prefs.glide.showPreview.get() && now - lastPreview > prefs.glide.previewRefreshDelay.get() && previewInFlight.compareAndSet(false, true)) {
            lastPreview = now
            classify(points.toList(), false, gestureSerial, gestureEditor, cancelGeneration)
        }
    }
    override fun onGlideComplete(data: GlideTypingGesture.Detector.PointerData) {
        classify(points.toList(), true, gestureSerial, gestureEditor, cancelGeneration)
        points.clear()
    }
    override fun onGlideCancelled() { points.clear(); cancelGeneration++; gestureSerial++ }
    fun setLayout(keys: List<TextKey>) {
        if (keys.isEmpty()) return
        val snapshot = keys.toList()
        val subtype = subtypeManager.activeSubtype
        scope.launch { classifier.setLayout(snapshot, subtype) }
    }
    private fun classify(snapshot: List<GlideTypingGesture.Detector.Position>, commit: Boolean, serial: Long, editor: Long, cancelled: Long) {
        scope.launch {
            try {
                if (!classifier.ready || snapshot.size < 2) return@launch
                classifier.clear()
                snapshot.forEach { classifier.addGesturePoint(it) }
                val suggestions = classifier.getSuggestions(8, commit)
                withContext(Dispatchers.Main) {
                    if (!SparkyInputMethodService.canCommitGlide(editor) || cancelled != cancelGeneration) return@withContext
                    if (commit && suggestions.isNotEmpty()) keyboardManager.commitGesture(suggestions.first())
                    if (serial == gestureSerial) {
                        nlpManager.suggestDirectly(suggestions.drop(if (commit) 1 else 0).map {
                            WordSuggestionCandidate(keyboardManager.fixCase(it), confidence = 1.0, isEligibleForUserRemoval = false)
                        })
                    }
                }
            } finally { if (!commit) previewInFlight.set(false) }
        }
    }
}
