package com.ddiary.diary

import com.ddiary.domain.SourceId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ObserveSyncStatusUseCaseTest {
    @Test
    fun emitsNullBeforeFirstSyncAndMapsCursorStatusFields() = runTest {
        val repository = FakeSyncCursorRepository()
        val useCase = ObserveSyncStatusUseCase(repository)
        val source = SourceId.LOCAL_COMPANION

        assertNull(useCase(source).first())

        repository.seed(
            SyncCursor(
                source = source,
                cursorValue = "c1",
                pinnedSourceId = "install-1",
                lastAttemptAtMs = 100,
                lastSuccessAtMs = 90,
                resultCode = "synced",
                updatedAtMs = 100,
            ),
        )

        assertEquals(
            SyncStatus(lastAttemptAtMs = 100, lastSuccessAtMs = 90, resultCode = "synced"),
            useCase(source).first(),
        )
    }
}
