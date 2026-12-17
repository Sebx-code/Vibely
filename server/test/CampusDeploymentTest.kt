package com.sebxcode.vibely.server

import com.sebxcode.vibely.server.config.configureSerialization
import com.sebxcode.vibely.server.integration.supabase.LocalSupabase
import com.sebxcode.vibely.server.repository.campusDatabaseConfig
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CampusDeploymentTest {
    private val projectRef = "jjrccndwxqgcvgwihtil"
    private val projectUrl = "https://$projectRef.supabase.co"
    private val publishableKey = "sb_publishable_test"
    private val secretKey = "sb_secret_test"

    @Test
    fun localListenerIgnoresRenderPort() {
        val env = mapOf("PORT" to "10000", "VIBELY_PORT" to "8084")::get
        val deployment = CampusDeployment.fromEnvironment(env)
        assertEquals("127.0.0.1", deployment.host)
        assertEquals(8084, deployment.port(env))
        assertEquals(8082, deployment.port { null })
    }

    @Test
    fun renderListenerUsesPortProvidedByRender() {
        val env = mapOf("VIBELY_DEPLOYMENT" to "render", "PORT" to "10000", "VIBELY_PORT" to "8084")::get
        val deployment = CampusDeployment.fromEnvironment(env)
        assertEquals("0.0.0.0", deployment.host)
        assertEquals(10000, deployment.port(env))
        assertFailsWith<IllegalArgumentException> { deployment.port { null } }
        assertFailsWith<IllegalArgumentException> { deployment.port { "65536" } }
        assertFailsWith<IllegalArgumentException> { CampusDeployment.fromEnvironment { "unknown" } }
    }

    @Test
    fun cloudSupabaseRequiresTrustedOriginAndKeyTypes() {
        val invalidOrigins = listOf(
            "http://$projectRef.supabase.co",
            "http://localhost:54321",
            "$projectUrl.attacker.test",
            "$projectUrl/auth/v1",
            "$projectUrl:8443",
        )
        for (origin in invalidOrigins) {
            assertFailsWith<IllegalArgumentException> { LocalSupabase(origin, publishableKey, secretKey, cloud = true) }
        }
        assertFailsWith<IllegalArgumentException> {
            LocalSupabase(projectUrl, publishableKey, "legacy-test-key", cloud = true)
        }
        assertFailsWith<IllegalArgumentException> {
            LocalSupabase(projectUrl, publishableKey, secretKey)
        }
    }

    @Test
    fun cloudDatabaseRequiresSessionPoolerVerifiedTlsAndDedicatedUser() {
        val root = Files.createTempFile("vibely-test-ca", ".crt")
        try {
            val url = "jdbc:postgresql://aws-0-eu-central-1.pooler.supabase.com:5432/postgres"
            val user = "vibely_backend.$projectRef"
            val config = campusDatabaseConfig(url, user, "test-password", projectRef, root)
            assertEquals("verify-full", config.dataSourceProperties.getProperty("sslmode"))
            assertEquals(root.toString(), config.dataSourceProperties.getProperty("sslrootcert"))
            assertEquals("disable", config.dataSourceProperties.getProperty("gssEncMode"))
            assertFailsWith<IllegalArgumentException> {
                campusDatabaseConfig(url.replace(":5432", ":6543"), user, "test-password", projectRef, root)
            }
            assertFailsWith<IllegalArgumentException> {
                campusDatabaseConfig("$url?sslmode=disable", user, "test-password", projectRef, root)
            }
            assertFailsWith<IllegalArgumentException> {
                campusDatabaseConfig(url, "postgres.$projectRef", "test-password", projectRef, root)
            }
            assertFailsWith<IllegalArgumentException> {
                campusDatabaseConfig(url, user, "test-password", projectRef)
            }
            assertFailsWith<IllegalArgumentException> {
                campusDatabaseConfig(url, user, "test-password")
            }
        } finally {
            Files.deleteIfExists(root)
        }
    }

    @Test
    fun localMobileConfigOnlyIncludesPublishableKey() = testApplication {
        val gateway = LocalSupabase("http://127.0.0.1:54321", publishableKey, secretKey)
        application {
            configureSerialization()
            routing { campusBootstrapRoutes(gateway) }
        }
        val config = client.get("/api/mobile-config")
        assertEquals(HttpStatusCode.OK, config.status)
        assertEquals(mapOf("publishableKey" to publishableKey),
            Json.parseToJsonElement(config.bodyAsText()).jsonObject.mapValues { it.value.jsonPrimitive.content })
    }

    @Test
    fun cloudMobileConfigIncludesPublicProjectUrl() = testApplication {
        val gateway = LocalSupabase("$projectUrl/", publishableKey, secretKey, cloud = true)
        application {
            configureSerialization()
            routing { campusBootstrapRoutes(gateway) }
        }
        assertEquals(HttpStatusCode.OK, client.get("/health").status)
        val config = client.get("/api/mobile-config")
        assertEquals(HttpStatusCode.OK, config.status)
        assertEquals(mapOf("publishableKey" to publishableKey, "supabaseUrl" to projectUrl),
            Json.parseToJsonElement(config.bodyAsText()).jsonObject.mapValues { it.value.jsonPrimitive.content })
    }
}
