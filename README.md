<div align="center">

# 📚 Registro-Pro

**Il tuo registro elettronico, finalmente bello.**

Incolli il link, fai login, e l'app capisce da sola dove sono voti, compiti e verifiche.

![Kotlin](https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF?logo=kotlin&logoColor=white)
![Android](https://img.shields.io/badge/Android-prima_versione-3DDC84?logo=android&logoColor=white)
![iPhone](https://img.shields.io/badge/iPhone-in_programma-000000?logo=apple&logoColor=white)

<br><br>

<img src="docs/oggi.png" width="30%" alt="Schermata Oggi: media, prossima verifica e compiti"> <img src="docs/voti.png" width="30%" alt="Schermata Voti: media di ogni materia"> <img src="docs/oggi-scuro.png" width="30%" alt="Schermata Oggi con tema scuro">

<sub>Schermate con dati inventati</sub>

</div>

---

## 💡 L'idea

Ogni scuola ha il suo registro, e quasi nessuno è piacevole da usare. Registro-Pro non è un altro
registro: è un'app che si mette **sopra quello che hai già**.

Invece di scrivere a mano un collegamento per ogni registro d'Italia, uno **scanner** guarda le pagine
e impara la loro struttura.

```mermaid
flowchart LR
    A[🔗 Incolli il link] --> B[🔐 Login nella<br/>pagina ufficiale]
    B --> C[🔍 Lo scanner impara<br/>la struttura]
    C --> D[✅ Confermi:<br/>sono i tuoi voti?]
    D --> E[✨ Interfaccia pulita]
```

## 🚦 A che punto siamo

| | Pezzo | Stato |
|---|---|---|
| 🔍 | Scanner per voti, compiti e verifiche | ✅ Funziona sui registri di prova |
| 🤖 | App Android, Material 3 | 🧪 Prima versione, da provare |
| 🍎 | App iPhone, Liquid Glass | 📋 In programma |
| 🌍 | Prova su registri veri | 📋 In programma |

> [!NOTE]
> Il progetto è all'inizio: lo scanner non è ancora stato provato su un registro vero.

## 🧠 Cosa sa fare lo scanner

- **Legge HTML e JSON**, dalle vecchie tabelle alle app moderne
- **Capisce i voti italiani**: `7+`, `6½`, `7/8`, `8-`, `Ottimo`, e quelli che non fanno media
- **Capisce le date**: `12/11/2026`, `giovedì 3 dicembre`, `12 nov`, formati UTC
- **Impara i codici**: scopre da solo che `tipo: 2` vuol dire "verifica"
- **Non si inventa niente**: segnala i dati dubbi e le righe che non riesce a leggere

## 📱 Cosa fa l'app

- **Trova da sola le pagine**: dopo il login segue i link di voti e agenda, mai quelli che modificano qualcosa
- **Ti chiede conferma** prima di fidarsi di quello che ha letto
- **Si aggiorna da sola** in background, finché l'accesso al registro è valido: dove può riscarica solo i dati, senza ridisegnare il sito
- **Ti avvisa** quando c'è un voto, un compito o una verifica nuova (Android decide l'orario esatto, di solito entro qualche decina di minuti)
- **Insegnami dove guardare**: se non capisce il tuo registro, tocchi un esempio (testo, materia, data, insegnante) e legge tutte le righe simili
- **Oggi**: media, prossima verifica, compiti in arrivo e ultimi voti
- **Che voto mi serve?** Scegli la media che vuoi e ti dice quanto prendere
- **Tema chiaro e scuro**

## 🔒 Privacy

- Voti e compiti restano sul telefono, l'app non ha un server
- L'app non salva la password
- Il login avviene nella pagina ufficiale del registro
- La mappa imparata descrive solo la struttura delle pagine, non voti, materie o testi
- Sola lettura: niente viene modificato nel registro

## 🛠️ Provalo

Servono Java 21 e l'SDK Android 36.

```bash
./gradlew :app:assembleDebug   # crea l'APK in app/build/outputs/apk/debug
./gradlew :scanner:jvmTest :app:testDebugUnitTest
```

Nell'app c'è **Prova con dati inventati**, per vederla senza un registro.

I test usano quattro registri finti molto diversi, con due studenti inventati ciascuno: lo scanner impara
sul primo e deve leggere correttamente il secondo. Si rigenerano con `python3 tools/genera_registri_finti.py`.

<details>
<summary><b>Limiti noti</b></summary>

- Servono almeno due voti (o due impegni) per imparare dove stanno
- Non legge i voti in tabelle a griglia, con le materie in riga e le date in colonna
- Non legge ancora assenze, argomenti delle lezioni e comunicazioni
- `9/10` è ambiguo (nove su dieci, o fra 9 e 10?): resta da confermare

</details>

## 📁 Struttura

```
app/       l'app Android, in Jetpack Compose
scanner/   il motore, in Kotlin Multiplatform
tools/     generatore dei registri finti
```

---

<div align="center">

Fatto da **Matthias Peterlini**

<sub>Progetto indipendente, non affiliato ai produttori dei registri elettronici.</sub>

</div>
