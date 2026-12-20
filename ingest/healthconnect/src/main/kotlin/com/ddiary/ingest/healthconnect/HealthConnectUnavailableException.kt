package com.ddiary.ingest.healthconnect

/** Health Connect is missing, disabled, or not reachable. */
class HealthConnectUnavailableException(cause: Throwable? = null) :
    Exception("Health Connect unavailable", cause)
