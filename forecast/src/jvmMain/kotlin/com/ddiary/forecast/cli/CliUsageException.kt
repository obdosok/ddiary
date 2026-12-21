package com.ddiary.forecast.cli

/** A wrong command line; the message names the flag, never its value. */
class CliUsageException(message: String) : IllegalArgumentException(message)
