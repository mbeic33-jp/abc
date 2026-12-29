package com.example.core.history

/**
 * Multi-level Undo/Redo history manager supporting arbitrary immutable state snapshots.
 * Any new push after an undo truncates the redo branch following standard editor semantics.
 */
class HistoryManager<T>(
    private val maxDepth: Int = 80
) {
    data class Entry<T>(val state: T, val label: String)

    private val undoStack = ArrayDeque<Entry<T>>()
    private val redoStack = ArrayDeque<Entry<T>>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val undoLabel: String? get() = undoStack.lastOrNull()?.label
    val redoLabel: String? get() = redoStack.lastOrNull()?.label
    val undoCount: Int get() = undoStack.size
    val redoCount: Int get() = redoStack.size

    /** Records the previous state before applying a mutation. Clears redo stack. */
    fun push(previousState: T, label: String) {
        if (undoStack.size >= maxDepth) {
            undoStack.removeFirst()
        }
        undoStack.addLast(Entry(previousState, label))
        redoStack.clear()
    }

    /** Undoes the latest change, storing [currentState] on the redo stack. */
    fun undo(currentState: T): Entry<T>? {
        if (undoStack.isEmpty()) return null
        val target = undoStack.removeLast()
        redoStack.addLast(Entry(currentState, target.label))
        return target
    }

    /** Redoes the latest undone change, storing [currentState] on the undo stack. */
    fun redo(currentState: T): Entry<T>? {
        if (redoStack.isEmpty()) return null
        val target = redoStack.removeLast()
        undoStack.addLast(Entry(currentState, target.label))
        return target
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
