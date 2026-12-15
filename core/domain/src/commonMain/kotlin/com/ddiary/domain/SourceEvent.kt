package com.ddiary.domain

/** Provenance shared by every source-neutral event emitted by a pull source (docs/specs/0001-core-domain.md). */
interface SourceEvent {
    val source: SourceId
    val externalId: String
    val sourceRevision: Long?
    val eventTime: EventTime
    val isDeleted: Boolean
}
