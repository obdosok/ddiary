package com.ddiary.cgmdirect

/** Result of offering one radio fragment to [PacketAssembler]; bad radio input is an outcome, never an exception. */
sealed interface AssemblyOutcome {
    data object Partial : AssemblyOutcome

    class Complete(val packet: ByteArray) : AssemblyOutcome

    /** A full packet equal to the previous one; the sensor repeats each packet (spec 0008 item 15). */
    data object Duplicate : AssemblyOutcome

    data class Rejected(val fault: FragmentFault) : AssemblyOutcome
}
