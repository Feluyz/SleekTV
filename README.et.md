# SleekTV (eesti keeles)

Rahulik ja tume avaekraan Google TV projektorile. See on tehtud ühele kindlale seadmele: **Valerion
StreamMaster Plus 2** (Google TV 12 / Android 12, valmistanud Hisense). Google TV oma avaekraan jäi alles,
aga puldi Home-nupp avab nüüd selle. Lisaks lülitati projektoris välja 22 tarbetut paketti (midagi ei
kustutatud) ja muudeti mõnda seadet.

![Avaekraan](docs/screens/home.jpg)

## Tähtis

See on ühe inimese projektori seadistus, mitte valmis toode. Kõik tehti samm-sammult Claude Code'iga ühe
projektori, ühe toa ja ühe omaniku maitse järgi. Teisel teleril või projektoril tuleb mõned asjad ümber
teha. Näiteks võivad olla teised pakettide nimed ja sisendid, vaja on oma linna ilma ja võib-olla toimib
Home-nupu lahendus teisiti. Dokumendid kirjeldavad, mis tehti ja miks, nii et sinu Claude saab teha sama
sinu seadmel.

## Vastutus

Kõik toimub omal vastutusel. Süsteemipakettide ja seadete muutmine ADB kaudu võib teleri või projektori
töös vigu tekitada. Halvimal juhul tuleb seade tehaseseadetele lähtestada. Autor ei vastuta ühegi kahju
eest. Enne alustamist loe [DISCLAIMER.md](DISCLAIMER.md) (inglise keeles). Projekt ei ole seotud
Valerioni, Hisense'i, Google'i ega Sonyga.

Kood ja dokumendid on MIT-litsentsiga ([LICENSE](LICENSE)). Fotodel ja kirjatüüpidel on oma litsentsid,
need on kirjas failis [CREDITS.md](CREDITS.md).

## Kuidas seda kasutada

1. Paigalda arvutisse [Claude Code](https://claude.com/claude-code).
2. Lülita teleris või projektoris sisse arendaja valikud ja võrgu kaudu silumine (ADB). Juhis on
   [PROMPT.md](PROMPT.md) alguses.
3. Kloneeri see repo ja ava kaust Claude Code'is.
4. Kleebi Claude'ile [PROMPT.md](PROMPT.md) tekst ja kirjuta sinna oma seadme mudel.
5. Claude loeb [AGENTS.md](AGENTS.md) failist ohutusreeglid ja töökäigu. Kõik, mis ekraanil näha on, otsustad sina.

## Mis kus on

- [docs/DEBLOAT.md](docs/DEBLOAT.md): mis lülitati välja ja miks, ning mis jäeti meelega alles.
- [docs/TWEAKS.md](docs/TWEAKS.md): kõik muudetud seaded ja kuidas iga muudatust tagasi võtta.
- [docs/DEVICE-NOTES.md](docs/DEVICE-NOTES.md): selle projektori eripärad.
- [docs/ADAPTING.md](docs/ADAPTING.md): mida muuta teise seadme, linna või sisendite jaoks.
- [docs/HOW-IT-WAS-BUILT.md](docs/HOW-IT-WAS-BUILT.md): kuidas see samm-sammult valmis sai.
- [docs/DESIGN.md](docs/DESIGN.md): disainiotsused ja mis prooviti ning jäeti kõrvale.
- [docs/BUILDING.md](docs/BUILDING.md): kuidas rakendust ehitada ja testida.
