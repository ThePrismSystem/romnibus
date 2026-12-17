package io.github.theprismsystem.romnibus.core.jobs

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import io.github.theprismsystem.romnibus.core.storage.Entry
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.channels.SeekableByteChannel

/** Counts operations and runs [action] on the [at]-th one. */
class Fault(
    private val at: Int,
    private val action: () -> Unit,
) {
    var count = 0
        private set

    fun tick() {
        count++
        if (count == at) action()
    }
}

/** Stands in for Android killing the process: nothing after it runs, and nothing catches it. */
class SimulatedKill : Error("simulated kill")

/** Ticks [fault] before every statement that writes. */
class FaultySqlDriver(
    private val delegate: SqlDriver,
    private val fault: Fault,
) : SqlDriver by delegate {
    override fun execute(
        identifier: Int?,
        sql: String,
        parameters: Int,
        binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<Long> {
        fault.tick()
        return delegate.execute(identifier, sql, parameters, binders)
    }
}

/** Ticks [calls] before every storage call and [writes] before every write to a stream it opened. */
class FaultyStorage(
    private val delegate: Storage,
    private val calls: Fault,
    private val writes: Fault = calls,
) : Storage {
    override fun list(dir: Ref): List<Entry> = tick { delegate.list(dir) }

    override fun stat(ref: Ref): Entry? = tick { delegate.stat(ref) }

    override fun child(
        dir: Ref,
        name: String,
    ): Ref? = tick { delegate.child(dir, name) }

    override fun openRead(ref: Ref): InputStream = tick { delegate.openRead(ref) }

    override fun openChannel(ref: Ref): SeekableByteChannel = tick { delegate.openChannel(ref) }

    override fun openWrite(ref: Ref): OutputStream = tick { TickingOutputStream(delegate.openWrite(ref), writes) }

    override fun create(
        dir: Ref,
        name: String,
    ): Ref = tick { delegate.create(dir, name) }

    override fun createDirectory(
        dir: Ref,
        name: String,
    ): Ref = tick { delegate.createDirectory(dir, name) }

    override fun rename(
        dir: Ref,
        name: String,
        newName: String,
    ): Ref = tick { delegate.rename(dir, name, newName) }

    override fun move(
        fromDir: Ref,
        name: String,
        toDir: Ref,
    ): Ref = tick { delegate.move(fromDir, name, toDir) }

    override fun delete(
        dir: Ref,
        name: String,
    ): Boolean = tick { delegate.delete(dir, name) }

    override fun volumeId(ref: Ref): String = delegate.volumeId(ref)

    override fun freeBytes(dir: Ref): Long? = delegate.freeBytes(dir)

    private fun <T> tick(call: () -> T): T {
        calls.tick()
        return call()
    }
}

private class TickingOutputStream(
    out: OutputStream,
    private val writes: Fault,
) : FilterOutputStream(out) {
    override fun write(b: Int) {
        writes.tick()
        out.write(b)
    }

    override fun write(
        b: ByteArray,
        off: Int,
        len: Int,
    ) {
        writes.tick()
        out.write(b, off, len)
    }
}

/** A fault that never fires. */
fun never() = Fault(0) {}
