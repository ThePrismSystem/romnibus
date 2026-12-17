package io.github.theprismsystem.romnibus.core.jobs

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement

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
