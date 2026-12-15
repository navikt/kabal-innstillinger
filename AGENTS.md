# Agentinstrukser for kabal-innstillinger

## Prosjektet

Kotlin/Spring Boot med Gradle Kotlin DSL og Java 25.
Hovedkode ligger i `src/main/kotlin/no/nav/klage/oppgave/`.
Databaseendringer ligger i `src/main/resources/db/migration/`.
Miljøspesifikk konfigurasjon ligger i `application-dev.yaml` og
`application-prod.yaml`.

## Før du endrer kode

Les relevant kode og tester først.
Gjenbruk eksisterende mønstre for klienter og integrasjoner.
Hold endringen avgrenset. Ikke overskriv andres lokale endringer.

## Kodestil

Detekt-regelen `NamedArguments` krever navngitte argumenter i kall med
mer enn ett argument, også i tester. Regelen rapporterer bare fra
`detektMain` og `detektTest`, ikke fra den vanlige `detekt`-tasken.
Docker-imaget har `TZ="Europe/Oslo"`, så `LocalDate.now()` trenger ikke
eksplisitt tidssone.

## Database

Legg skjemaendringer i nye Flyway-migrasjoner.
Ikke endre migrasjoner som allerede er kjørt i delte miljøer.
Vurder eksisterende data og kompatibilitet ved skjemaendringer.

## Personvern og sikkerhet

Bruk syntetiske testdata.
Ikke legg personopplysninger eller secrets i prompter, logger eller
nye testdata.

## Verifisering

Kjør relevante tester for endringen først.
Integrasjonstester bruker Testcontainers og krever Docker.

CI bruker:

- `./gradlew ktlintCheck`
- `./gradlew detektMain detektTest`
- `./gradlew test build`

Ikke svekk tester eller statiske kontroller for å få grønt bygg.
Rapporter hva som er endret, og hva som ikke kunne verifiseres.
