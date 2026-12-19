package com.ddiary.cgmdirect

/** A validated OOP2 decode; [readings] is empty unless the sensor phase emits readings (spec 0008 item 19). */
class DecodedFram(val image: FramImage, val readings: List<DirectCgmEvent.MinuteReading>)
