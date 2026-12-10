/*
 * Copyright (C) 2025 The FlorisBoard Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.ime.text.gestures

import android.content.Context
import android.view.MotionEvent
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.ime.text.key.KeyCode
import dev.patrickgold.florisboard.ime.text.keyboard.TextKey
import dev.patrickgold.florisboard.lib.devtools.flogDebug
import dev.patrickgold.florisboard.lib.util.ViewUtils
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Wrapper class which holds all enums, interfaces and classes for detecting a gesture.
 */
class GlideTypingGesture {
    /**
     * Class which detects swipes based on given [MotionEvent]s. Only supports single-finger swipes
     * and ignores additional pointers provided, if any.
     */
    class Detector(context: Context) {
        private var pointerData: PointerData = PointerData(mutableListOf(), 0)
        private val fallbackKeyWidth = context.resources.getDimension(R.dimen.key_width)
        private var multiTouch = false
        private var startedOnLetter: Boolean? = null
        private var travelled = 0f
        /** The lone tracked finger may still become a stroke: keys it crosses must not open long-press popups. */
        fun isUndecided(id: Int): Boolean = pointerId == id && !multiTouch && pointerData.isActuallyGesture == null && startedOnLetter == true
        /** That finger is already on its way (a third of a key from where it landed): a long press needs a resting finger. */
        fun isTravelling(id: Int): Boolean = isUndecided(id) && travelled >= MIN_TRAVEL_KEY_WIDTHS
        val trackedPointerId: Int get() = pointerId
        private val listeners: ArrayList<Listener> = arrayListOf()
        private var pointerId: Int = -1

        companion object {
            // A lone finger that started on a letter and travelled this far is a stroke, at any
            // calm or brisk speed. Taps, also sloppy or drifting ones, stay well below the
            // distance; a finger that first rests is claimed by the long press (checked by the
            // caller) and after the time limit nothing turns into a stroke any more.
            private const val MAX_DETECT_TIME = 1000
            private const val MIN_DETECT_TIME = 70
            private const val MIN_DETECT_KEY_WIDTHS = 1.4f
            private const val MIN_TRAVEL_KEY_WIDTHS = 0.35f
            private val SWIPE_GESTURE_KEYS = arrayOf(KeyCode.DELETE, KeyCode.SHIFT, KeyCode.SPACE, KeyCode.CJK_SPACE)
        }

        /**
         * Method which evaluates if a given [event] is a gesture.
         *
         * @return whether or not the event was interpreted as part of a gesture.
         */
        fun onTouchEvent(event: MotionEvent, initialKey: TextKey?): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_POINTER_DOWN -> {
                    // Rolling two-thumb taps are never one continuous gesture.
                    if (pointerData.isActuallyGesture == true) listeners.forEach { it.onGlideCancelled() }
                    multiTouch = true
                    pointerData.isActuallyGesture = false
                    return false
                }
                MotionEvent.ACTION_DOWN -> {
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                        resetState()
                    }
                    if (pointerId != -1) {
                        // if we already have another pointer, we don't care
                        return false
                    }
                    val pointerIndex = event.actionIndex
                    pointerId = event.getPointerId(pointerIndex)
                    pointerData.apply {
                        positions.add(Position(event.getX(pointerIndex), event.getY(pointerIndex)))
                        startTime = event.eventTime
                    }
                    return false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (multiTouch || event.pointerCount != 1) return false
                    val pointerIndex = event.findPointerIndex(pointerId)
                    if (pointerIndex < 0) return false
                    for (i in 0..event.historySize) {
                        val pos = when (i) {
                            event.historySize -> Position(event.getX(pointerIndex), event.getY(pointerIndex))
                            else -> Position(event.getHistoricalX(pointerIndex, i), event.getHistoricalY(pointerIndex, i))
                        }
                        pointerData.positions.add(pos)
                        if (pointerData.isActuallyGesture == null) {
                            // evaluate whether is actually a gesture
                            val width = initialKey?.visibleBounds?.width?.takeIf { it > 0f } ?: fallbackKeyWidth
                            val dist = pointerData.positions[0].dist(pos) / width
                            travelled = dist
                            val time = (if (i == event.historySize) event.eventTime else event.getHistoricalEventTime(i)) - pointerData.startTime
                            // The key under the first contact decides; keys crossed later do not.
                            if (startedOnLetter == null && initialKey != null) {
                                val code = initialKey.computedData.code
                                startedOnLetter = code > 0 && Character.isLetter(code)
                            }
                            if (startedOnLetter == true && time >= MIN_DETECT_TIME && dist >= MIN_DETECT_KEY_WIDTHS && pointerData.positions.size >= 3) {
                                pointerData.isActuallyGesture = true
                                // Let listener know all those points need to be added.
                                pointerData.positions.take(pointerData.positions.size - 1).forEach { point ->
                                    listeners.forEach {
                                        it.onGlideAddPoint(point)
                                    }
                                }
                            } else if (time > MAX_DETECT_TIME) {
                                pointerData.isActuallyGesture = false
                            }

                        }

                        if (pointerData.isActuallyGesture == true) {
                            pointerData.positions.last()
                                .let { point -> listeners.forEach { it.onGlideAddPoint(point) } }
                        }
                    }
                    return pointerData.isActuallyGesture ?: false
                }
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_POINTER_UP -> {
                    if (pointerId != event.getPointerId(event.actionIndex)) {
                        // not our pointer.
                        return false
                    }
                    if (pointerData.isActuallyGesture == true) {
                        val end = Position(event.getX(event.actionIndex), event.getY(event.actionIndex))
                        pointerData.positions.add(end)
                        listeners.forEach { it.onGlideAddPoint(end) }
                        listeners.forEach { listener -> listener.onGlideComplete(pointerData) }
                    }
                    resetState()
                    return false
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (pointerData.isActuallyGesture == true) {
                        listeners.forEach { it.onGlideCancelled() }
                    }
                    resetState()
                }
                else -> return false
            }
            return false
        }

        fun registerListener(listener: Listener) {
            listeners.add(listener)
        }

        fun unregisterListener(listener: Listener) {
            listeners.remove(listener)
        }

        private fun resetState() {
            pointerData.apply {
                positions.clear()
                startTime = 0
                isActuallyGesture = null
            }
            pointerId = -1
            multiTouch = false
            startedOnLetter = null
            travelled = 0f
        }

        data class PointerData(
            val positions: MutableList<Position>,
            var startTime: Long,
            var isActuallyGesture: Boolean? = null,
        )

        data class Position(val x: Float, val y: Float) {
            fun dist(p2: Position): Float {
                return sqrt((p2.x - x).pow(2) + (p2.y - y).pow(2))
            }
        }
    }

    interface Listener {
        /**
         * Called when a gesture is complete.
         */
        fun onGlideComplete(data: Detector.PointerData) {}

        /**
         * Called when a point is added to a gesture.
         * Will not be called before a series of events is detected as a gesture.
         */
        fun onGlideAddPoint(point: Detector.Position) {}

        /**
         * Called to cancel a gesture.
         */
        fun onGlideCancelled() {}
    }
}
