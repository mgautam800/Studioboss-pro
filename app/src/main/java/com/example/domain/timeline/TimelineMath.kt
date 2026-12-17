package com.example.domain.timeline

import kotlin.math.abs
import kotlin.math.pow

enum class EasingCurve(val label: String) {
    LINEAR("Linear"),
    EASE_IN("Ease In"),
    EASE_OUT("Ease Out"),
    EASE_IN_OUT("Ease In-Out"),
    OVERSHOOT("Bounce Out");

    fun evaluate(rawT: Float): Float {
        val t = rawT.coerceIn(0f, 1f)
        return when (this) {
            LINEAR -> t
            EASE_IN -> t * t
            EASE_OUT -> 1f - (1f - t) * (1f - t)
            EASE_IN_OUT -> if (t < 0.5f) {
                2f * t * t
            } else {
                1f - (-2f * t + 2f).pow(2) / 2f
            }
            OVERSHOOT -> {
                val c1 = 1.70158f
                val c3 = c1 + 1f
                val shifted = t - 1f
                1f + c3 * shifted * shifted * shifted + c1 * shifted * shifted
            }
        }
    }

    fun lerp(start: Float, end: Float, rawT: Float): Float {
        val eased = evaluate(rawT)
        return start + (end - start) * eased
    }
}

data class KeyframeSample(
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float,
    val rotationDeg: Float,
    val opacity: Float
)

object KeyframeEvaluator {
    fun sample(
        startScale: Float,
        endScale: Float,
        startOffsetX: Float,
        endOffsetX: Float,
        startOffsetY: Float,
        endOffsetY: Float,
        startRotation: Float,
        endRotation: Float,
        startOpacity: Float = 1f,
        endOpacity: Float = 1f,
        curve: EasingCurve = EasingCurve.EASE_IN_OUT,
        progress: Float
    ): KeyframeSample {
        return KeyframeSample(
            scale = curve.lerp(startScale, endScale, progress),
            offsetX = curve.lerp(startOffsetX, endOffsetX, progress),
            offsetY = curve.lerp(startOffsetY, endOffsetY, progress),
            rotationDeg = curve.lerp(startRotation, endRotation, progress),
            opacity = curve.lerp(startOpacity, endOpacity, progress).coerceIn(0f, 1f)
        )
    }
}

object TimelineSnapper {
    /**
     * Snaps [targetMs] to the nearest clip boundary, beat marker, or 0ms origin
     * if within [thresholdMs]. Returns the snapped timestamp or original [targetMs].
     */
    fun snapPositionMs(
        targetMs: Long,
        clipBoundaryMs: List<Long>,
        beatMarkersMs: List<Long>,
        thresholdMs: Long = 160L
    ): Long {
        if (targetMs <= thresholdMs) return 0L
        var bestCandidate = targetMs
        var bestDist = Long.MAX_VALUE
        val allAnchors = clipBoundaryMs + beatMarkersMs
        for (anchor in allAnchors) {
            val d = abs(anchor - targetMs)
            if (d <= thresholdMs && d < bestDist) {
                bestDist = d
                bestCandidate = anchor
            }
        }
        return bestCandidate.coerceAtLeast(0L)
    }
}

class UndoRedoHistory<T>(private val maxEntries: Int = 40) {
    private val undoStack = ArrayDeque<T>()
    private val redoStack = ArrayDeque<T>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val undoDepth: Int get() = undoStack.size
    val redoDepth: Int get() = redoStack.size

    fun record(previousState: T) {
        if (undoStack.size >= maxEntries) {
            undoStack.removeFirst()
        }
        undoStack.addLast(previousState)
        redoStack.clear()
    }

    fun undo(currentState: T): T? {
        val prev = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(currentState)
        return prev
    }

    fun redo(currentState: T): T? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(currentState)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
