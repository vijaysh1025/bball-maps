package dev.bballmaps.db

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import dev.bballmaps.Config
import org.flywaydb.core.Flyway
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import javax.sql.DataSource

object Db {
    val dataSource: DataSource by lazy {
        val ds = HikariDataSource(HikariConfig().apply {
            jdbcUrl = Config.db.jdbcUrl
            username = Config.db.user
            password = Config.db.password
            maximumPoolSize = Config.dbPoolSize
            connectionTimeout = 10_000
        })
        Flyway.configure().dataSource(ds).load().migrate()
        ds
    }

    fun <T> use(block: (Connection) -> T): T = dataSource.connection.use(block)

    fun <T> tx(block: (Connection) -> T): T = dataSource.connection.use { c ->
        c.autoCommit = false
        try {
            block(c).also { c.commit() }
        } catch (e: Throwable) {
            c.rollback()
            throw e
        }
    }
}

/** Binds params by position. Lists become SQL arrays (int4 or text). */
fun Connection.prepare(sql: String, params: List<Any?>): PreparedStatement {
    val st = prepareStatement(sql)
    params.forEachIndexed { i, p ->
        val idx = i + 1
        when (p) {
            null -> st.setObject(idx, null)
            is List<*> -> {
                val type = if (p.firstOrNull() is Int) "int4" else "text"
                st.setArray(idx, createArrayOf(type, p.toTypedArray()))
            }
            is java.time.LocalDate -> st.setObject(idx, p)
            is java.time.OffsetDateTime -> st.setObject(idx, p)
            else -> st.setObject(idx, p)
        }
    }
    return st
}

fun <T> Connection.query(sql: String, params: List<Any?> = emptyList(), map: (ResultSet) -> T): List<T> =
    prepare(sql, params).use { st ->
        st.executeQuery().use { rs ->
            val out = ArrayList<T>()
            while (rs.next()) out += map(rs)
            out
        }
    }

fun Connection.exec(sql: String, params: List<Any?> = emptyList()): Int =
    prepare(sql, params).use { it.executeUpdate() }

fun ResultSet.intOrNull(col: String): Int? = getInt(col).takeUnless { wasNull() }
