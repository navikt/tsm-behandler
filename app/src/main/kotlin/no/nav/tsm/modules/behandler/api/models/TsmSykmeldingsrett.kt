package no.nav.tsm.modules.behandler.api.models

enum class TsmSykmeldingsrett {
    SYKMELDINGSRETT,
    IKKE_SYKMELDINGSRETT,
    SUSPENDERT,
}

sealed interface TsmSykmeldingsrettResponse {
    val type: TsmSykmeldingsrett

    data class HarSykmeldingsrett(
        val helsepersonellkategori: List<SykmeldendeHelsepersonellKategori>,
    ) : TsmSykmeldingsrettResponse {
        override val type = TsmSykmeldingsrett.SYKMELDINGSRETT
    }

    data class HarIkkeSykmeldingsrett(
        val helsepersonellkategori: List<String>,
    ) : TsmSykmeldingsrettResponse {
        override val type = TsmSykmeldingsrett.IKKE_SYKMELDINGSRETT
    }

    data class Suspendert(
        val helsepersonellkategori: List<SykmeldendeHelsepersonellKategori>,
        val grunn: List<Suspenderingsgrunn>,
    ) : TsmSykmeldingsrettResponse {
        override val type = TsmSykmeldingsrett.SUSPENDERT
    }
}

/** kodeverk: https://finnkode.helsedirektoratet.no/adm/collections/9060 */
enum class SykmeldendeHelsepersonellKategori(val navn: String) {
    LE("Lege"),
    TL("Tannlege"),
    KI("Kiropraktor"),
    MT("Manuellterapeut"),
}

data class Suspenderingsgrunn(
    val kode: String,
    val tekst: String,
    val system: String,
)
