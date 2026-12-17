package io.github.theprismsystem.romnibus.core

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import java.io.File
import java.util.Properties

/** A database in [file], created on first open, so a test can close it and open it again. */
fun fileDriver(file: File): SqlDriver =
    JdbcSqliteDriver("jdbc:sqlite:${file.path}", Properties(), RomnibusDatabase.Schema)
