package com.ddiary.ingest.healthconnect

/** A required read permission is not granted. */
class HealthConnectPermissionException(cause: Throwable? = null) :
    Exception("Health Connect permission missing", cause)
