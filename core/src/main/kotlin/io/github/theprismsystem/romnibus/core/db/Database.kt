package io.github.theprismsystem.romnibus.core.db

import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.db.SqlDriver

fun openDatabase(driver: SqlDriver): RomnibusDatabase =
    RomnibusDatabase(
        driver,
        jobAdapter = Job.Adapter(stateAdapter = EnumColumnAdapter()),
        stepAdapter = Step.Adapter(stateAdapter = EnumColumnAdapter()),
        datAdapter = Dat.Adapter(sourceAdapter = EnumColumnAdapter(), stateAdapter = EnumColumnAdapter()),
    )
