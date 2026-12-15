package no.nav.tsm.modules.behandler.service

import no.nav.tsm.ktor.logger
import no.nav.tsm.modules.behandler.BehandlerRepo
import no.nav.tsm.modules.behandler.api.models.Suspenderingsgrunn
import no.nav.tsm.modules.behandler.api.models.SykmeldendeHelsepersonellKategori
import no.nav.tsm.modules.behandler.api.models.TsmBehandler
import no.nav.tsm.modules.behandler.api.models.TsmBehandlerKode
import no.nav.tsm.modules.behandler.api.models.TsmBehandlerTilleggskompetanse
import no.nav.tsm.modules.behandler.api.models.TsmGodkjenning
import no.nav.tsm.modules.behandler.api.models.TsmPeriode
import no.nav.tsm.modules.behandler.api.models.TsmSykmeldingsrettResponse
import no.nav.tsm.modules.behandler.hpr.HprClient
import no.nav.tsm.modules.behandler.models.Behandler
import no.nav.tsm.modules.behandler.models.getSuspensjoner
import no.nav.tsm.modules.behandler.models.isActive
import no.nav.tsm.modules.behandler.models.isActiveAndNotSuspended
import no.nav.tsm.modules.behandler.models.isSuspendert
import no.nav.tsm.modules.behandler.models.toNavn

class BehandlerService(private val behandlerRepo: BehandlerRepo, private val hprClient: HprClient) {

    private val log = logger()

    suspend fun getBehandlerByHpr(hprNummer: String): TsmBehandler? {
        val behandler = behandlerRepo.getBehandlerByHpr(hprNummer)?.toTsmBehandler()
        if (behandler != null) return behandler

        val updatedBehandler = hprClient.getBehandler(hprNummer)

        if (updatedBehandler == null) {
            log.info("Behandler $hprNummer does not exists in hpr")
            return null
        }

        if (updatedBehandler.person.nin == null) {
            log.info("hprNumber $hprNummer does not have an ident in hpr")
            return null
        }
        log.info("Updated behandler ${updatedBehandler.hprNummer}")
        behandlerRepo.save(updatedBehandler)
        return updatedBehandler.toTsmBehandler()
    }

    suspend fun getBehandlerByFnr(fnr: String): TsmBehandler? {
        return behandlerRepo.getBehandlerByFnr(fnr)?.toTsmBehandler()
    }

    private fun Behandler.toTsmBehandler(): TsmBehandler? {
        val nin = person.nin
        if (nin == null) {
            log.warn("Fant ikke ident for $hprNummer")
            return null
        }

        return TsmBehandler(
            hpr = hprNummer,
            ident = nin,
            navn = person.toNavn(),
            godkjenning =
                godkjenninger
                    .filter { it.isActiveAndNotSuspended() }
                    .map {
                        TsmGodkjenning(
                            autorisasjon =
                                TsmBehandlerKode(
                                    oid = it.autorisasjon.kodeverk.id.toInt(),
                                    verdi = it.autorisasjon.verdi,
                                ),
                            helsepersonellkategori =
                                TsmBehandlerKode(
                                    oid = it.helsepersonellkategori.kodeverk.id.toInt(),
                                    verdi = it.helsepersonellkategori.verdi,
                                ),
                            tilleggskompetanse =
                                it.tilleggskompetanser.map { tilleggskompetanse ->
                                    TsmBehandlerTilleggskompetanse(
                                        avsluttetStatus =
                                            TsmBehandlerKode(
                                                oid = tilleggskompetanse.type.kodeverk.id.toInt(),
                                                verdi = tilleggskompetanse.type.verdi,
                                            ),
                                        gyldig =
                                            TsmPeriode(
                                                fra = tilleggskompetanse.periode.fra,
                                                til = tilleggskompetanse.periode.til,
                                            ),
                                        type =
                                            TsmBehandlerKode(
                                                oid = tilleggskompetanse.type.kodeverk.id.toInt(),
                                                verdi = tilleggskompetanse.type.verdi,
                                            ),
                                    )
                                },
                        )
                    },
            suspendert = isSuspendert(),
        )
    }

    suspend fun sykmeldingsrett(hprNummer: String): TsmSykmeldingsrettResponse? {
        // TODO: hvis ikke finnes, hent fra hprClient
        val behandler = behandlerRepo.getBehandlerByHpr(hprNummer) ?: return null
        val allHprKategorier: List<String> =
            behandler.godkjenninger.filter { it.periode.isActive() }.map { it.helsepersonellkategori.verdi }
        val godkjente = SykmeldendeHelsepersonellKategori.entries.map { it.name }

        val relevantKategorier: List<SykmeldendeHelsepersonellKategori> =
            allHprKategorier
                .filter { kategori -> kategori in godkjente }
                .map { SykmeldendeHelsepersonellKategori.valueOf(it) }

        if (relevantKategorier.isEmpty()) {
            return TsmSykmeldingsrettResponse.HarIkkeSykmeldingsrett(
                helsepersonellkategori = allHprKategorier,
            )
        }

        behandler.getSuspensjoner()?.let { type ->
            return TsmSykmeldingsrettResponse.Suspendert(
                helsepersonellkategori = relevantKategorier,
                grunn =
                    type.map {
                        Suspenderingsgrunn(
                            kode = it.verdi,
                            tekst = it.navn,
                            system = "2.16.578.1.12.4.1.1.${it.kodeverk.id}",
                        )
                    },
            )
        }

        return TsmSykmeldingsrettResponse.HarSykmeldingsrett(helsepersonellkategori = relevantKategorier)
    }
}
