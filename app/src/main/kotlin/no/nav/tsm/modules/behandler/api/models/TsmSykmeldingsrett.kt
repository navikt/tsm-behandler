package no.nav.tsm.modules.behandler.api.models

sealed interface TsmSykmeldingsrett {

    data class HarSykmeldingsRett(
        val autorisasjon: Autorisasjon,
    ) : TsmSykmeldingsrett

    data class HarIkkeSykmeldingsRett(
        val autorisasjon: String,
        val grunn: Grunn,
    ) : TsmSykmeldingsrett
}

enum class Autorisasjon {
    LEGE,
    TANNLEGE,
    KIROPRAKTOR,
    MANUELLTERAPEUT,
}

enum class Grunn {
    MANGLENDE_AUTORISASJON,
    SUSPENDERT_NAV,
    SUSPENDERT_HELSE,
}
