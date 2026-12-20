package com.ddiary.ingest.healthconnect

import androidx.health.connect.client.records.ExerciseSessionRecord
import com.ddiary.domain.activity.ActivityType

/** Maps the SDK's exercise type to [ActivityType]; every unlisted type is [ActivityType.OTHER]. */
internal fun mapExerciseType(exerciseType: Int): ActivityType = when (exerciseType) {
    ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> ActivityType.WALKING
    ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
    ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL,
    -> ActivityType.RUNNING
    ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
    ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY,
    -> ActivityType.CYCLING
    ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
    ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER,
    -> ActivityType.SWIMMING
    ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
    ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING,
    -> ActivityType.STRENGTH
    ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> ActivityType.INTERVAL
    else -> ActivityType.OTHER
}
