package com.ddiary.data

import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.DataChangeStream

class DatabaseWithChangeStream(val database: LevelADatabase, val changeStream: DataChangeStream)
