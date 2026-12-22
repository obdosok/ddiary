package com.ddiary.app.full

import com.ddiary.common.IdGenerator
import com.ddiary.common.TraceId
import com.ddiary.diary.DeleteRecordUseCase
import com.ddiary.diary.MealEntryInput
import com.ddiary.diary.MealEntryService
import com.ddiary.diary.MealReading
import com.ddiary.diary.MealRepository
import com.ddiary.diary.RecordType

/** The meal reads and writes of the dextrose row; the services log their own storage failures once, without values. */
internal interface DextroseMeals {
    suspend fun log(input: MealEntryInput): MealReading

    suspend fun find(id: String): MealReading?

    suspend fun edit(id: String, input: MealEntryInput): MealReading

    suspend fun delete(id: String)
}

internal class ServiceDextroseMeals(
    private val service: MealEntryService,
    private val repository: MealRepository,
    private val deleteRecord: DeleteRecordUseCase,
    private val ids: IdGenerator,
) : DextroseMeals {
    override suspend fun log(input: MealEntryInput): MealReading = service.log(input, traceId())

    override suspend fun find(id: String): MealReading? = repository.findActiveById(id)

    override suspend fun edit(id: String, input: MealEntryInput): MealReading = service.edit(id, input, traceId())

    override suspend fun delete(id: String) {
        deleteRecord(RecordType.MEAL, id, traceId())
    }

    private fun traceId() = TraceId(ids.nextId())
}
