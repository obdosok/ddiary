package com.ddiary.ui.chart

/** One visible chart marker with its plot-space position for hit testing and TalkBack nodes. */
internal sealed interface ChartMarkerTarget {
    val x: Float
    val y: Float
    val utcMs: Long
    val key: String

    data class Event(
        val marker: ChartMarker,
        override val x: Float,
        override val y: Float,
    ) : ChartMarkerTarget {
        override val utcMs: Long get() = marker.event.utcMs
        override val key: String get() = "event:${marker.event.kind}:${marker.event.id}"
    }

    data class Fingerstick(
        val point: ChartPoint,
        override val x: Float,
        override val y: Float,
    ) : ChartMarkerTarget {
        override val utcMs: Long get() = point.utcMs
        override val key: String get() = "fingerstick:${point.id}:${point.utcMs}"
    }

    data class Edge(
        val edgeMarker: ChartGeometry.EdgeMarker,
    ) : ChartMarkerTarget {
        override val x: Float get() = edgeMarker.x
        override val y: Float get() = edgeMarker.y
        override val utcMs: Long get() = edgeMarker.point.utcMs
        override val key: String get() = "edge:${edgeMarker.point.id}:${edgeMarker.edge}"
    }

    /** An activity session span of the band; [x] is its start and [y] the band centre, in plot space. */
    data class Activity(
        val span: ChartActivitySpan,
        override val x: Float,
        override val y: Float,
    ) : ChartMarkerTarget {
        override val utcMs: Long get() = span.session.startUtcMs
        override val key: String get() = "activity:${span.session.id}"
    }

    /** A sleep bar of the strip; [x] is its start and [y] the strip centre, in plot space. */
    data class Sleep(
        val bar: ChartSleepBar,
        override val x: Float,
        override val y: Float,
    ) : ChartMarkerTarget {
        override val utcMs: Long get() = bar.session.startUtcMs
        override val key: String get() = "sleep:${bar.session.id}"
    }
}
