"""Single Source of Truth: 24-wymiarowy wektor cech (0.0-1.0) oraz zamkniety slownik tagow."""

VECTOR_DIMENSIONS = [
    # 1. Teren i warunki (6)
    "las",
    "laka_boisko",
    "harcowka",
    "miasto",
    "noc",
    "zima",
    # 2. Mechanika i charakter gry (6)
    "ruch_wysilek",
    "walka_kontakt",
    "zwiad_tropienie",
    "zmysly_umysl",
    "wspolpraca_zespolowa",
    "rywalizacja",
    # 3. Grupy wiekowe (3)
    "dla_zuchow",
    "dla_harcerzy",
    "dla_wedrownikow",
    # 4. Logistyka i czas (5)
    "mala_grupa",
    "duza_grupa",
    "szybka_gra",
    "dluga_gra",
    "bez_sprzetu",
    # 5. Wymiary wychowawcze / cnoty ZHP (4)
    "odwaga",
    "rycerskosc_fair_play",
    "braterstwo_sluzba",
    "spryt_samodzielnosc",
]

ALLOWED_TAGS = {
    # Teren
    "teren:las",
    "teren:laka_boisko",
    "teren:harcowka",
    "teren:miasto",
    "teren:woda",
    # Pora i pogoda
    "pora:dzien",
    "pora:noc",
    "pora:zima",
    "pora:deszcz_pod_dachem",
    # Styl / mechanika
    "styl:bieg_poscig",
    "styl:walka_turniej",
    "styl:zwiad_podchody",
    "styl:zmysly_pamiec",
    "styl:pionierka_puszczanstwo",
    "styl:sluzba_ratownictwo",
    "styl:zabawa_kolo",
    "styl:zespolowa",
    # Wiek
    "wiek:zuchy",
    "wiek:harcerze",
    "wiek:wedrownicy",
    # Czas i logistyka
    "czas:krotka",
    "czas:srednia",
    "czas:dluga",
    "sprzet:brak",
    "sprzet:prosty",
    "sprzet:specjalny",
    # Cnoty ZHP
    "cnota:odwaga",
    "cnota:rycerskosc",
    "cnota:braterstwo",
    "cnota:spryt",
}

DIMENSION_DESCRIPTIONS = {
    "las": "Jak dobrze gra nadaje sie do lasu / terenu zalesionego z kryjowkami (0.0=wcale/bez sensu w lesie, 0.4=mozna zaadaptowac, 1.0=idealna gra lesna).",
    "laka_boisko": "Jak dobrze gra nadaje sie na otwarta przestrzen: lake, polane, boisko (0.0=wcale, 1.0=idealna na otwarty teren).",
    "harcowka": "Jak dobrze gra nadaje sie do izby harcerskiej / sali / swietlicy pod dachem (0.0=niemozliwa w sali, 1.0=idealna do izby/sali).",
    "miasto": "Jak dobrze gra nadaje sie do przestrzeni miejskiej: ulice, sklepy, place (0.0=wcale, 1.0=typowo miejska gra).",
    "noc": "Czy gra realnie sprawdza sie i ZYSKUJE w nocy / po zmroku (0.0=bez sensu w ciemnosci lub wymaga pelnego swiatla dziennego, 0.5=mozliwa po zmroku, 1.0=wybitna gra nocna).",
    "zima": "OSTRE KRYTERIUM: czy gra FAKTYCZNIE wykorzystuje snieg, lod, mroz lub zimowy teren (0.0=nie ma nic wspolnego ze sniegiem/zima, nawet jesli mozna w nia grac w sali w styczniu!; 0.4=szczegolnie dobra zima na zewnatrz; 1.0=typowo zimowa ze sniegiem/sankami/lodem).",
    "ruch_wysilek": "Intensywnosc wysilku fizycznego i biegania (0.0=siedzaca/statyczna, 0.4=lekki ruch/marsz, 0.7=sporo biegania, 1.0=bardzo forsowna).",
    "walka_kontakt": "Element kontaktu fizycznego, zapasow, szturmu, obrony bazy, rzucania sniezkami/pilka w przeciwnika (0.0=calkowicie bezkontaktowa, 1.0=silny element walki/kontaktu).",
    "zwiad_tropienie": "Skradanie, maskowanie, tropienie sladow, obserwacja terenu, podchody, kurierzy (0.0=brak, 1.0=esencja gry).",
    "zmysly_umysl": "Spostrzegawczosc, pamiec, sluch, wech, zagadki, szyfry, strategia, Gra Kima (0.0=brak, 1.0=esencja gry).",
    "wspolpraca_zespolowa": "Wymagana wspolpraca zastepu / druzyny, koordynacja rol (0.0=czysto indywidualna, 1.0=silnie zespolowa).",
    "rywalizacja": "Nasilenie rywalizacji o zwyciestwo, punkty, wyscig lub wygrana strony (0.0=kooperacyjna/bez zwyciezcy, 1.0=ostra rywalizacja).",
    "dla_zuchow": "Odpowiedniosc dla mlodszych dzieci 7-10 lat (0.0=zbyt trudna/niebezpieczna/powazna, 1.0=idealna dla zuchow).",
    "dla_harcerzy": "Odpowiedniosc dla harcerzy 10-14 lat (0.0=zbyt dziecinna lub zbyt zaawansowana, 1.0=idealna dla harcerzy).",
    "dla_wedrownikow": "Odpowiedniosc dla starszych harcerzy i wedrownikow 15-21 lat (0.0=zbyt dziecinna/przedszkolna, 1.0=swietna, dojrzala gra dla starszych/wedrownikow).",
    "mala_grupa": "Jak dobrze gra dziala dla malego zastepu 4-10 osob (0.0=wymaga tlumu, 1.0=swietna dla malego zastepu).",
    "duza_grupa": "Jak dobrze gra dziala dla calej druzyny / kolonii 12-30+ osob (0.0=tylko dla kilku osob, 1.0=swietna dla duzej druzyny).",
    "szybka_gra": "Mozliwosc rozegrania jako krotki blok 5-20 min, rozruch lub przerywnik (0.0=wymaga duzo czasu, 1.0=idealna szybka gra).",
    "dluga_gra": "Nadaje sie jako glowna gra zbiorkowa / manewry 45 min - 3h (0.0=za krotka/prosta, 1.0=pelnowymiarowa dluga gra).",
    "bez_sprzetu": "Latwosc organizacji bez rekwizytow (1.0=zero sprzetu, mozna zagrac od reki; 0.5=drobiazgi typu kartka/olowek/chusta/szpilki; 0.0=wymaga specjalnego lub duzego sprzetu np. sanek, stolu, wielu rekwizytow).",
    "odwaga": "OSTRE KRYTERIUM: czy gra WYRAZNIE ksztaltuje odwage, przelamywanie leku, dzialanie w ciemnosci lub w starciu (0.0=brak tego watku, nie dawaj punktow 'na zapas'!; 0.7-1.0=kluczowy aspekt gry).",
    "rycerskosc_fair_play": "OSTRE KRYTERIUM: czy gra WYRAZNIE uczy honorowego sedziowania, przyznawania sie bez sedziego, zasad rycerskiej walki lub uczciwej rywalizacji (0.0=brak tego watku, nie dawaj domyslnego 0.5!; 0.7-1.0=wyrazny wymog honoru/fair play).",
    "braterstwo_sluzba": "OSTRE KRYTERIUM: czy gra WYRAZNIE ksztaltuje ratowanie kolegow, sluzbe, dobry uczynek lub odpowiedzialnosc za innych (0.0=brak tego watku; 0.7-1.0=silny element sluzby/ratowania/braterstwa).",
    "spryt_samodzielnosc": "OSTRE KRYTERIUM: czy gra WYRAZNIE wymaga inicjatywy, zaradnosci, chytrych rozwiazan, samodzielnego radzenia sobie w terenie lub myslenia taktycznego (0.0=prosta mechaniczna zabawa; 0.7-1.0=duza rola sprytu/samodzielnosci).",
}
