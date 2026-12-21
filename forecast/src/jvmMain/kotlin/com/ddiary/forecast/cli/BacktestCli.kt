package com.ddiary.forecast.cli

import java.io.File
import java.io.IOException

private const val FAILURE_EXIT_CODE = 1

/**
 * Dev command: runs the forecast backtest on exported CSV files and writes aggregates only to a report file
 * (spec 0012 rule 10).
 */
object BacktestCli {
    @JvmStatic
    fun main(args: Array<String>) {
        // The report goes to a file, never to the console: the console is not a place for health aggregates.
        val outIndex = args.indexOf("--out")
        require(outIndex in 0 until args.lastIndex) { "--out <report file> is required" }
        val out = StringBuilder()
        val rest = args.filterIndexed { index, _ -> index != outIndex && index != outIndex + 1 }.toTypedArray()
        val code = run(rest, { File(it).readText() }, out)
        File(args[outIndex + 1]).writeText(out.toString())
        check(code == 0) { "the backtest failed; the reason is in the report file" }
    }

    /** Returns the exit code; [readText] reads a path, so tests pass strings instead of files. */
    fun run(args: Array<String>, readText: (String) -> String, out: Appendable): Int {
        val printer = ReportPrinter(out)
        return try {
            execute(CliArguments.parse(args), readText, printer)
            0
        } catch (e: CliUsageException) {
            printer.line("Error: ${e.message}")
            printer.line(CliArguments.USAGE)
            FAILURE_EXIT_CODE
        } catch (e: CsvFormatException) {
            printer.line("Error: ${e.message}")
            FAILURE_EXIT_CODE
        }
    }

    private fun execute(arguments: CliArguments, readText: (String) -> String, printer: ReportPrinter) {
        val readings = DiaryCsv.readings(nameOf(arguments.readingsPath), load(arguments.readingsPath, readText))
        val meals = DiaryCsv.meals(nameOf(arguments.mealsPath), load(arguments.mealsPath, readText))
        val doses = DiaryCsv.insulin(nameOf(arguments.insulinPath), load(arguments.insulinPath, readText))
        val built = CaseBuilder(readings, meals, doses, arguments.model).build(arguments.stepMinutes)
        BacktestRunner(printer).run(readings, built, arguments.settings, arguments.model)
    }

    private fun nameOf(path: String): String = path.substringAfterLast('/').substringAfterLast('\\')

    private fun load(path: String, readText: (String) -> String): String =
        try {
            readText(path)
        } catch (e: IOException) {
            throw CsvFormatException("${nameOf(path)}: cannot be read", e)
        }
}
