# Registro-Pro

Un'app sola, bella, sopra qualsiasi registro elettronico: incolli il link, fai login nella pagina
ufficiale e l'app capisce da sola dove sono voti, compiti e verifiche.

## Stato

C'è lo **scanner** (`scanner/`), il motore in Kotlin Multiplatform che useranno le app Android e iPhone.
Le app non ci sono ancora, e lo scanner non è ancora stato provato su un registro vero.

1. `Scanner.learn(pagine)` osserva HTML e JSON e produce una mappa del registro.
2. `Scanner.read(mappa, pagine)` usa la mappa per leggere i dati, anche di un altro studente.

La mappa contiene solo struttura (tag, classi, chiavi JSON), non voti, materie o testi letti. Prima di
condividerla fra utenti va comunque controllata: un registro potrebbe mettere un nome dentro una classe CSS.

Quando non è sicuro lo dice: `Item.needsCheck`, `ScanResult.unread`, `missing` e `broken`.

## Prove

    ./gradlew :scanner:jvmTest

I registri finti sono quattro, con due studenti ciascuno: la mappa si impara sul primo e si riusa sul secondo.
Un dato è giusto solo se lo sono tutti i campi. Per rigenerarli: `python3 tools/genera_registri_finti.py`.

## Limiti noti

- Servono almeno due voti (o due impegni) per imparare dove stanno.
- Non legge voti in tabelle a griglia (materie in riga, date in colonna), dentro immagini o iframe.
- Non legge ancora assenze, argomenti delle lezioni e comunicazioni: li riconosce solo per ignorarli.
- "9/10" è ambiguo (nove su dieci o fra 9 e 10): resta senza valore e da confermare.
