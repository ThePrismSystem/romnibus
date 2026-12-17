package io.github.theprismsystem.romnibus.core.db

import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.db.SqlDriver

fun openDatabase(driver: SqlDriver): RomnibusDatabase =
    RomnibusDatabase(
        driver,
        jobAdapter = Job.Adapter(stateAdapter = EnumColumnAdapter()),
        stepAdapter = Step.Adapter(stateAdapter = EnumColumnAdapter()),
        datAdapter = Dat.Adapter(sourceAdapter = EnumColumnAdapter(), stateAdapter = EnumColumnAdapter()),
        library_fileAdapter =
            Library_file.Adapter(
                kindAdapter = EnumColumnAdapter(),
                containerAdapter = EnumColumnAdapter(),
            ),
        file_identityAdapter =
            File_identity.Adapter(kindAdapter = EnumColumnAdapter(), misfile_reasonAdapter = EnumColumnAdapter()),
    )
