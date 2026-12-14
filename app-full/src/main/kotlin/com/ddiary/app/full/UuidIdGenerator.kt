package com.ddiary.app.full

import com.ddiary.common.IdGenerator
import java.util.UUID

internal class UuidIdGenerator : IdGenerator {
    override fun nextId(): String = UUID.randomUUID().toString()
}
