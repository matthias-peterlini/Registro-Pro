#!/usr/bin/env python3
"""Genera i registri finti usati dai test dello scanner, con le risposte giuste.

Tutti i nomi e i dati sono inventati. Uso: python3 tools/genera_registri_finti.py
Per ogni registro ci sono due studenti: su "a" lo scanner impara la mappa, su "b" la riusa.
"""
import datetime as dt, json, pathlib, shutil

OUT = pathlib.Path(__file__).resolve().parent.parent / "scanner/src/jvmTest/resources/registri"
D = dt.date
MESI = "gennaio febbraio marzo aprile maggio giugno luglio agosto settembre ottobre novembre dicembre".split()
GIORNI = "lunedì martedì mercoledì giovedì venerdì sabato domenica".split()

# voto: (materia, data, come appare, valore o None, fa media, tipo, commento)
# agenda: (genere, materia, data, testo)
STUDENTI = {
    "a": dict(
        nome="Giulia Finti", classe="3B",
        voti=[
            ("Matematica", D(2026, 11, 12), "7+", 7.25, True, "Scritto", "Equazioni di secondo grado"),
            ("Matematica", D(2026, 10, 8), "6½", 6.5, True, "Orale", "Un po' incerta sulla teoria"),
            ("Matematica", D(2026, 9, 28), "5", 5, False, "Test", "Test d'ingresso"),
            ("Italiano", D(2026, 11, 20), "8", 8, True, "Scritto", "Analisi del testo"),
            ("Italiano", D(2026, 10, 15), "7/8", 7.5, True, "Orale", "Dante, canto I"),
            ("Storia", D(2026, 11, 5), "8-", 7.75, True, "Orale", "Il Trecento"),
            ("TPSIT", D(2026, 11, 18), "9", 9, True, "Pratico", "Laboratorio sui processi"),
            ("TPSIT", D(2026, 10, 21), "10", 10, True, "Scritto", "Codifica dei numeri"),
            ("Scienze motorie", D(2026, 11, 3), "Ottimo", None, False, "Pratico", "Corsa di resistenza"),
            ("Inglese", D(2026, 11, 25), "6", 6, True, "Orale", ""),
        ],
        agenda=[
            ("HOMEWORK", "Matematica", D(2026, 12, 2), "Esercizi 12, 13 e 14 a pag. 87"),
            ("TEST", "Storia", D(2026, 12, 3), "Verifica sul Trecento, capitoli 4 e 5"),
            ("HOMEWORK", "Italiano", D(2026, 12, 4), "Leggere il canto III e fare la parafrasi"),
            ("HOMEWORK", "Inglese", D(2026, 12, 9), "Ripassare i verbi per la verifica"),
            ("TEST", "Matematica", D(2026, 12, 11), "Compito in classe sulle disequazioni"),
            ("TEST", "TPSIT", D(2026, 12, 14), "Interrogazione programmata, primo gruppo"),
            ("HOMEWORK", "TPSIT", D(2026, 12, 10), "Completare la relazione di laboratorio"),
        ]),
    "b": dict(
        nome="Omar Inventato", classe="4C",
        voti=[
            ("Fisica", D(2026, 11, 10), "4", 4, True, "Scritto", "Cinematica"),
            ("Fisica", D(2026, 11, 24), "7-", 6.75, True, "Orale", "Recupero cinematica"),
            ("Filosofia", D(2026, 10, 30), "7½", 7.5, True, "Orale", "Platone"),
            ("Sistemi e reti", D(2026, 11, 17), "8+", 8.25, True, "Pratico", "Subnetting"),
            ("Religione", D(2026, 11, 6), "Distinto", None, False, "Orale", ""),
            ("Filosofia", D(2026, 11, 27), "6/7", 6.5, True, "Scritto", "Aristotele"),
            ("Sistemi e reti", D(2026, 10, 2), "6", 6, False, "Test", "Prova d'ingresso"),
        ],
        agenda=[
            ("TEST", "Fisica", D(2026, 12, 7), "Verifica sulla dinamica"),
            ("HOMEWORK", "Filosofia", D(2026, 12, 3), "Studiare da pag. 45 a pag. 60"),
            ("HOMEWORK", "Fisica", D(2026, 12, 3), "Portare il quaderno di laboratorio"),
            ("HOMEWORK", "Sistemi e reti", D(2026, 12, 15), "Finire lo schema di rete"),
            ("TEST", "Filosofia", D(2027, 1, 12), "Interrogazione su Aristotele"),
        ]),
}
LEZIONI = [("Matematica", D(2026, 11, 30), 1, "Ripasso delle disequazioni"),
           ("Storia", D(2026, 11, 30), 2, "La peste nera"),
           ("Inglese", D(2026, 11, 30), 4, "Lettura e comprensione"),
           ("Italiano", D(2026, 12, 1), 3, "Spiegazione del canto III"),
           ("Fisica", D(2026, 12, 1), 6, "Primo principio della dinamica")]
CIRCOLARI = [(D(2026, 11, 28), "Circolare 81: assemblea d'istituto"), (D(2026, 11, 24), "Circolare 80: sciopero dei trasporti")]


def verita(s, eventi=()):
    v = [dict(kind="GRADE", subject=m, date=d.isoformat(), raw=r, value=x, counts=c, text=t) for m, d, r, x, c, _, t in s["voti"]]
    v += [dict(kind=k, subject=m, date=d.isoformat(), text=t) for k, m, d, t in s["agenda"]]
    v += [dict(kind="EVENT", subject=None, date=d.isoformat(), text=t) for d, t in eventi]
    return v


def medie(s):
    m = {}
    for v in s["voti"]:
        if v[3] is not None and v[4]:
            m.setdefault(v[0], []).append(v[3])
    return [(k, sum(x) / len(x)) for k, x in m.items()]


def scrivi(registro, chi, pagine, vero):
    base = OUT / registro / chi
    base.mkdir(parents=True)
    indice = []
    for i, (url, tipo, corpo) in enumerate(pagine):
        nome = f"{i}.{'json' if 'json' in tipo else 'html'}"
        (base / nome).write_text(corpo, encoding="utf-8")
        indice.append(dict(url=url, contentType=tipo, file=nome))
    (base / "pagine.json").write_text(json.dumps(indice, indent=1), encoding="utf-8")
    (base / "verita.json").write_text(json.dumps(vero, indent=1, ensure_ascii=False), encoding="utf-8")


def it(d): return d.strftime("%d/%m/%Y")


def tabelle(chi, s):
    """1. Vecchio stile: tutto in tabelle HTML, materie maiuscole."""
    def pag(titolo, corpo):
        return f"""<!DOCTYPE html><html><head><title>{titolo} - Registro Tabelle</title></head><body>
<div id="top"><b>{s['nome']}</b> - Classe {s['classe']} - A.S. 2026/2027</div>
<ul class="menu"><li><a href="/voti">Voti</a></li><li><a href="/agenda">Agenda</a></li><li><a href="/argomenti">Argomenti</a></li></ul>
<h1>{titolo}</h1>{corpo}<div class="footer">Pagina generata il 01/12/2026</div></body></html>"""

    def tab(testata, righe):
        h = "".join(f"<th>{x}</th>" for x in testata)
        r = "".join("<tr class='%s'>%s</tr>\n" % ("pari" if i % 2 else "dispari", "".join(f"<td>{x}</td>" for x in riga)) for i, riga in enumerate(righe))
        return f"<table class='griglia' border=1><tr>{h}</tr>\n{r}</table>"
    voti = tab(["Data", "Materia", "Tipo", "Voto", "Fa media", "Note"],
               [(it(d), m.upper(), t, r, "Sì" if c else "No", n) for m, d, r, _, c, t, n in s["voti"]])
    med = "<h2>Medie per materia</h2>" + tab(["Materia", "Media"], [(m.upper(), f"{x:.2f}".replace(".", ",")) for m, x in medie(s)])
    ag = tab(["Inserito il", "Per il", "Materia", "Tipo", "Descrizione"],
             [(it(d - dt.timedelta(days=5)), it(d), m.upper(), "Verifica" if k == "TEST" else "Compito", t) for k, m, d, t in s["agenda"]])
    arg = tab(["Data", "Ora", "Materia", "Argomento"], [(it(d), o, m.upper(), a) for m, d, o, a in LEZIONI])
    ass = tab(["Data", "Tipo", "Ore", "Giustificata"], [("14/10/2026", "Assenza", 5, "Sì"), ("09/11/2026", "Ritardo", 1, "No")])
    u, h = "https://tabelle.example/", "text/html; charset=utf-8"
    scrivi("tabelle", chi, [(u + "voti", h, pag("Valutazioni", voti + med)), (u + "agenda", h, pag("Compiti e verifiche", ag)),
                            (u + "argomenti", h, pag("Argomenti delle lezioni", arg)), (u + "assenze", h, pag("Assenze", ass))], verita(s))


def utc(d):
    """Mezzanotte italiana scritta in UTC: il giorno sembra quello prima."""
    ore = 2 if d < D(2026, 10, 25) else 1
    return (dt.datetime(d.year, d.month, d.day) - dt.timedelta(hours=ore)).strftime("%Y-%m-%dT%H:%M:%SZ")


def api(chi, s):
    """2. App moderna: risposte JSON, date UTC, tipi come codici numerici, agenda indicizzata per giorno."""
    ids = {}
    def mat(m): return dict(id=ids.setdefault(m, 40 + len(ids)), nome=m)
    ms = lambda d: int(dt.datetime(d.year, d.month, d.day, 14, tzinfo=dt.timezone.utc).timestamp() * 1000)
    voti = [dict(id=88100 + i, mat=mat(m), dt=utc(d), val=x, label=r, tipo=t[0], commento=n or None, inMedia=c,
                 pubblicatoIl=ms(d + dt.timedelta(days=2))) for i, (m, d, r, x, c, t, n) in enumerate(s["voti"])]
    eventi = [(D(2026, 12, 10), "Uscita didattica al museo")]
    giorni = {}
    cod = {"HOMEWORK": 1, "TEST": 2, "EVENT": 3}
    for k, m, d, t in s["agenda"] + [("EVENT", None, d, t) for d, t in eventi]:
        giorni.setdefault(d.isoformat(), []).append(dict(id=len(giorni) + 500, tipo=cod[k], mat=mat(m) if m else None, testo=t, inseritoIl=ms(d - dt.timedelta(days=6))))
    lez = [dict(giorno=d.isoformat(), ora=o, mat=mat(m), argomento=a) for m, d, o, a in LEZIONI]
    prof = dict(studente=dict(nome=s["nome"], classe=s["classe"], nascita="2010-05-04"), scuole=[dict(id=1, nome="Istituto Inventato"), dict(id=2, nome="Istituto Finto")])
    u, j = "https://api.example/v2/", "application/json"
    f = lambda o: json.dumps(o, ensure_ascii=False)
    scrivi("api", chi, [(u + "profilo", j, f(prof)), (u + "valutazioni", j, f(dict(data=dict(items=voti, totale=len(voti))))),
                        (u + "diario", j, f(dict(giorni=giorni))), (u + "lezioni", j, f(dict(lezioni=lez)))], verita(s, eventi))


def disordinato(chi, s):
    """3. Pagina unica disordinata: classi senza senso, tag non chiusi, date a parole e senza anno."""
    breve = lambda d: f"{d.day} {MESI[d.month - 1][:3]}"
    lungo = lambda d: f"{GIORNI[d.weekday()]} {d.day} {MESI[d.month - 1]}"
    mat = {}
    for v in s["voti"]:
        mat.setdefault(v[0], []).append(v)
    carte = ""
    med = dict(medie(s))
    for m, vv in mat.items():
        righe = "".join(f"<div class='r2'><span class='k9{'' if c else ' z'}'{'' if c else ' title=\"non fa media\"'}>{r}</span> <small>{breve(d)}</small>"
                        + (f" <i>{n}</i>" if n else "") + "</div>" for _, d, r, _, c, _, n in vv)
        carte += f"<div class='c4 box'><h3>{m}</h3>{righe}<div class='tt'>Media: {('%.1f' % med[m]).replace('.', ',') if m in med else 'n.d.'}</div></div>\n"
    comp = "".join(f"<li><b>{m}</b> per {lungo(d)}: {t}\n" for k, m, d, t in s["agenda"] if k == "HOMEWORK")
    ver = "".join(f"<p class=w>{breve(d)} - {m} - {t}\n" for k, m, d, t in s["agenda"] if k == "TEST")
    circ = "".join(f"<li>{lungo(d)}: {t}\n" for d, t in CIRCOLARI)
    html = f"""<html><head><title>Area famiglie</title></head><body><center>Benvenuto <b>{s['nome']}</b>, classe {s['classe']}, oggi è martedì 1 dicembre, aula 7</center>
<div id=main><h2>I tuoi voti</h2>
{carte}<div class=sx><h2>Da fare a casa</h2><ul>{comp}</ul></div>
<div class=sx><h2>Prossime verifiche</h2>{ver}</div>
<div class=sx><h2>Comunicazioni</h2><ul>{circ}</ul></div></div></body></html>"""
    scrivi("disordinato", chi, [("https://disordinato.example/home.php?sid=1", "text/html", html)], verita(s))


def sorpresa(chi, s):
    """4. Schede con colori come prima classe, date dentro righe miste, agenda per giorno. Scritto dopo lo scanner."""
    breve = lambda d: f"{GIORNI[d.weekday()][:3].capitalize()} {d.day:02d} {MESI[d.month - 1][:3].capitalize()}"
    num = lambda r, x: r if x is None else f"{x:.2f}"
    col = lambda x: "grey" if x is None else "green" if x >= 6 else "red"
    schede = "".join(f"""<article id="m-{7000 + i}"><div class="{col(x)} mark">{num(r, x)}</div><div class="info"><p class="subj">{m.upper()}</p>
<p class="meta">{t} · {it(d)} · Prof. Bianchi{'' if c else ' · non fa media'}</p>{f'<p class="comment">{n}</p>' if n else ''}</div></article>""" for i, (m, d, r, x, c, t, n) in enumerate(s["voti"]))
    giorni = {}
    for k, m, d, t in s["agenda"]:
        giorni.setdefault(d, []).append((k, m, t))
    ag = "".join(f"<section><h4>{breve(d)}</h4>" + "".join(f"""<div class="ev"><span class="{'red' if k == 'TEST' else 'blue'} tag">{'Verifica' if k == 'TEST' else 'Compiti'}</span>
<strong>{m}</strong><p>{t}</p><span class="who">Prof. Bianchi</span></div>""" for k, m, t in x) + "</section>" for d, x in sorted(giorni.items()))
    med = "".join(f"<article><div class='green mark'>{x:.2f}</div><p class='subj'>{m.upper()}</p></article>" for m, x in medie(s))
    pag = lambda corpo: f"<!DOCTYPE html><html><head><title>MyScuola</title></head><body><header><span>{s['nome']}</span></header><main>{corpo}</main></body></html>"
    u, h = "https://sorpresa.example/app/", "text/html"
    vero = [dict(v, raw=num(v["raw"], v["value"])) if v["kind"] == "GRADE" else v for v in verita(s)]
    scrivi("sorpresa", chi, [(u + "home", h, pag(f"<h2>Andamento</h2>{med}")), (u + "voti", h, pag(f"<h2>Valutazioni</h2>{schede}")), (u + "planner", h, pag(f"<h2>Planner</h2>{ag}"))], vero)


if __name__ == "__main__":
    shutil.rmtree(OUT, ignore_errors=True)
    for chi, s in STUDENTI.items():
        for f in (tabelle, api, disordinato, sorpresa):
            f(chi, s)
    print("ok:", OUT)
