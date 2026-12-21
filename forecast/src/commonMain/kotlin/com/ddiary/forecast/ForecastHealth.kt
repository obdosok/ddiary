package com.ddiary.forecast

/** Health of a forecast result; `STALE` means the newest reading is older than 20 minutes (module spec 0012). */
enum class ForecastHealth { OK, STALE, INSUFFICIENT_DATA }
