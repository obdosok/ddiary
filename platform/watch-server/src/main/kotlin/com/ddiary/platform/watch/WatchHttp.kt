package com.ddiary.platform.watch

import java.io.InputStream
import java.io.OutputStream

internal const val MAX_LINE_BYTES = 2048
internal const val MAX_HEADER_LINES = 32
internal const val STATUS_OK = 200
internal const val STATUS_BAD_REQUEST = 400
internal const val STATUS_NOT_FOUND = 404
internal const val STATUS_METHOD_NOT_ALLOWED = 405
internal const val STATUS_HEADERS_TOO_LARGE = 431
internal const val STATUS_BUSY = 503

internal sealed interface WatchRequest {
    /** [query] holds raw, undecoded values: the contract only carries numbers and `1`. */
    data class Parsed(val method: String, val path: String, val query: Map<String, String>) : WatchRequest

    data class Rejected(val status: Int) : WatchRequest

    /** The peer closed before sending a request line. */
    data object Empty : WatchRequest
}

internal class WatchResponse(val status: Int, val body: String, val allow: String? = null)

/** Reads the request line and header lines within the bounds of the threat model; the body is never read. */
internal fun readRequest(input: InputStream): WatchRequest {
    val requestLine = readLine(input)
    return when (requestLine) {
        null -> WatchRequest.Empty
        TOO_LONG -> WatchRequest.Rejected(STATUS_HEADERS_TOO_LARGE)
        else -> headerBlockStatus(input)?.let { WatchRequest.Rejected(it) } ?: parseRequestLine(requestLine)
    }
}

/** Consumes the header lines up to the blank line; the rejecting status, or null when they are within bounds. */
private fun headerBlockStatus(input: InputStream): Int? {
    var headerLines = 0
    var status: Int? = null
    var done = false
    while (!done) {
        val line = readLine(input)
        when {
            line == null -> status = STATUS_BAD_REQUEST
            line == TOO_LONG -> status = STATUS_HEADERS_TOO_LARGE
            line.isEmpty() -> done = true
            ++headerLines > MAX_HEADER_LINES -> status = STATUS_HEADERS_TOO_LARGE
        }
        done = done || status != null
    }
    return status
}

private const val TOO_LONG = "\u0000too-long"

private fun parseRequestLine(line: String): WatchRequest {
    val parts = line.split(' ')
    if (parts.size != REQUEST_LINE_PARTS || !parts[2].startsWith("HTTP/") || !parts[1].startsWith("/")) {
        return WatchRequest.Rejected(STATUS_BAD_REQUEST)
    }
    val path = parts[1].substringBefore('?')
    val query = parts[1].substringAfter('?', "").split('&')
        .filter { it.contains('=') }
        .associate { it.substringBefore('=') to it.substringAfter('=') }
    return WatchRequest.Parsed(parts[0], path, query)
}

private const val REQUEST_LINE_PARTS = 3

/** One CRLF- or LF-terminated line; null at end of stream before any byte, [TOO_LONG] above the limit. */
private fun readLine(input: InputStream): String? {
    val text = StringBuilder()
    var next = input.read()
    while (next >= 0 && next != LINE_FEED && text.length <= MAX_LINE_BYTES) {
        text.append(next.toChar())
        next = input.read()
    }
    return when {
        text.length > MAX_LINE_BYTES -> TOO_LONG
        next < 0 && text.isEmpty() -> null
        else -> text.toString().removeSuffix("\r")
    }
}

private const val LINE_FEED = 10

internal fun writeResponse(output: OutputStream, response: WatchResponse) {
    val body = response.body.toByteArray(Charsets.UTF_8)
    val head = buildString {
        append("HTTP/1.1 ").append(response.status).append(' ').append(reason(response.status)).append("\r\n")
        append("Content-Type: text/plain; charset=utf-8\r\n")
        response.allow?.let { append("Allow: ").append(it).append("\r\n") }
        append("Content-Length: ").append(body.size).append("\r\n")
        append("Connection: close\r\n\r\n")
    }
    output.write(head.toByteArray(Charsets.US_ASCII))
    output.write(body)
    output.flush()
}

private fun reason(status: Int): String = when (status) {
    STATUS_OK -> "OK"
    STATUS_BAD_REQUEST -> "Bad Request"
    STATUS_NOT_FOUND -> "Not Found"
    STATUS_METHOD_NOT_ALLOWED -> "Method Not Allowed"
    STATUS_HEADERS_TOO_LARGE -> "Request Header Fields Too Large"
    else -> "Service Unavailable"
}
