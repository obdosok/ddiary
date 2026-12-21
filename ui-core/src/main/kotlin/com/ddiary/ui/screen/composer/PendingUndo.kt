package com.ddiary.ui.screen.composer

import com.ddiary.common.TraceId
import com.ddiary.diary.HistoryRecord
import com.ddiary.diary.RecordType
import com.ddiary.domain.activity.ActivitySession

/** The one undo the "Saved" or "Record deleted" snackbar offers; a later action replaces it. */
internal sealed interface PendingUndo {
    data class SaveNew(val type: RecordType, val id: String) : PendingUndo

    data class SaveEdit(val previous: HistoryRecord) : PendingUndo

    data class Delete(val type: RecordType, val id: String) : PendingUndo

    /** An activity save or delete: [run] reverts it through the entry service. */
    data class Activity(val run: suspend (TraceId) -> Unit) : PendingUndo
}

/** Undo of an activity save: a new session is deleted, an edited one gets its previous values back. */
internal fun activityUndo(ports: ComposerActivityPorts, id: String, previous: ActivitySession?): PendingUndo =
    PendingUndo.Activity { traceId ->
        if (previous == null) {
            ports.entryService.delete(id, traceId)
        } else {
            ports.entryService.edit(previous.id, previous.toInput(), traceId)
        }
    }

/** Undo of an activity delete: the session comes back through the entry service. */
internal fun activityRestoreUndo(ports: ComposerActivityPorts, id: String): PendingUndo =
    PendingUndo.Activity { traceId -> ports.entryService.restore(id, traceId) }

internal suspend fun ComposerDependencies.perform(undo: PendingUndo, traceId: TraceId) {
    when (undo) {
        is PendingUndo.SaveNew -> undoSave.undoNew(undo.type, undo.id, traceId)
        is PendingUndo.Delete -> restoreRecord(undo.type, undo.id, traceId)
        is PendingUndo.SaveEdit -> when (val previous = undo.previous) {
            is HistoryRecord.Glucose -> undoSave.undoEdit(previous.reading, traceId)
            is HistoryRecord.Insulin -> undoSave.undoEdit(previous.record, traceId)
            is HistoryRecord.Meal -> undoSave.undoEdit(previous.meal, traceId)
            is HistoryRecord.Activity -> error("Activity edits are undone through ActivityEntryService")
        }
        is PendingUndo.Activity -> undo.run(traceId)
    }
}
