package com.ddiary.common

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RedactionTest {

    @Test
    fun keepsExceptionTypesAndFramesButReplacesEveryCauseMessage() {
        val cause = IllegalStateException("glucose 14.2 mmol/L at 08:30")
        val error: Throwable = RuntimeException("entry failed", cause)

        val rendered = redactCauseChain(error)

        assertTrue(rendered.contains("java.lang.RuntimeException"), "Missing outer type: $rendered")
        assertTrue(rendered.contains("java.lang.IllegalStateException"), "Missing cause type: $rendered")
        assertTrue(rendered.contains("[redacted]"), "Missing redaction token: $rendered")
        assertTrue(rendered.contains("RedactionTest.kt"), "Missing stack frame: $rendered")
        assertFalse(rendered.contains("glucose 14.2"), "Cause message leaked: $rendered")
        assertFalse(rendered.contains("entry failed"), "Outer message leaked: $rendered")
    }

    @Test
    fun dropsMultiLineMessageContinuationsSoHealthDataCannotLeak() {
        val seeded = "glucose 14.2 mmol/L\nat 08:30 it was 3.9 mmol/L"
        val error: Throwable = IllegalStateException(seeded)

        val rendered = redactCauseChain(error)

        assertTrue(rendered.contains("java.lang.IllegalStateException"), "Missing type: $rendered")
        assertTrue(rendered.contains("[redacted]"), "Missing redaction token: $rendered")
        assertFalse(rendered.contains("14.2"), "Message head leaked: $rendered")
        assertFalse(rendered.contains("3.9"), "Continuation line leaked: $rendered")
        assertFalse(rendered.contains("mmol"), "Message text leaked: $rendered")
    }

    @Test
    fun dropsTokenLineAfterTheFirstLineEvenWhenItLooksLikeAnExceptionHeader() {
        val error: Throwable = IllegalStateException("request failed\n$TOKEN")

        val rendered = redactCauseChain(error)

        assertFalse(rendered.contains(TOKEN), "Token leaked: $rendered")
        assertTrue(rendered.contains("java.lang.IllegalStateException"), "Missing type: $rendered")
        assertTrue(rendered.contains("[redacted]"), "Missing redaction token: $rendered")
        assertTrue(rendered.contains("RedactionTest.kt"), "Missing stack frame: $rendered")
    }

    @Test
    fun dropsDotSeparatedTokenLineThatMatchesTheHeaderShape() {
        val error: Throwable = IllegalStateException("request failed\n$DOTTED_TOKEN")

        val rendered = redactCauseChain(error)

        assertFalse(rendered.contains(DOTTED_TOKEN), "Dot-separated token leaked: $rendered")
        assertTrue(rendered.contains("java.lang.IllegalStateException"), "Missing type: $rendered")
        assertTrue(rendered.contains("[redacted]"), "Missing redaction token: $rendered")
    }

    @Test
    fun dropsTokenLineOnACauseMessageContinuation() {
        val cause = IllegalStateException("\n$TOKEN")
        val error: Throwable = RuntimeException("outer", cause)

        val rendered = redactCauseChain(error)

        assertFalse(rendered.contains(TOKEN), "Cause token leaked: $rendered")
        assertTrue(rendered.contains("java.lang.IllegalStateException"), "Missing cause type: $rendered")
        assertTrue(rendered.contains("[redacted]"), "Missing redaction token: $rendered")
    }

    private companion object {
        // JWT-shaped fixtures for ADR 0008 Decision 5 (lead review): literal header plus
        // U+2022 bullets, and a dotted header.payload.signature shape, not real secrets.
        const val TOKEN =
            "eyJhbGci•••••••••••••••••••••••••••••••••••••••••••••••••••••••••••••••••••••••••••••••••••"
        const val DOTTED_TOKEN = "header.payload.signature"
    }
}
