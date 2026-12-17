package com.sebxcode.vibely.server.repository

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import java.nio.file.Files
import java.nio.file.Path
import java.sql.*
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.exception.*

internal fun campusDatabaseConfig(
    url: String,
    user: String,
    password: String,
    projectRef: String? = null,
    rootCertificate: Path? = null,
): HikariConfig {
    val certificate = if (projectRef == null) {
        require(url.matches(Regex("jdbc:postgresql://(localhost|127[.]0[.]0[.]1):[0-9]{1,5}/postgres")))
        null
    } else {
        require(url.matches(Regex("jdbc:postgresql://[a-z0-9][a-z0-9-]*[.]pooler[.]supabase[.]com:5432/postgres"))) {
            "VIBELY_DB_URL doit indiquer le Session pooler Supabase sur le port 5432."
        }
        require(user == "vibely_backend.$projectRef") { "VIBELY_DB_USER doit indiquer le rôle dédié au projet." }
        requireNotNull(rootCertificate?.takeIf { Files.isRegularFile(it) && Files.isReadable(it) }) {
            "VIBELY_DB_ROOT_CERT doit indiquer un fichier de certificat CA lisible."
        }
    }
    return HikariConfig().apply {
        jdbcUrl = url
        username = user
        this.password = password
        maximumPoolSize = 5
        minimumIdle = 1
        connectionTimeout = 5000
        if (certificate != null) {
            addDataSourceProperty("sslmode", "verify-full")
            addDataSourceProperty("sslrootcert", certificate.toString())
            addDataSourceProperty("gssEncMode", "disable")
        }
    }
}

internal class CampusDatabase private constructor(config: HikariConfig) : AutoCloseable {
    constructor(url: String, user: String, password: String) : this(campusDatabaseConfig(url, user, password))

    companion object {
        fun forSupabase(url: String, user: String, password: String, projectRef: String, rootCertificate: Path) =
            CampusDatabase(campusDatabaseConfig(url, user, password, projectRef, rootCertificate))
    }

    private val pool = HikariDataSource(config)
    override fun close() = pool.close()
    suspend fun <T> tx(actor: UUID, block: CampusQueries.() -> T): T = withContext(Dispatchers.IO) {
        try {
            pool.connection.use { db ->
                db.autoCommit = false
                try {
                    db.createStatement().use { it.execute("set local role vibely_api")
                        it.execute("set local statement_timeout='5s'") }
                    val result = CampusQueries(db, actor).block()
                    db.commit()
                    result
                } catch (e: Throwable) {
                    db.rollback()
                    throw e
                }
            }
        } catch (e: SQLException) {
            when(e.sqlState) {
                "23505","40001","40P01" -> throw ConflictException("Actualisez avant de réessayer.")
                "23514","23502","22001" -> throw ValidationException("Valeurs invalides.")
                "23503" -> throw ResourceNotFoundException("Élément introuvable.")
                else -> throw ExternalServiceException("Base indisponible.")
            }
        }
    }
}

internal class CampusQueries(private val db: Connection, val uid: UUID) {
    private fun statement(sql: String, args: Array<out Any?>) = db.prepareStatement(sql).apply {
        args.forEachIndexed { index, arg -> setObject(index + 1, arg) }
    }
    fun write(sql: String, vararg args: Any?) = statement(sql,args).use { it.executeUpdate() }
    fun <T> rows(sql: String, vararg args: Any?, map: ResultSet.() -> T): List<T> =
        statement(sql,args).use { query -> query.executeQuery().use { rs -> buildList {
            while (rs.next()) add(rs.map())
        } } }
    fun value(sql: String, vararg args: Any?) = rows(sql,*args) { getString(1) }.firstOrNull()
    fun state(user: UUID = uid) = value("select private.age_state(?)",user)
    fun profileState() = value("select private.age_state(id) from private.profiles where id=?",uid)
    fun reviewer() = value("select user_id from private.reviewers where user_id=?",uid) != null
    fun member(circle: UUID) = value("select role from private.circle_members where circle_id=? and user_id=? for share",circle,uid)
    fun visible(other: UUID) = value("select id from private.profiles where id=? and active and private.connected(?,id) and private.age_state(id)='VERIFIED'",other,uid) != null
}
