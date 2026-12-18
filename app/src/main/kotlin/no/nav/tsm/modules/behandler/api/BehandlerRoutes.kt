package no.nav.tsm.modules.behandler.api

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import io.ktor.http.*
import io.ktor.serialization.jackson3.*
import io.ktor.server.application.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.di.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import no.nav.tsm.ktor.auth.entra.entraBoth
import no.nav.tsm.ktor.auth.entra.obo.onBehalfOfUserMaybe
import no.nav.tsm.modules.behandler.api.models.TsmBehandler
import no.nav.tsm.modules.behandler.behandlerObjectMapper
import no.nav.tsm.modules.behandler.service.BehandlerService

@JsonTypeInfo(
    use = JsonTypeInfo.Id.NAME,
    property = "type",
)
@JsonSubTypes(
    JsonSubTypes.Type(value = BehandlerQuery.HprQuery::class, name = "HPR"),
    JsonSubTypes.Type(value = BehandlerQuery.FnrQuery::class, name = "FNR"),
)
sealed interface BehandlerQuery {
    enum class QueryType {
        HPR,
        FNR,
    }

    val id: String
    val type: QueryType

    data class FnrQuery(override val id: String) : BehandlerQuery {
        override val type = QueryType.FNR
    }

    data class HprQuery(override val id: String) : BehandlerQuery {
        override val type = QueryType.HPR
    }
}

fun Application.registerBehandlerRoutes() {
    val behandlerService: BehandlerService by dependencies

    routing {
        install(ContentNegotiation) {
            register(ContentType.Application.Json, JacksonConverter(behandlerObjectMapper))
        }
        entraBoth {
            route("/api/behandler") {
                get("/{hpr}/sykmeldingsrett") {
                    log.info("Henter sykmeldingsrett")
                    val hpr = call.request.pathVariables["hpr"] ?: return@get call.respond(HttpStatusCode.BadRequest)
                    val sykmeldingsrett =
                        behandlerService.sykmeldingsrett(hpr) ?: return@get call.respond(HttpStatusCode.NotFound)
                    call.respond(sykmeldingsrett)
                }
                post("/search") {
                    val query = call.receive<BehandlerQuery>()
                    when (val user = call.onBehalfOfUserMaybe()) {
                        null -> {}
                        else -> log.info("behalf-of-user for user ${user.email}")
                    }
                    val behandler: TsmBehandler? =
                        when (query) {
                            is BehandlerQuery.FnrQuery -> {
                                behandlerService.getBehandlerByFnr(query.id)
                            }
                            is BehandlerQuery.HprQuery -> {
                                behandlerService.getBehandlerByHpr(query.id)
                            }
                        }

                    if (behandler == null) {
                        log.warn("Behandler not found")
                        call.respond(HttpStatusCode.NotFound)
                    } else {
                        call.respond(behandler)
                    }
                }
            }
        }
    }
}
