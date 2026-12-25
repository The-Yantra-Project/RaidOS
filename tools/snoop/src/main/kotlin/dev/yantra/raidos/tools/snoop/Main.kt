package dev.yantra.raidos.tools.snoop

import java.io.File
import kotlin.system.exitProcess

/**
 * Decodes an Android Bluetooth HCI snoop log with the SmartXonnect protocol.
 *
 * Args:
 *     args: Path to `btsnoop_hci.log`.
 */
fun main(args: Array<String>) {
    val path = args.firstOrNull() ?: run {
        System.err.println("usage: snoop <btsnoop_hci.log>")
        exitProcess(2)
    }
    val bytes = File(path).readBytes()
    println("Read ${bytes.size} bytes from $path; decoder not implemented yet.")
}
