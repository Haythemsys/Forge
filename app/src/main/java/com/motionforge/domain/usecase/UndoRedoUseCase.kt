package com.motionforge.domain.usecase

import com.motionforge.domain.model.Project
import java.util.logging.Level
import java.util.logging.Logger
import java.util.UUID
import java.util.ArrayDeque

/**
 * Use case: Undo/Redo via Command Pattern with Memento.
 * M2: Project System - Undo/Redo subtask
 */
class UndoRedoUseCase {
    companion object {
        private const val MAX_HISTORY_SIZE = 50
        private val logger = Logger.getLogger(UndoRedoUseCase::class.java.name)
    }

    private val undoStack = ArrayDeque<Project>(MAX_HISTORY_SIZE)
    private val redoStack = ArrayDeque<Project>(MAX_HISTORY_SIZE)

    /**
     * Push current state to undo stack before making a change.
     * Call BEFORE applying the change.
     */
    fun saveState(project: Project) {
        // Clone to avoid shared mutable state
        val snapshot = project.copy(
            tracks = project.tracks.map { it.copy(layers = it.layers) }
        )
        if (undoStack.size >= MAX_HISTORY_SIZE) {
            undoStack.removeFirst()
        }
        undoStack.addLast(snapshot)
        redoStack.clear()
        logger.log(Level.INFO, "UndoRedoUseCase: state saved. undoStack=${undoStack.size}")
    }

    /**
     * Undo the last change. Returns the previous state, or null if nothing to undo.
     */
    fun undo(current: Project): Project? {
        if (undoStack.isEmpty()) {
            logger.log(Level.INFO, "UndoRedoUseCase: nothing to undo")
            return null
        }
        val previous = undoStack.removeLast()
        if (redoStack.size >= MAX_HISTORY_SIZE) {
            redoStack.removeFirst()
        }
        redoStack.addLast(current.copy(tracks = current.tracks.map { it.copy(layers = it.layers) }))
        logger.log(Level.INFO, "UndoRedoUseCase: undo — undoStack=${undoStack.size}, redoStack=${redoStack.size}")
        return previous
    }

    /**
     * Redo the last undone change.
     */
    fun redo(current: Project): Project? {
        if (redoStack.isEmpty()) {
            logger.log(Level.INFO, "UndoRedoUseCase: nothing to redo")
            return null
        }
        val next = redoStack.removeLast()
        if (undoStack.size >= MAX_HISTORY_SIZE) {
            undoStack.removeFirst()
        }
        undoStack.addLast(current.copy(tracks = current.tracks.map { it.copy(layers = it.layers) }))
        logger.log(Level.INFO, "UndoRedoUseCase: redo — undoStack=${undoStack.size}, redoStack=${redoStack.size}")
        return next
    }

    fun canUndo(): Boolean = undoStack.isNotEmpty()
    fun canRedo(): Boolean = redoStack.isNotEmpty()

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        logger.log(Level.INFO, "UndoRedoUseCase: history cleared")
    }
}
