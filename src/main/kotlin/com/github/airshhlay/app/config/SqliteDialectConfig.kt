package com.github.airshhlay.app.config

import org.springframework.data.jdbc.core.dialect.DialectResolver
import org.springframework.data.relational.core.dialect.Dialect
import org.springframework.data.relational.core.dialect.AnsiDialect
import org.springframework.jdbc.core.JdbcOperations
import java.util.*

import org.springframework.jdbc.core.ConnectionCallback // Add this import

class SqliteDialectProvider : DialectResolver.JdbcDialectProvider {
    override fun getDialect(operations: JdbcOperations): Optional<Dialect> {
        // Explicitly wrap the lambda in ConnectionCallback to resolve ambiguity
        val dialect = operations.execute(ConnectionCallback { connection ->
            val databaseName = connection.metaData.databaseProductName
            if (databaseName?.contains("SQLite", ignoreCase = true) == true) {
                AnsiDialect.INSTANCE
            } else {
                null
            }
        })
        return Optional.ofNullable(dialect)
    }
}