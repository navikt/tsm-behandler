package no.nav.tsm.modules.behandler

import io.mockk.coEvery
import io.mockk.mockk
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import no.nav.tsm.modules.behandler.api.models.Suspenderingsgrunn
import no.nav.tsm.modules.behandler.api.models.SykmeldendeHelsepersonellKategori
import no.nav.tsm.modules.behandler.api.models.TsmSykmeldingsrettResponse
import no.nav.tsm.modules.behandler.hpr.HprClient
import no.nav.tsm.modules.behandler.models.AdministrativReaksjon
import no.nav.tsm.modules.behandler.models.Behandler
import no.nav.tsm.modules.behandler.models.Godkjenning
import no.nav.tsm.modules.behandler.models.Helsepersonellkategori
import no.nav.tsm.modules.behandler.models.Kodeverk
import no.nav.tsm.modules.behandler.models.Periode
import no.nav.tsm.modules.behandler.models.Person
import no.nav.tsm.modules.behandler.models.Type
import no.nav.tsm.modules.behandler.service.BehandlerService
import org.junit.Before
import org.junit.Test

class BehandlerServiceTest {

    private val hpr = "123456789"
    private val behandlerRepo = mockk<BehandlerRepo>()
    private val hprClient = mockk<HprClient>()
    private lateinit var service: BehandlerService

    @Before
    fun setup() {
        service = BehandlerService(behandlerRepo, hprClient)
    }

    @Test
    fun `behandler finnes ikke`() = runTest {
        coEvery { behandlerRepo.getBehandlerByHpr(hpr) } returns null

        assertNull(service.sykmeldingsrett(hpr))
    }

    @Test
    fun `behandler har ikke sykmeldingsrett`() = runTest {
        coEvery { behandlerRepo.getBehandlerByHpr(hpr) } returns
            behandler(
                godkjenninger =
                    listOf(
                        godkjenning(kategori = "JO"),
                        godkjenning(kategori = "OS"),
                    ),
            ) // jordmor og osteopat

        val result = service.sykmeldingsrett(hpr)

        assertIs<TsmSykmeldingsrettResponse.HarIkkeSykmeldingsrett>(result)
        assertEquals(listOf("JO", "OS"), result.helsepersonellkategori)
    }

    @Test
    fun `behandler med utlopt godkjenning har ikke sykmeldingsrett`() = runTest {
        coEvery { behandlerRepo.getBehandlerByHpr(hpr) } returns
            behandler(
                godkjenninger =
                    listOf(
                        godkjenning(
                            kategori = "LE",
                            periode = Periode(LocalDate.now().minusYears(2), LocalDate.now().minusYears(1)),
                        ),
                    ),
            )

        val result = service.sykmeldingsrett(hpr)

        assertIs<TsmSykmeldingsrettResponse.HarIkkeSykmeldingsrett>(result)
        assertEquals(emptyList(), result.helsepersonellkategori)
    }

    @Test
    fun `behandler er suspendert nav`() = runTest {
        val suspensjon =
            Type(
                navn = "Tap av retten til å praktisere for trygdens regning jf. § 25-6, 1. ledd",
                verdi = "5",
                kodeverk = Kodeverk(id = "7706", navn = "administrative_reaksjoner_i_hpr"),
            )
        coEvery { behandlerRepo.getBehandlerByHpr(hpr) } returns
            behandler(
                godkjenninger = listOf(godkjenning(kategori = "LE")),
                administrativeReaksjoner =
                    listOf(
                        AdministrativReaksjon(
                            type = suspensjon,
                            periode = Periode(LocalDate.now().minusDays(1), null),
                        ),
                    ),
            )

        val result = service.sykmeldingsrett(hpr)

        assertIs<TsmSykmeldingsrettResponse.Suspendert>(result)
        assertEquals(listOf(SykmeldendeHelsepersonellKategori.LE), result.helsepersonellkategori)
        assertEquals(
            listOf(
                Suspenderingsgrunn(
                    kode = "5",
                    tekst = "Tap av retten til å praktisere for trygdens regning jf. § 25-6, 1. ledd",
                    system = "2.16.578.1.12.4.1.1.7706",
                ),
            ),
            result.grunn,
        )
    }

    @Test
    fun `behandler er suspendert hpr`() = runTest {
        val suspensjon =
            Type(
                navn = "Full suspensjon",
                verdi = "1",
                kodeverk = Kodeverk(id = "7706", navn = "administrative_reaksjoner_i_hpr"),
            )
        coEvery { behandlerRepo.getBehandlerByHpr(hpr) } returns
            behandler(
                godkjenninger =
                    listOf(
                        godkjenning(
                            kategori = "LE",
                            administrativeReaksjoner =
                                listOf(
                                    AdministrativReaksjon(
                                        type = suspensjon,
                                        periode = Periode(LocalDate.now().minusDays(1), null),
                                    ),
                                ),
                        ),
                    ),
                administrativeReaksjoner = emptyList(),
            )

        val result = service.sykmeldingsrett(hpr)

        assertIs<TsmSykmeldingsrettResponse.Suspendert>(result)
        assertEquals(listOf(SykmeldendeHelsepersonellKategori.LE), result.helsepersonellkategori)
        assertEquals(
            listOf(Suspenderingsgrunn(kode = "1", tekst = "Full suspensjon", system = "2.16.578.1.12.4.1.1.7706")),
            result.grunn,
        )
    }

    @Test
    fun `behandler med utlopt suspensjon har sykmeldingsrett`() = runTest {
        val suspensjon =
            Type(
                navn = "Full suspensjon",
                verdi = "1",
                kodeverk = Kodeverk(id = "7706", navn = "administrative_reaksjoner_i_hpr"),
            )
        coEvery { behandlerRepo.getBehandlerByHpr(hpr) } returns
            behandler(
                godkjenninger = listOf(godkjenning(kategori = "LE")),
                administrativeReaksjoner =
                    listOf(
                        AdministrativReaksjon(
                            type = suspensjon,
                            periode = Periode(LocalDate.now().minusYears(1), LocalDate.now().minusDays(1)),
                        ),
                    ),
            )

        assertIs<TsmSykmeldingsrettResponse.HarSykmeldingsrett>(service.sykmeldingsrett(hpr))
    }

    @Test
    fun `behandler har sykmeldingsrett`() = runTest {
        coEvery { behandlerRepo.getBehandlerByHpr(hpr) } returns
            behandler(godkjenninger = listOf(godkjenning(kategori = "LE")))

        val result = service.sykmeldingsrett(hpr)

        assertIs<TsmSykmeldingsrettResponse.HarSykmeldingsrett>(result)
        assertEquals(listOf(SykmeldendeHelsepersonellKategori.LE), result.helsepersonellkategori)
    }

    private fun behandler(
        godkjenninger: List<Godkjenning> = emptyList(),
        administrativeReaksjoner: List<AdministrativReaksjon> = emptyList(),
    ) =
        Behandler(
            person = Person(nin = "", fornavn = "", mellomnavn = null, etternavn = ""),
            hprNummer = hpr,
            godkjenninger = godkjenninger,
            administrativeReaksjoner = administrativeReaksjoner,
            sistOppdatert = LocalDateTime.now(),
        )

    private fun godkjenning(
        kategori: String,
        periode: Periode = Periode(fra = LocalDate.now().minusYears(1), til = null),
        administrativeReaksjoner: List<AdministrativReaksjon> = emptyList(),
    ) =
        Godkjenning(
            helsepersonellkategori =
                Helsepersonellkategori(
                    navn = kategori,
                    verdi = kategori,
                    kodeverk = Kodeverk(id = "9060", navn = "kategori_helsepersonell"),
                ),
            autorisasjon =
                Type(
                    navn = "Autorisasjon",
                    verdi = "1",
                    kodeverk =
                        Kodeverk(
                            id = "7704",
                            navn = "helsepersonellregisterets_hpr_klassifikasjon_av_autorisasjoner",
                        ),
                ),
            periode = periode,
            rekvisisjonsretter = emptyList(),
            tilleggskompetanser = emptyList(),
            administrativeReaksjoner = administrativeReaksjoner,
        )
}
