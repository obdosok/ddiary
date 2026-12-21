package com.ddiary.forecast.cli

private const val DEFAULT_TEST_DAYS = 14
private const val DEFAULT_LOW_MG_DL = 70.0
private const val DEFAULT_STEP_MINUTES = 15

/** The parsed command line; the three paths and the two model numbers are required, nothing points at real data. */
data class CliArguments(
    val readingsPath: String,
    val mealsPath: String,
    val insulinPath: String,
    val model: ManualModel,
    val settings: RunSettings,
    val stepMinutes: Int,
) {
    companion object {
        const val USAGE = "Usage: --readings <csv> --meals <csv> --insulin <csv> --isf <mg/dL per U> " +
            "--carb-factor <mg/dL per g> [--test-days $DEFAULT_TEST_DAYS] [--low ${DEFAULT_LOW_MG_DL.toInt()}] " +
            "[--step-min $DEFAULT_STEP_MINUTES] [--insulin-peak-min <min> --insulin-duration-min <min>] " +
            "(the command line also needs --out <report file>)"

        private val FLAGS = setOf(
            "readings", "meals", "insulin", "isf", "carb-factor", "test-days", "low", "step-min",
            "insulin-peak-min", "insulin-duration-min",
        )

        fun parse(args: Array<String>): CliArguments {
            val flags = flagsOf(args)
            return CliArguments(
                readingsPath = required(flags, "readings"),
                mealsPath = required(flags, "meals"),
                insulinPath = required(flags, "insulin"),
                model = model(flags),
                settings = RunSettings(
                    testDays = whole(flags, "test-days", DEFAULT_TEST_DAYS),
                    lowMgDl = number(flags, "low", DEFAULT_LOW_MG_DL),
                ),
                stepMinutes = whole(flags, "step-min", DEFAULT_STEP_MINUTES),
            )
        }

        private fun model(flags: Map<String, String>): ManualModel {
            val peak = optionalWhole(flags, "insulin-peak-min")
            val duration = optionalWhole(flags, "insulin-duration-min")
            if ((peak == null) != (duration == null)) {
                throw CliUsageException("--insulin-peak-min and --insulin-duration-min are given together")
            }
            if (peak != null && duration != null && peak * 2 >= duration) {
                throw CliUsageException("--insulin-peak-min must be below half of --insulin-duration-min")
            }
            return ManualModel(number(flags, "isf", null), number(flags, "carb-factor", null), peak, duration)
        }

        private fun flagsOf(args: Array<String>): Map<String, String> {
            val flags = mutableMapOf<String, String>()
            var index = 0
            while (index < args.size) {
                val name = args[index].removePrefix("--")
                val value = args.getOrNull(index + 1)
                val problem = when {
                    !args[index].startsWith("--") || name !in FLAGS -> "unknown argument"
                    value == null -> "--$name needs a value"
                    flags.put(name, value) != null -> "--$name given twice"
                    else -> null
                }
                if (problem != null) throw CliUsageException(problem)
                index += 2
            }
            return flags
        }

        private fun required(flags: Map<String, String>, name: String): String =
            flags[name] ?: throw CliUsageException("--$name is required")

        private fun number(flags: Map<String, String>, name: String, default: Double?): Double {
            val text = flags[name] ?: return default ?: throw CliUsageException("--$name is required")
            return text.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
                ?: throw CliUsageException("--$name must be a positive number")
        }

        private fun optionalWhole(flags: Map<String, String>, name: String): Int? =
            if (name in flags) whole(flags, name, 1) else null

        private fun whole(flags: Map<String, String>, name: String, default: Int): Int {
            val text = flags[name] ?: return default
            return text.toIntOrNull()?.takeIf { it >= 1 }
                ?: throw CliUsageException("--$name must be a whole number of at least 1")
        }
    }
}
