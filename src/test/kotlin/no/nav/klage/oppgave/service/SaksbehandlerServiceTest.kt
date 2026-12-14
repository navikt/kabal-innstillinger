package no.nav.klage.oppgave.service

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import no.nav.klage.kodeverk.AzureGroup
import no.nav.klage.kodeverk.Fagsystem
import no.nav.klage.kodeverk.Type
import no.nav.klage.kodeverk.ytelse.Ytelse
import no.nav.klage.oppgave.api.view.Saksbehandler
import no.nav.klage.oppgave.clients.klagelookup.BatchedGroupsHitResponse
import no.nav.klage.oppgave.clients.klagelookup.KlageLookupGateway
import no.nav.klage.oppgave.clients.klagelookup.PersonResponse
import no.nav.klage.oppgave.clients.klagelookup.UserResponse
import no.nav.klage.oppgave.domain.saksbehandler.SaksbehandlerEnhet
import no.nav.klage.oppgave.domain.saksbehandler.SaksbehandlerGroups
import no.nav.klage.oppgave.domain.saksbehandler.SaksbehandlerInnstillinger
import no.nav.klage.oppgave.domain.saksbehandler.SaksbehandlerName
import no.nav.klage.oppgave.domain.saksbehandler.SaksbehandlerPersonligInfo
import no.nav.klage.oppgave.domain.saksbehandler.entities.SaksbehandlerAccess
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.time.LocalDate

class SaksbehandlerServiceTest {
    private val innstillingerService: InnstillingerService = mockk()
    private val klageLookupGateway: KlageLookupGateway = mockk()
    private val tilgangService: TilgangService = mockk()
    private val saksbehandlerAccessService: SaksbehandlerAccessService = mockk()

    private val saksbehandlerIdent1 = "SAKSBEHANDLER_IDENT_1"
    private val saksbehandlerName1 =
        SaksbehandlerName(
            fornavn = "fornavn1",
            etternavn = "etternavn1",
            sammensattNavn = "sammensattNavn1",
        )

    private val saksbehandler1PersonligInfo =
        SaksbehandlerPersonligInfo(
            navIdent = saksbehandlerIdent1,
            fornavn = "fornavn1",
            etternavn = "etternavn1",
            sammensattNavn = "sammensattNavn1",
            enhet = SaksbehandlerEnhet(enhetId = "saksbehandlerEnhetId", navn = ""),
        )

    private val saksbehandler1 =
        Saksbehandler(
            navIdent = saksbehandlerIdent1,
            navn = saksbehandlerName1.sammensattNavn,
            ansattEnhetId = "saksbehandlerEnhetId",
        )

    private val saksbehandlerIdent2 = "SAKSBEHANDLER_IDENT_2"
    private val saksbehandlerName2 =
        SaksbehandlerName(
            fornavn = "fornavn2",
            etternavn = "etternavn2",
            sammensattNavn = "sammensattNavn2",
        )

    private val saksbehandler2PersonligInfo =
        SaksbehandlerPersonligInfo(
            navIdent = saksbehandlerIdent2,
            fornavn = "fornavn2",
            etternavn = "etternavn2",
            sammensattNavn = "sammensattNavn2",
            enhet = SaksbehandlerEnhet(enhetId = "saksbehandlerEnhetId", navn = ""),
        )

    private val saksbehandler2 =
        Saksbehandler(
            navIdent = saksbehandlerIdent2,
            navn = saksbehandlerName2.sammensattNavn,
            ansattEnhetId = "saksbehandlerEnhetId",
        )

    private val fnr = "FNR"

    private val today = LocalDate.now()

    private fun saksbehandlerServiceWithAnketeamRequiredFrom(date: LocalDate): SaksbehandlerService =
        SaksbehandlerService(
            innstillingerService = innstillingerService,
            klageLookupGateway = klageLookupGateway,
            tilgangService = tilgangService,
            saksbehandlerAccessService = saksbehandlerAccessService,
            anketeamRequiredFromDate = date,
        )

    private val saksbehandlerService = saksbehandlerServiceWithAnketeamRequiredFrom(today)

    private val person =
        PersonResponse(
            foedselsnr = fnr,
            fornavn = "fornavn",
            mellomnavn = null,
            etternavn = "etternavn",
            sammensattNavn = "fornavn etternavn",
            kjoenn = "M",
            doed = null,
            strengtFortrolig = false,
            strengtFortroligUtland = false,
            fortrolig = false,
            egenAnsatt = false,
            vergemaalEllerFremtidsfullmakt = false,
            sikkerhetstiltak = null,
        )

    private val personStrengtFortrolig =
        PersonResponse(
            foedselsnr = fnr,
            fornavn = "fornavn",
            mellomnavn = null,
            etternavn = "etternavn",
            sammensattNavn = "fornavn etternavn",
            kjoenn = "M",
            doed = null,
            strengtFortrolig = true,
            strengtFortroligUtland = false,
            fortrolig = false,
            egenAnsatt = false,
            vergemaalEllerFremtidsfullmakt = false,
            sikkerhetstiltak = null,
        )

    private val personFortrolig =
        PersonResponse(
            foedselsnr = fnr,
            fornavn = "fornavn",
            mellomnavn = null,
            etternavn = "etternavn",
            sammensattNavn = "fornavn etternavn",
            kjoenn = "M",
            doed = null,
            strengtFortrolig = false,
            strengtFortroligUtland = false,
            fortrolig = true,
            egenAnsatt = false,
            vergemaalEllerFremtidsfullmakt = false,
            sikkerhetstiltak = null,
        )

    private fun grantAccessToAll() {
        every { tilgangService.getNavIdentsWithAccessToPerson(fnr = any(), navIdentList = any()) } answers {
            secondArg<List<String>>().toSet()
        }
    }

    private fun batchedGroupsForSaksbehandlere(vararg navIdents: String): List<BatchedGroupsHitResponse> =
        navIdents.map {
            BatchedGroupsHitResponse(
                navIdent = it,
                groupIds = listOf(AzureGroup.KABAL_SAKSBEHANDLING.id),
            )
        }

    private fun batchedGroupsForROLs(vararg navIdents: String): List<BatchedGroupsHitResponse> =
        navIdents.map {
            BatchedGroupsHitResponse(
                navIdent = it,
                groupIds = listOf(AzureGroup.KABAL_ROL.id),
            )
        }

    @Test
    fun `getSaksbehandlere inneholder relevante saksbehandlere for ytelse og fnr`() {
        every { klageLookupGateway.getPerson(any()) }.returns(person)
        every { klageLookupGateway.getUserGroupsBatched(listOf(saksbehandlerIdent1, saksbehandlerIdent2)) } returns
            batchedGroupsForSaksbehandlere(saksbehandlerIdent1, saksbehandlerIdent2)
        grantAccessToAll()
        every { saksbehandlerAccessService.getAllSaksbehandlerAccessesForYtelse(Ytelse.AAP_AAP) }.returns(
            listOf(
                SaksbehandlerAccess(
                    saksbehandlerIdent = saksbehandlerIdent1,
                    modifiedBy = "",
                    anketeam = false,
                ),
                SaksbehandlerAccess(
                    saksbehandlerIdent = saksbehandlerIdent2,
                    modifiedBy = "",
                    anketeam = false,
                ),
            ),
        )
        every { klageLookupGateway.getUserInfoForNavIdentList(listOf(saksbehandlerIdent1, saksbehandlerIdent2)) } returns
            listOf(saksbehandler1PersonligInfo, saksbehandler2PersonligInfo)

        val result =
            saksbehandlerService.getSaksbehandlere(
                fnr = fnr,
                ytelse = Ytelse.AAP_AAP,
                sakId = "abc",
                fagsystem = Fagsystem.AO01,
                type = Type.KLAGE,
            )
        assertThat(result.saksbehandlere).contains(saksbehandler1)
        assertThat(result.saksbehandlere).contains(saksbehandler2)
    }

    @Test
    fun `getSaksbehandlere filtrerer bort saksbehandler uten KABAL_SAKSBEHANDLING rolle`() {
        every { klageLookupGateway.getPerson(any()) }.returns(person)
        every { klageLookupGateway.getUserGroupsBatched(listOf(saksbehandlerIdent1, saksbehandlerIdent2)) } returns
            listOf(
                BatchedGroupsHitResponse(
                    navIdent = saksbehandlerIdent1,
                    groupIds = listOf(AzureGroup.KABAL_SAKSBEHANDLING.id),
                ),
                BatchedGroupsHitResponse(
                    navIdent = saksbehandlerIdent2,
                    groupIds = emptyList(),
                ),
            )
        grantAccessToAll()
        every { saksbehandlerAccessService.getAllSaksbehandlerAccessesForYtelse(Ytelse.AAP_AAP) }.returns(
            listOf(
                SaksbehandlerAccess(
                    saksbehandlerIdent = saksbehandlerIdent1,
                    modifiedBy = "",
                    anketeam = false,
                ),
                SaksbehandlerAccess(
                    saksbehandlerIdent = saksbehandlerIdent2,
                    modifiedBy = "",
                    anketeam = false,
                ),
            ),
        )
        every { klageLookupGateway.getUserInfoForNavIdentList(listOf(saksbehandlerIdent1)) } returns
            listOf(saksbehandler1PersonligInfo)

        val result =
            saksbehandlerService.getSaksbehandlere(
                fnr = fnr,
                ytelse = Ytelse.AAP_AAP,
                sakId = "abc",
                fagsystem = Fagsystem.AO01,
                type = Type.KLAGE,
            )

        assertThat(result.saksbehandlere).containsExactly(saksbehandler1)
    }

    @Test
    fun `getSaksbehandlere forholder seg til persongalleri for FS36`() {
        val fortroligFnr = "FORTROLIG_FNR"

        every { klageLookupGateway.getPersongalleri(any()) }.returns(listOf(fortroligFnr, fnr))
        every { klageLookupGateway.getPerson(fnr) }.returns(person)
        every { klageLookupGateway.getPerson(fortroligFnr) }.returns(personFortrolig)
        every { klageLookupGateway.getUserGroupsBatched(listOf(saksbehandlerIdent1, saksbehandlerIdent2)) } returns
            batchedGroupsForSaksbehandlere(saksbehandlerIdent1, saksbehandlerIdent2)
        every { tilgangService.getNavIdentsWithAccessToPerson(fnr = fnr, navIdentList = any()) } answers {
            secondArg<List<String>>().toSet()
        }
        every { tilgangService.getNavIdentsWithAccessToPerson(fnr = fortroligFnr, navIdentList = any()) } returns
            setOf(saksbehandlerIdent2)
        every { saksbehandlerAccessService.getAllSaksbehandlerAccessesForYtelse(Ytelse.FOR_FOR) }.returns(
            listOf(
                SaksbehandlerAccess(
                    saksbehandlerIdent = saksbehandlerIdent1,
                    modifiedBy = "",
                    anketeam = false,
                ),
                SaksbehandlerAccess(
                    saksbehandlerIdent = saksbehandlerIdent2,
                    modifiedBy = "",
                    anketeam = false,
                ),
            ),
        )
        every { klageLookupGateway.getUserInfoForNavIdentList(listOf(saksbehandlerIdent2)) } returns
            listOf(saksbehandler2PersonligInfo)

        val result =
            saksbehandlerService.getSaksbehandlere(
                fnr = fnr,
                ytelse = Ytelse.FOR_FOR,
                sakId = "abc",
                fagsystem = Fagsystem.FS36,
                type = Type.KLAGE,
            )

        assertThat(result.saksbehandlere).containsExactly(saksbehandler2)
        verify(exactly = 1) {
            tilgangService.getNavIdentsWithAccessToPerson(
                fnr = fortroligFnr,
                navIdentList = listOf(saksbehandlerIdent1, saksbehandlerIdent2),
            )
        }
        verify(exactly = 1) {
            tilgangService.getNavIdentsWithAccessToPerson(fnr = fnr, navIdentList = listOf(saksbehandlerIdent2))
        }
    }

    @Test
    fun `getMedunderskrivere inneholder ikke innsender, men relevant medunderskriver`() {
        every { klageLookupGateway.getPerson(any()) }.returns(person)
        every { klageLookupGateway.getUserGroupsBatched(listOf(saksbehandlerIdent1, saksbehandlerIdent2)) } returns
            batchedGroupsForSaksbehandlere(saksbehandlerIdent1, saksbehandlerIdent2)
        grantAccessToAll()
        every { saksbehandlerAccessService.getAllSaksbehandlerAccessesForYtelse(Ytelse.AAP_AAP) }.returns(
            listOf(
                SaksbehandlerAccess(
                    saksbehandlerIdent = saksbehandlerIdent1,
                    modifiedBy = "",
                    anketeam = false,
                ),
                SaksbehandlerAccess(
                    saksbehandlerIdent = saksbehandlerIdent2,
                    modifiedBy = "",
                    anketeam = false,
                ),
            ),
        )
        every { klageLookupGateway.getUserInfoForNavIdentList(listOf(saksbehandlerIdent1, saksbehandlerIdent2)) } returns
            listOf(saksbehandler1PersonligInfo, saksbehandler2PersonligInfo)

        val result =
            saksbehandlerService.getMedunderskrivere(
                ident = saksbehandlerIdent1,
                ytelse = Ytelse.AAP_AAP,
                fnr = fnr,
                sakId = "abc",
                fagsystem = Fagsystem.AO01,
                type = Type.KLAGE,
            )
        assertThat(result.medunderskrivere).doesNotContain(saksbehandler1)
        assertThat(result.medunderskrivere).contains(saksbehandler2)
    }

    @Nested
    inner class BatchedUserInfo {
        private fun mockTwoSaksbehandlereWithAccess(hasAccess: Boolean = true) {
            every { klageLookupGateway.getPerson(any()) }.returns(person)
            every { klageLookupGateway.getUserGroupsBatched(listOf(saksbehandlerIdent1, saksbehandlerIdent2)) } returns
                batchedGroupsForSaksbehandlere(saksbehandlerIdent1, saksbehandlerIdent2)
            every { tilgangService.getNavIdentsWithAccessToPerson(fnr = any(), navIdentList = any()) } answers {
                if (hasAccess) secondArg<List<String>>().toSet() else emptySet()
            }
            every { saksbehandlerAccessService.getAllSaksbehandlerAccessesForYtelse(Ytelse.AAP_AAP) }.returns(
                listOf(
                    SaksbehandlerAccess(saksbehandlerIdent = saksbehandlerIdent1, modifiedBy = "", anketeam = false),
                    SaksbehandlerAccess(saksbehandlerIdent = saksbehandlerIdent2, modifiedBy = "", anketeam = false),
                ),
            )
        }

        private fun getSaksbehandlere() =
            saksbehandlerService.getSaksbehandlere(
                fnr = fnr,
                ytelse = Ytelse.AAP_AAP,
                sakId = "abc",
                fagsystem = Fagsystem.AO01,
                type = Type.KLAGE,
            )

        @Test
        fun `henter brukerinfo i ett batch-kall og ikke per saksbehandler`() {
            mockTwoSaksbehandlereWithAccess()
            every { klageLookupGateway.getUserInfoForNavIdentList(listOf(saksbehandlerIdent1, saksbehandlerIdent2)) } returns
                listOf(saksbehandler1PersonligInfo, saksbehandler2PersonligInfo)

            val result = getSaksbehandlere()

            assertThat(result.saksbehandlere).containsExactly(saksbehandler1, saksbehandler2)
            verify(exactly = 1) { klageLookupGateway.getUserInfoForNavIdentList(any()) }
            verify(exactly = 0) { klageLookupGateway.getUserInfoForGivenNavIdent(any()) }
            verify(exactly = 0) { klageLookupGateway.getGroupsForGivenNavIdent(any()) }
            verify(exactly = 0) { innstillingerService.findSaksbehandlerInnstillinger(ident = any()) }
        }

        @Test
        fun `saksbehandler som ikke finnes i klage-lookup utelates`() {
            mockTwoSaksbehandlereWithAccess()
            every { klageLookupGateway.getUserInfoForNavIdentList(listOf(saksbehandlerIdent1, saksbehandlerIdent2)) } returns
                listOf(saksbehandler2PersonligInfo)

            val result = getSaksbehandlere()

            assertThat(result.saksbehandlere).containsExactly(saksbehandler2)
        }

        @Test
        fun `ingen kall for brukerinfo naar ingen har tilgang`() {
            mockTwoSaksbehandlereWithAccess(hasAccess = false)

            val result = getSaksbehandlere()

            assertThat(result.saksbehandlere).isEmpty()
            verify(exactly = 0) { klageLookupGateway.getUserInfoForNavIdentList(any()) }
        }
    }

    @Test
    fun `Person med beskyttelsesbehov Strengt Fortrolig skal ikke ha medunderskriver`() {
        every { klageLookupGateway.getPerson(any()) }.returns(personStrengtFortrolig)

        every { saksbehandlerAccessService.getAllSaksbehandlerAccessesForYtelse(any()) }.returns(
            emptyList(),
        )

        val result =
            saksbehandlerService.getMedunderskrivere(
                ident = saksbehandlerIdent1,
                ytelse = Ytelse.AAP_AAP,
                fnr = fnr,
                sakId = "abc",
                fagsystem = Fagsystem.AO01,
                type = Type.KLAGE,
            )
        assertThat(result.medunderskrivere).isEmpty()
    }

    @Test
    fun `Person med beskyttelsesbehov Fortrolig skal ikke ha medunderskriver`() {
        every { klageLookupGateway.getPerson(any()) }.returns(personFortrolig)

        every { saksbehandlerAccessService.getAllSaksbehandlerAccessesForYtelse(any()) }.returns(
            emptyList(),
        )

        val result =
            saksbehandlerService.getMedunderskrivere(
                ident = saksbehandlerIdent1,
                ytelse = Ytelse.AAP_AAP,
                fnr = fnr,
                sakId = "abc",
                fagsystem = Fagsystem.AO01,
                type = Type.KLAGE,
            )
        assertThat(result.medunderskrivere).isEmpty()
    }

    @Nested
    inner class GetROLList {
        @Test
        fun `getROLList inneholder relevante ROL for ytelse og fnr`() {
            val rolIdent = "ROL_IDENT"
            val rolName =
                SaksbehandlerPersonligInfo(
                    navIdent = rolIdent,
                    fornavn = "rol",
                    etternavn = "bruker",
                    sammensattNavn = "rol bruker",
                    enhet = SaksbehandlerEnhet(enhetId = "saksbehandlerEnhetId", navn = ""),
                )

            every { klageLookupGateway.getPerson(any()) }.returns(person)
            every { klageLookupGateway.getUsersInGroup(AzureGroup.KABAL_ROL) }.returns(
                listOf(
                    UserResponse(
                        navIdent = rolIdent,
                        fornavn = "rol",
                        etternavn = "bruker",
                        sammensattNavn = "rol bruker",
                    ),
                ),
            )
            every { klageLookupGateway.getUserGroupsBatched(listOf(rolIdent)) } returns batchedGroupsForROLs(rolIdent)
            grantAccessToAll()
            every { klageLookupGateway.getUserInfoForNavIdentList(listOf(rolIdent)) } returns listOf(rolName)

            val result =
                saksbehandlerService.getROLList(
                    fnr = fnr,
                    ytelse = Ytelse.AAP_AAP,
                    sakId = "abc",
                    fagsystem = Fagsystem.AO01,
                )
            assertThat(result.saksbehandlere).contains(
                Saksbehandler(navIdent = rolIdent, navn = "rol bruker", ansattEnhetId = "saksbehandlerEnhetId"),
            )
        }

        @Test
        fun `getROLList med person med Strengt Fortrolig beskyttelsesbehov returnerer tom liste`() {
            every { klageLookupGateway.getPerson(any()) }.returns(personStrengtFortrolig)
            every { klageLookupGateway.getUsersInGroup(AzureGroup.KABAL_ROL) }.returns(emptyList())

            val result =
                saksbehandlerService.getROLList(
                    fnr = fnr,
                    ytelse = Ytelse.AAP_AAP,
                    sakId = "abc",
                    fagsystem = Fagsystem.AO01,
                )
            assertThat(result.saksbehandlere).isEmpty()
        }
    }

    @Nested
    inner class GetDataOmSaksbehandler {
        private fun mockCommon() {
            every { klageLookupGateway.getUserInfoForGivenNavIdent(saksbehandlerIdent1) } returns saksbehandler1PersonligInfo
            every { klageLookupGateway.getGroupsForGivenNavIdent(saksbehandlerIdent1) } returns
                SaksbehandlerGroups(listOf(AzureGroup.KABAL_SAKSBEHANDLING))
            every { saksbehandlerAccessService.getSaksbehandlerAssignedYtelseSet(saksbehandlerIdent1) } returns emptySet()
            every { innstillingerService.findSaksbehandlerInnstillinger(ident = saksbehandlerIdent1) } returns
                SaksbehandlerInnstillinger(
                    anonymous = false,
                )
        }

        @Test
        fun `roller inneholder ANKETEAM naar saksbehandler er i anketeam`() {
            mockCommon()
            every { saksbehandlerAccessService.isAnketeam(saksbehandlerIdent1) } returns true

            val result = saksbehandlerService.getDataOmSaksbehandler(navIdent = saksbehandlerIdent1)

            assertThat(result.roller).containsExactly(AzureGroup.KABAL_SAKSBEHANDLING.id, "ANKETEAM")
        }

        @Test
        fun `roller inneholder ikke ANKETEAM naar saksbehandler ikke er i anketeam`() {
            mockCommon()
            every { saksbehandlerAccessService.isAnketeam(saksbehandlerIdent1) } returns false

            val result = saksbehandlerService.getDataOmSaksbehandler(navIdent = saksbehandlerIdent1)

            assertThat(result.roller).containsExactly(AzureGroup.KABAL_SAKSBEHANDLING.id)
        }
    }

    @Nested
    inner class AnketeamRequirement {
        // Dagen før fra-og-med-dato tilsvarer at datoen er i morgen.
        private val dagenFoer = today.plusDays(1)
        private val fraOgMedDato = today

        private fun setupSaksbehandlereMedOgUtenAnketeam() {
            every { klageLookupGateway.getPerson(any()) }.returns(person)
            every { klageLookupGateway.getUserGroupsBatched(any()) } answers {
                batchedGroupsForSaksbehandlere(*firstArg<List<String>>().toTypedArray())
            }
            grantAccessToAll()
            every { saksbehandlerAccessService.getAllSaksbehandlerAccessesForYtelse(Ytelse.AAP_AAP) }.returns(
                listOf(
                    SaksbehandlerAccess(saksbehandlerIdent = saksbehandlerIdent1, modifiedBy = "", anketeam = true),
                    SaksbehandlerAccess(saksbehandlerIdent = saksbehandlerIdent2, modifiedBy = "", anketeam = false),
                ),
            )
            every { klageLookupGateway.getUserInfoForNavIdentList(any()) } answers {
                listOf(saksbehandler1PersonligInfo, saksbehandler2PersonligInfo)
                    .filter { it.navIdent in firstArg<List<String>>() }
            }
        }

        private fun saksbehandlereFor(
            type: Type,
            date: LocalDate,
        ): Set<Saksbehandler> =
            saksbehandlerServiceWithAnketeamRequiredFrom(date)
                .getSaksbehandlere(
                    fnr = fnr,
                    ytelse = Ytelse.AAP_AAP,
                    sakId = null,
                    fagsystem = Fagsystem.AO01,
                    type = type,
                ).saksbehandlere
                .toSet()

        @ParameterizedTest
        @EnumSource(
            value = Type::class,
            names = [
                "ANKE_FOER_2027",
                "ANKE_I_TRYGDERETTEN_FOER_2027",
                "BEGJAERING_OM_GJENOPPTAK_FOER_2027",
                "BEGJAERING_OM_GJENOPPTAK_I_TRYGDERETTEN_FOER_2027",
                "BEHANDLING_ETTER_TRYGDERETTEN_OPPHEVET",
            ],
        )
        fun `datostyrte typer krever ikke anketeam dagen foer fra-og-med-dato`(type: Type) {
            setupSaksbehandlereMedOgUtenAnketeam()
            assertThat(saksbehandlereFor(type = type, date = dagenFoer)).containsExactlyInAnyOrder(saksbehandler1, saksbehandler2)
        }

        @ParameterizedTest
        @EnumSource(
            value = Type::class,
            names = [
                "ANKE_FOER_2027",
                "ANKE_I_TRYGDERETTEN_FOER_2027",
                "BEGJAERING_OM_GJENOPPTAK_FOER_2027",
                "BEGJAERING_OM_GJENOPPTAK_I_TRYGDERETTEN_FOER_2027",
                "BEHANDLING_ETTER_TRYGDERETTEN_OPPHEVET",
            ],
        )
        fun `datostyrte typer krever anketeam fra og med dato`(type: Type) {
            setupSaksbehandlereMedOgUtenAnketeam()
            assertThat(saksbehandlereFor(type = type, date = fraOgMedDato)).containsExactly(saksbehandler1)
        }

        @ParameterizedTest
        @EnumSource(
            value = Type::class,
            names = [
                "ANKE_ETTER_2027",
                "ANKE_I_TRYGDERETTEN_ETTER_2027",
                "BEGJAERING_OM_GJENOPPTAK_ETTER_2027",
                "BEGJAERING_OM_GJENOPPTAK_I_TRYGDERETTEN_ETTER_2027",
            ],
        )
        fun `etter-2027-typer krever alltid anketeam`(type: Type) {
            setupSaksbehandlereMedOgUtenAnketeam()
            assertThat(saksbehandlereFor(type = type, date = dagenFoer)).containsExactly(saksbehandler1)
            assertThat(saksbehandlereFor(type = type, date = fraOgMedDato)).containsExactly(saksbehandler1)
        }

        @ParameterizedTest
        @EnumSource(value = Type::class, names = ["KLAGE", "OMGJOERINGSKRAV"])
        fun `klage og omgjoeringskrav krever aldri anketeam`(type: Type) {
            setupSaksbehandlereMedOgUtenAnketeam()
            assertThat(saksbehandlereFor(type = type, date = fraOgMedDato)).containsExactlyInAnyOrder(saksbehandler1, saksbehandler2)
        }

        @Test
        fun `medunderskriver for anke krever anketeam fra og med dato`() {
            setupSaksbehandlereMedOgUtenAnketeam()
            val result =
                saksbehandlerServiceWithAnketeamRequiredFrom(fraOgMedDato).getMedunderskrivere(
                    ident = "ANNEN_IDENT",
                    ytelse = Ytelse.AAP_AAP,
                    fnr = fnr,
                    sakId = null,
                    fagsystem = Fagsystem.AO01,
                    type = Type.ANKE_FOER_2027,
                )
            assertThat(result.medunderskrivere).containsExactly(saksbehandler1)
        }
    }
}
