package no.nav.klage.oppgave.service

import no.nav.klage.kodeverk.AzureGroup
import no.nav.klage.kodeverk.Fagsystem
import no.nav.klage.kodeverk.Type
import no.nav.klage.kodeverk.klageenhetToYtelser
import no.nav.klage.kodeverk.ytelse.Ytelse
import no.nav.klage.oppgave.api.view.MedunderskrivereForYtelse
import no.nav.klage.oppgave.api.view.Saksbehandler
import no.nav.klage.oppgave.api.view.Saksbehandlere
import no.nav.klage.oppgave.api.view.Signature
import no.nav.klage.oppgave.clients.klagelookup.KlageLookupGateway
import no.nav.klage.oppgave.clients.klagelookup.Sak
import no.nav.klage.oppgave.domain.saksbehandler.EnhetMedLovligeYtelser
import no.nav.klage.oppgave.domain.saksbehandler.EnheterMedLovligeYtelser
import no.nav.klage.oppgave.domain.saksbehandler.SaksbehandlerEnhet
import no.nav.klage.oppgave.domain.saksbehandler.SaksbehandlerInfo
import no.nav.klage.oppgave.domain.saksbehandler.SaksbehandlerInnstillinger
import no.nav.klage.oppgave.domain.saksbehandler.SaksbehandlerName
import no.nav.klage.oppgave.util.generateShortNameOrNull
import no.nav.klage.oppgave.util.getLogger
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

@Service
@Transactional
class SaksbehandlerService(
    private val innstillingerService: InnstillingerService,
    private val tilgangService: TilgangService,
    private val saksbehandlerAccessService: SaksbehandlerAccessService,
    private val klageLookupGateway: KlageLookupGateway,
    @Value($$"#{T(java.time.LocalDate).parse('${ANKETEAM_REQUIRED_FROM_DATE}')}")
    private val anketeamRequiredFromDate: LocalDate,
) {
    companion object {
        @Suppress("JAVA_CLASS_ON_COMPANION")
        private val logger = getLogger(javaClass.enclosingClass)

        const val ANKETEAM_ROLE = "ANKETEAM"

        private val typesAlwaysRequiringAnketeam =
            setOf(
                Type.ANKE_ETTER_2027,
                Type.ANKE_I_TRYGDERETTEN_ETTER_2027,
                Type.BEGJAERING_OM_GJENOPPTAK_ETTER_2027,
                Type.BEGJAERING_OM_GJENOPPTAK_I_TRYGDERETTEN_ETTER_2027,
            )

        private val typesRequiringAnketeamFromDate =
            setOf(
                Type.ANKE_FOER_2027,
                Type.ANKE_I_TRYGDERETTEN_FOER_2027,
                Type.BEGJAERING_OM_GJENOPPTAK_FOER_2027,
                Type.BEGJAERING_OM_GJENOPPTAK_I_TRYGDERETTEN_FOER_2027,
                Type.BEHANDLING_ETTER_TRYGDERETTEN_OPPHEVET,
            )
    }

    fun getDataOmSaksbehandler(navIdent: String): SaksbehandlerInfo {
        val enhetMedYtelserForSaksbehandler = getEnhetMedYtelserForSaksbehandler(navIdent = navIdent)
        val assignedYtelser = saksbehandlerAccessService.getSaksbehandlerAssignedYtelseSet(navIdent)

        val saksbehandlerInnstillinger =
            innstillingerService.findSaksbehandlerInnstillinger(
                ident = navIdent,
            )

        val enheterMedYtelserForSaksbehandler = getEnheterMedYtelserForSaksbehandler(navIdent = navIdent)

        val azureRoller = klageLookupGateway.getGroupsForGivenNavIdent(navIdent = navIdent).groups.map { it.id }
        val roller =
            if (saksbehandlerAccessService.isAnketeam(navIdent)) {
                (azureRoller + ANKETEAM_ROLE).toMutableList()
            } else {
                azureRoller.toMutableList()
            }

        return SaksbehandlerInfo(
            navIdent = navIdent,
            navn = klageLookupGateway.getUserInfoForGivenNavIdent(navIdent = navIdent).sammensattNavn,
            roller = roller,
            enheter = enheterMedYtelserForSaksbehandler,
            ansattEnhet = enhetMedYtelserForSaksbehandler,
            saksbehandlerInnstillinger = saksbehandlerInnstillinger,
            tildelteYtelser = assignedYtelser,
        )
    }

    fun getMedunderskrivere(
        ident: String,
        ytelse: Ytelse,
        fnr: String,
        sakId: String?,
        fagsystem: Fagsystem,
        type: Type?,
    ): MedunderskrivereForYtelse =
        MedunderskrivereForYtelse(
            ytelse = ytelse.id,
            medunderskrivere =
                getPossibleSaksbehandlere(
                    fnr = fnr,
                    saksbehandlerIdentList =
                        getSaksbehandlerIdentsForYtelseAndAnketeamSpecification(
                            ytelse = ytelse,
                            requireAnketeam = type != null && anketeamIsRequired(type),
                        ),
                    isSearchingMedunderskriverOrRol = true,
                    sakId = sakId,
                    ytelse = ytelse,
                    fagsystem = fagsystem,
                    requestsROLs = false,
                ).filter { it.navIdent != ident }
                    .sortedBy { it.navn },
        )

    fun getSaksbehandlere(
        fnr: String,
        ytelse: Ytelse,
        sakId: String?,
        fagsystem: Fagsystem,
        type: Type?,
    ): Saksbehandlere =
        Saksbehandlere(
            saksbehandlere =
                getPossibleSaksbehandlere(
                    fnr = fnr,
                    saksbehandlerIdentList =
                        getSaksbehandlerIdentsForYtelseAndAnketeamSpecification(
                            ytelse = ytelse,
                            requireAnketeam = type != null && anketeamIsRequired(type),
                        ),
                    sakId = sakId,
                    ytelse = ytelse,
                    fagsystem = fagsystem,
                    requestsROLs = false,
                ).sortedBy { it.navn },
        )

    fun getSaksbehandlereForBruker(
        fnr: String,
        ytelse: Ytelse,
        type: Type,
    ): Saksbehandlere =
        Saksbehandlere(
            saksbehandlere =
                getPossibleSaksbehandlere(
                    fnr = fnr,
                    saksbehandlerIdentList =
                        getSaksbehandlerIdentsForYtelseAndAnketeamSpecification(
                            ytelse = ytelse,
                            requireAnketeam = anketeamIsRequired(type = type),
                        ),
                    ytelse = ytelse,
                    sakId = null,
                    fagsystem = null,
                    requestsROLs = false,
                ).sortedBy { it.navn },
        )

    fun getROLList(
        fnr: String,
        ytelse: Ytelse,
        sakId: String?,
        fagsystem: Fagsystem,
    ): Saksbehandlere =
        Saksbehandlere(
            saksbehandlere =
                getPossibleSaksbehandlere(
                    fnr = fnr,
                    saksbehandlerIdentList = getROLIdents(),
                    isSearchingMedunderskriverOrRol = true,
                    sakId = sakId,
                    ytelse = ytelse,
                    fagsystem = fagsystem,
                    requestsROLs = true,
                ).sortedBy { it.navn },
        )

    private fun getPossibleSaksbehandlere(
        fnr: String,
        saksbehandlerIdentList: List<String>,
        isSearchingMedunderskriverOrRol: Boolean = false,
        ytelse: Ytelse,
        sakId: String?,
        fagsystem: Fagsystem?,
        requestsROLs: Boolean,
    ): Set<Saksbehandler> {
        val persongalleri =
            if (sakId != null && fagsystem == Fagsystem.FS36) {
                klageLookupGateway
                    .getPersongalleri(
                        sak =
                            Sak(
                                sakId = sakId,
                                ytelse = ytelse,
                                fagsystem = fagsystem,
                            ),
                    ).toSet() + fnr
            } else {
                setOf(fnr)
            }

        val personInfoList =
            persongalleri.map {
                klageLookupGateway.getPerson(fnr = it)
            }
        val harBeskyttelsesbehovFortrolig = personInfoList.any { it.personIsFortrolig() }
        val harBeskyttelsesbehovStrengtFortrolig = personInfoList.any { it.personIsStrengtFortrolig() }

        if (isSearchingMedunderskriverOrRol && harBeskyttelsesbehovStrengtFortrolig) {
            // Kode 6 skal ikke ha medunderskrivere, og skal ikke kunne tildeles av andre.
            return emptySet()
        }
        if (isSearchingMedunderskriverOrRol && harBeskyttelsesbehovFortrolig) {
            // Kode 7 skal ikke ha medunderskrivere, og skal ikke kunne tildeles av andre.
            return emptySet()
        }

        val saksbehandlerGroups = klageLookupGateway.getUserGroupsBatched(navIdentList = saksbehandlerIdentList)

        val identsInGroup =
            saksbehandlerIdentList
                .filter { currentNavIdent ->
                    saksbehandlerGroups
                        .find {
                            it.navIdent == currentNavIdent
                        }?.groupIds
                        ?.contains(if (requestsROLs) AzureGroup.KABAL_ROL.id else AzureGroup.KABAL_SAKSBEHANDLING.id)
                        ?: false
                }

        // Must have access to every person in persongalleri. One batched call per person.
        val identsWithAccess =
            persongalleri.fold(identsInGroup) { remainingIdents, currentFnr ->
                if (remainingIdents.isEmpty()) {
                    remainingIdents
                } else {
                    val withAccess =
                        tilgangService.getNavIdentsWithAccessToPerson(
                            fnr = currentFnr,
                            navIdentList = remainingIdents,
                        )
                    remainingIdents.filter { it in withAccess }
                }
            }

        if (identsWithAccess.isEmpty()) {
            return emptySet()
        }

        // Idents not found by klage-lookup are returned as misses and left out of the result.
        val userInfoByIdent =
            klageLookupGateway
                .getUserInfoForNavIdentList(navIdentList = identsWithAccess)
                .associateBy { it.navIdent }

        return identsWithAccess
            .mapNotNull { navIdent ->
                userInfoByIdent[navIdent]?.let { userInfo ->
                    Saksbehandler(
                        navIdent = navIdent,
                        navn = userInfo.sammensattNavn,
                        ansattEnhetId = userInfo.enhet.enhetId,
                    )
                }
            }.toSet()
    }

    fun getSignature(navIdent: String): Signature {
        val innstillinger = innstillingerService.findSaksbehandlerInnstillinger(ident = navIdent)

        val name =
            try {
                getNameForIdent(navIdent = navIdent)
            } catch (e: Exception) {
                return Signature(
                    longName = "$navIdent - Ugyldig ident",
                    generatedShortName = "$navIdent - Ugyldig ident",
                    customLongName = "$navIdent - Ugyldig ident",
                    customShortName = "$navIdent - Ugyldig ident",
                    customJobTitle = null,
                    anonymous = false,
                )
            }

        return Signature(
            longName = name.fornavn + " " + name.etternavn,
            generatedShortName = generateShortNameOrNull(fornavn = name.fornavn, etternavn = name.etternavn),
            customLongName = innstillinger.longName,
            customShortName = innstillinger.shortName,
            customJobTitle = if (saksbehandlerIsROL(navIdent)) "rådgivende overlege" else innstillinger.jobTitle,
            anonymous = innstillinger.anonymous,
        )
    }

    private fun saksbehandlerIsROL(navIdent: String): Boolean {
        val roleList = klageLookupGateway.getGroupsForGivenNavIdent(navIdent = navIdent)
        return roleList.groups.contains(AzureGroup.KABAL_ROL)
    }

    private fun getSaksbehandlerIdentsForYtelseAndAnketeamSpecification(
        ytelse: Ytelse,
        requireAnketeam: Boolean,
    ): List<String> {
        logger.debug("Getting saksbehandlere for ytelse {}", ytelse)
        val results = saksbehandlerAccessService.getAllSaksbehandlerAccessesForYtelse(ytelse)
        return results
            .filter {
                !requireAnketeam || it.anketeam
            }.map {
                it.saksbehandlerIdent
            }
    }

    private fun getROLIdents(): List<String> {
        logger.debug("Getting ROL list")
        return klageLookupGateway.getUsersInGroup(AzureGroup.KABAL_ROL).map { it.navIdent }
    }

    private fun getNameForIdent(navIdent: String): SaksbehandlerName {
        val saksbehandlerPersonligInfo = klageLookupGateway.getUserInfoForGivenNavIdent(navIdent)
        return SaksbehandlerName(
            fornavn = saksbehandlerPersonligInfo.fornavn,
            etternavn = saksbehandlerPersonligInfo.etternavn,
            sammensattNavn = saksbehandlerPersonligInfo.sammensattNavn,
        )
    }

    private fun getEnhetMedYtelserForSaksbehandler(navIdent: String): EnhetMedLovligeYtelser =
        klageLookupGateway.getUserInfoForGivenNavIdent(navIdent = navIdent).enhet.let { saksbehandlerEnhet ->
            EnhetMedLovligeYtelser(
                enhet = saksbehandlerEnhet,
                ytelser = getYtelserForEnhet(enhet = saksbehandlerEnhet),
            )
        }

    private fun getYtelserForEnhet(enhet: SaksbehandlerEnhet): List<Ytelse> =
        klageenhetToYtelser.filter { it.key.navn == enhet.enhetId }.flatMap { it.value }

    private fun getEnheterMedYtelserForSaksbehandler(navIdent: String): EnheterMedLovligeYtelser =
        listOf(klageLookupGateway.getUserInfoForGivenNavIdent(navIdent = navIdent).enhet).berikMedYtelser()

    private fun List<SaksbehandlerEnhet>.berikMedYtelser(): EnheterMedLovligeYtelser =
        EnheterMedLovligeYtelser(
            this.map {
                EnhetMedLovligeYtelser(
                    enhet = it,
                    ytelser = getYtelserForEnhet(it),
                )
            },
        )

    fun storeInnstillingerButKeepSignature(
        navIdent: String,
        newSaksbehandlerInnstillinger: SaksbehandlerInnstillinger,
    ): SaksbehandlerInnstillinger =
        innstillingerService.storeInnstillingerButKeepSignature(
            navIdent = navIdent,
            newSaksbehandlerInnstillinger = newSaksbehandlerInnstillinger,
            assignedYtelseSet = saksbehandlerAccessService.getSaksbehandlerAssignedYtelseSet(navIdent),
        )

    private fun anketeamIsRequired(type: Type): Boolean =
        when (type) {
            in typesAlwaysRequiringAnketeam -> true
            in typesRequiringAnketeamFromDate -> LocalDate.now() >= anketeamRequiredFromDate
            else -> false
        }
}
