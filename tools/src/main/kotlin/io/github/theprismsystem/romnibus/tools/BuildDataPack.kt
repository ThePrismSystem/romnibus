package io.github.theprismsystem.romnibus.tools

import java.io.PrintStream
import java.nio.file.Path
import kotlin.system.exitProcess

private const val USAGE =
    "Usage: build-data-pack --libretro <dir> --retool <dir> --commit <sha> --retool-commit <sha> " +
        "--version <version> --out <dir>"
private const val MISSING_DATS = 1
private const val BAD_ARGUMENTS = 2
private val FLAGS = setOf("--libretro", "--retool", "--commit", "--retool-commit", "--version", "--out")

fun main(args: Array<String>) {
    exitProcess(runBuild(args, System.out, System.err))
}

/**
 * Builds a pack as [main] does, printing what no file had, and returns the exit status: 1 when anything is missing, so
 * a libretro-database or Retool checkout that moved or renamed a folder fails the weekly build instead of publishing a
 * partial pack.
 */
fun runBuild(
    args: Array<String>,
    out: PrintStream,
    err: PrintStream,
): Int {
    val flags = parseFlags(args)
    if (flags == null) {
        err.println(USAGE)
        return BAD_ARGUMENTS
    }
    val report =
        DataPackBuilder(
            Path.of(flags.getValue("--libretro")),
            Path.of(flags.getValue("--retool")),
            Path.of(flags.getValue("--out")),
        ).build(flags.getValue("--commit"), flags.getValue("--retool-commit"), flags.getValue("--version"))
    out.println("Missing:")
    report.missing.forEach(out::println)
    return if (report.missing.isEmpty()) 0 else MISSING_DATS
}

/** Each flag once with its value, or null when any is missing, unknown or has no value. */
private fun parseFlags(args: Array<String>): Map<String, String>? {
    if (args.size % 2 != 0) return null
    val flags = args.toList().chunked(2).associate { (flag, value) -> flag to value }
    return flags.takeIf { it.keys == FLAGS }
}
