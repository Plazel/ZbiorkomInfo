# ZbiorkomInfo – zasady pracy i znane przyczyny błędów

## Po każdym wdrożeniu (obowiązkowo)
1. Kontrola składni skryptów strony (wyrażenie regularne, nie awk):
   `re.findall(r'<script(?![^>]*src)[^>]*>([\s\S]*?)</script>')` → `node --check`. Commit dopiero po „OK”.
2. Test zmienionego zachowania w przeglądarce (Playwright z lokalnym serwerem repozytorium), nie tylko składni:
   wywołać zmienioną funkcję, policzyć wynik, zrobić zrzut i obejrzeć go.
3. Test „dymny” bez błędów konsoli: strona główna, #mapa, #odjazdy, #polaczenia, rozkład linii, telefon.
4. Zmiany w build.py / skryptach danych: uruchomić zmienioną funkcję na prawdziwym pliku źródłowym
   (np. wycięcie miasta, nazwy przystanków, rodzaje linii), a nie tylko `ast.parse`.
5. Każdą znalezioną przyczynę błędu dopisać niżej.

## Sposób pracy
- Raporty dla użytkownika po polsku, krótko: co zmieniono, czym sprawdzono, ewentualne ograniczenia.
- Zmiany od razu na `main`: najpierw `git pull --rebase` (workflow update.yml sam dopisuje commity z danymi), potem commit i push.
  Po zmianach w build.py / skryptach danych – przebudowa danych: `gh workflow run update.yml --ref main`.
- Testy w przeglądarce: serwer z katalogu repozytorium `python3 -m http.server 8765`, skrypty Playwright w `t/`
  (`pip install playwright` + `playwright install chromium`). Skrypty zapisują zrzuty do `/tmp/t/` – przed testami `mkdir -p /tmp/t`.
  Część testów wymienionych niżej (zwłaszcza `t/*.js` z wcześniejszych sesji) nie zachowała się – gdy pliku nie ma, napisać test od nowa
  według opisu i dodać go do `t/`. `t/css.py` dopisuje reguły CSS (ze standardowego wejścia) na koniec bloku `<style id="fx2612">`.

## Worker na Cloudflare (`proxy/worker.js` → `divine-limit-0a3b`; zgoda użytkownika 27.12.2026)
- Po każdej zmianie `proxy/worker.js`, po udanych testach (`python3 t/wdroz.py`, `node t/hasla.js`, test zmienionej funkcji) i po zapisaniu na `main`: `python3 proxy/wdroz.py` – bez pytania użytkownika; w raporcie napisać, że wgrano.
  Skrypt podmienia sam kod, porównuje konfigurację i odpowiedzi przed i po, a przy błędzie przywraca poprzednią wersję. `--sprawdz` – samo porównanie.
- Zgoda dotyczy tylko kodu tego workera. Sekretów, zmiennych, bazy KONTA i innych ustawień Cloudflare nie zmieniać bez pytania.
- „Nie wgrano: ktoś zmienił kod w panelu…” – nie używać `--mimo`, dopóki tamta zmiana nie jest przeniesiona do `proxy/worker.js`.
- Token jest w „Network secrets” środowiska „Default” (`api.cloudflare.com`; Workers Scripts: Edit, Account Settings: Read), dokłada go proxy sesji. Bez tokenu (401/403) – powiedzieć użytkownikowi, że worker czeka na wgranie; tokenu nigdy nie prosić na czacie ani nie zapisywać w plikach.
- Po wgraniu nowej wersji zapowiedzi (`/tts`) sprawdzić osobno: 27.12.2026 Azure odrzucał klucz `AZURE_KEY` (401) także w poprzedniej wersji workera – to klucz w Azure, nie kod.

## Aplikacja na Androida (`android/`, 29.12.2026)
- Natywna (Kotlin, Compose), nie okno ze stroną. `core` – sama logika bez Androida, przeniesiona ze strony; `app` – ekrany. Czyta te same pliki `data/` co strona (GitHub Pages), więc zmiana formatu danych albo reguły na stronie
  (kolory, sekcje, tygodnie, tablice, planer, komunikaty, konta) wymaga tej samej zmiany w `core`. Starsze wersje aplikacji zostają w telefonach – pól w `data/` i w odpowiedziach serwera kont nie usuwać ani nie zmieniać ich znaczenia, tylko dodawać.
- Wymagania użytkownika (stałe): bez przycisku cofania u góry (cofanie systemowe; wyjątek – Ustawienia); szuflady z boku NIE MA (1.7) – wyszukiwarka to lupa na środku dolnego paska (`Szukaj.kt`), od 1.29 BEZ okręgu – ikona i podpis „Szukaj” jak każda sekcja, w kolorze akcentu (wymaganie 1.01.2027), ale przeciąganie po pasku jej nie włącza; kolorowa tam, gdzie działa (Home, Rozkłady, Mapa, Odjazdy, mSIP – w dwóch ostatnich same przystanki), w pozostałych sekcjach wyszarzony; ekran startowy to Home (tablica najbliższego przystanku, mapka okolicy,
  ulubione), chyba że w ustawieniach („Widok domyślny”: Home, Rozkłady, Tablica = Odjazdy, Mapa) wybrano inny; NIE MA w niej NetworkMakera i Zarządzania; Takty i Tablica Kierunkowa tylko przy „Dla nerdów”; układ także na tablet w poziomie (`SZEROKO`, pasek sekcji z lewej od 640 dp).
  Dalsze wymagania (29.12.2026): bez eksportu rozkładów i koralików; NIC nie działa w tle (żadnego nocnego odświeżania – bateria): dane zmieniają się na serwerze, a telefon sprawdza je po uruchomieniu i po powrocie po godzinie; miasta zapisane w telefonie
  wybiera użytkownik (`Pamiec` w Okna.kt); przeciągnięcie po dolnym pasku przełącza sekcje, a na końcu otwiera „Więcej” (wymaganie 2.01.2027; powrót palca chowa panel; lupę nadal pomija); „Więcej” (ikona 3×3) otwiera panel nad paskiem,
  ZAWSZE ciemne jak pasek; pasek utrudnień na całą szerokość; tablica na Home stałej wysokości, mapka 500 m z jednym symbolem na zespół, dotknięcie zespołu przybliża (przy KAŻDYM słupku nazwa przystanku, znak słupka i numer), a pustego miejsca nic nie robi; Odjazdy – najwyżej 20 najbliższych; panele Połączeń i Linii zwijane w dół.
  Wymagania z 30.12.2026 (zastępują sprzeczne wcześniejsze): Ustawienia pod „Więcej”, podzielone na działy (`Ustawienia.kt`, `Dzial`; miasto i konto są tam), bez dolnego paska, z przyciskiem cofania przy nagłówku – tylko tam; bez „Wersja web”; sekcje zmieniają się JUŻ w trakcie
  przesuwania palca po pasku; pasek układa użytkownik (`Pasek.kt`: na pasku / w „Więcej” / ukryte – zapis tylko w telefonie); nowa wersja zgłasza się sama po uruchomieniu i powrocie (`sprawdzSamo`; „Później” = doba), okno
  aktualizacji BEZ listy zmian; symbole przystanków lekko zaokrąglone, nadal kwadratowe (`Obrazki.ROG`); zaokrąglenia „średnie” (od 30.12.2026 takie same na stronie: `--r`, `--rOk`, `--rM`): `Rog` w Styl.kt – przyciski i pola 8 dp, okna 14 dp, znaki linii lekko, każdy nowy element z `.rog()` przed `background` i `ramka`; dotknięcie minuty w rozkładzie = godziny na trasie; przesunięcie tabeli = następny dzień; rozkład brygad (`Brygady.kt`); wybór kierunku
  i wariantu linii na mapie (`WyborTrasy`, `core/Mapa.kt` MapChoice). NIE dawać obok przycisku komunikatu drobnym szarym krojem (wygląda fatalnie) – stan pokazuje sam przycisk na całą szerokość (`PrzyciskZeStanem`), a dane są w wierszach nazwa – wartość tej samej wielkości (`Dana`, `Wartosc`).
  Wymagania do wersji 1.8 (30.12.2026): na dolnym pasku najwyżej 5 elementów razem z lupą i „Więcej” (`UkladPaska.MAX = 3` sekcje); przesuwanie palca po pasku przesuwa sekcje razem z palcem i daje delikatną wibrację (`tik`); „Więcej” na dole, przy pasku (wymaganie do 1.17: ikony i przyciski TEJ SAMEJ wielkości co na pasku i w tych samych kolumnach – 5 w rzędzie, środkowa nad lupą, `kolumnyWiecej`; nie wracać do dużych po 3); kropka krańca w nagłówku linii
  na środku wysokości całej nazwy, także dwuwierszowej (`SkadDokad`); powiadomienie mSIP – pasek postępu w kolorze linii z kropką na końcu, nazwa przystanku w osobnym wierszu (`res/layout/pow_jazda*.xml`); położenie w innym mieście = pytanie o przełączenie z „Zawsze przełączaj automatycznie”
  (`InneMiasto.kt`, zmiana w ustawieniach miasta); widżetu na pulpit NIE robić (decyzja użytkownika); w tle wolno działać tylko: jeździe w mSIP, utrudnieniom co godzinę (gdy włączone) i kursowi w mKomputerze (dziś wyłączonym).
  Wymagania do wersji 1.10 (30.12.2026): wyszukiwanie, wczytywanie i komunikaty zamiast treści stoją na ŚRODKU wolnego miejsca, nigdy przy górze – pełnoekranowy stan zawsze w `Srodek { … }`, trwające wyszukiwanie to `Trwa("…")` (Styl.kt); panel „Linie” na mapie: linie kategorii włącza i wyłącza
  dotknięcie całego nagłówka kategorii, bez przycisków kosza i ✓ (nie przywracać); przycisk pojazdów działa także przy podkładzie „Schemat” – chwilowo mapa z pojazdami w tym samym miejscu (`StanMapy.zamiast`, `StanSchematu.okolica`), po wyłączeniu wraca schemat tam, gdzie był; ustawienie podkładu się nie zmienia.
  Czy na mapie są pojazdy, pytać o `s.widacPojazdy`, nie `s.pojazdy`. Język: domyślnie „Język telefonu” (`TELEFONU`, `Slowa.telefonu` – pierwszy obsługiwany z listy telefonu, żaden = angielski – wymaganie użytkownika); wybór języka telefonu jest tylko w telefonie, na konto trafia wyłącznie konkretny język. Testy: `*TestSrodka*`, `*TestJezyka*`,
  `*TestSchematu*`; testy ekranów ustawiają `Slowa.telefon = "pl"`, bo Robolectric ma angielski.
  Ustawienia (wymaganie 30.12.2026: mniej pozycji na liście, każda we właściwym dziale): Konto, Miasto | Ogólne (język, widok domyślny, wersja i aktualizacje), Wygląd (motyw, podstrona Dolny pasek), Powiadomienia | Rozkłady (z podstroną Rozkłady w telefonie), Mapa, mSIP | Dla nerdów (ikona okularów, tylko z kontem).
  Podstrona = `Dzial` z polem `rodzic` (nie ma jej na liście, cofanie wraca do działu). W „Dla nerdów” opcje podrzędne widać zawsze, a przy wyłączonym przełączniku nadrzędnym są wyszarzone (`Przelacznik(enabled=…)`); nowa opcja zależna od `nerdy` trafia tam, nie do innych działów. Test: `*TestUstawien*`.
  Podkład podglądu czasem się nie wczytywał (30.12.2026): wolny brzeg nowego kadru (24 dp) był mniejszy niż próg „pojazd przy brzegu” (26 dp), więc kadr wyznaczał się w kółko i przerywał pobieranie – próg `ZAPAS` zawsze mniejszy niż brzeg w `kadrKursu`; do tego brak ponawiania,
  a równoległe kafelki czytały plik `adres` w trakcie zapisu. `podklad()` zwraca `caly` – przy brakujących kafelkach ponawiać. Test: `*TestPodkladu*`.
- Przypomnienia o odjeździe WYŁĄCZONE w całej aplikacji, kod zostaje (wymaganie użytkownika 30.12.2026): `PRZYPOMNIENIA_ODJAZDU = false` w Powiadomienia.kt; nie przywracać bez pytania i nie usuwać kodu. Zapisane wcześniej przypomnienia i ich budziki kasuje `przywroc()` po aktualizacji. „Przypomnij o wysiadaniu” w mSIP działa dalej.
  Gdyby wróciły: BEZ gotowych wartości do wyboru (wymaganie użytkownika 30.12.2026) – własna liczba minut w `PoleMinut` (wpisana albo – / +, przytrzymanie szybciej), tak samo w Ustawieniach.
- Łączenie linii (`core/Laczenia.kt`, `Laczenia.kt`) jak na stronie, własne łączenia wspólne z kontem; `t/android/laczenia.js` + `PorownajLaczenia`. Ostatnio wyszukiwane – `Ostatnie` w `Szukaj.kt` (tylko w telefonie). Trasy piesze bez internetu – sieć piesza w `Magazyn.kt` tylko dla miast zapisanych w telefonie.
- Objazdy – zawsze z dopiskiem BETA, domyślnie wyłączone (Ustawienia → Rozkłady → „Pokazuj objazdy”). `core/Objazdy.kt` = dtParse/dtRead/dtFor/dtCxl ze strony, `core/ObjazdMapy.kt` = dtMap; czego nie da się odczytać z komunikatu z pewnością, tego nie pokazywać. Zmiana na stronie = zmiana tam i `t/android/objazdy.js` + `PorownajObjazdy`
  (6393 próby i 213 przebiegów, 0 różnic). Ekrany: `Objazdy.kt`, test `*TestObjazdow*` (próbny komunikat na prawdziwym rozkładzie).
- mSIP (`Msip.kt`, `Prowadzenie.kt`, `Glos.kt`, `core/Mowa.kt`): zapowiedzi czyta głos telefonu (TTS), teksty jak na stronie. Głosów Azure w aplikacji NIE dodawać – płatne (decyzja użytkownika 31.12.2026). Powiadomienia (`Powiadomienia.kt`, `Przypomnienia.kt`): przebieg jazdy i – tylko gdy użytkownik sam włączy – utrudnienia
  na ulubionych liniach raz na godzinę; poza tym nic nie działa w tle.
- mSIP, lista przesiadek (wymaganie użytkownika 30.12.2026): dotknięcie kursu NIC nie robi (nie zastępuje wybranego kursu – nie przywracać), przytrzymanie pokazuje mały podgląd (`PodgladKursu.kt`: mapka z pojazdem, obecny i dwa następne przystanki), który znika po puszczeniu palca.
  Gest (`przytrzymaj`) jest na CAŁEJ liście, a nie na wierszu: lista odświeża się co 20 s i wiersz zabrałby gest razem z podglądem; okienko stoi nad listą (na szerokim ekranie obok), nigdy pod palcem, w tej samej kompozycji (nie `Popup`). Test: `*TestPodgladu*`.
  To samo na każdej tablicy odjazdów (wymaganie 30.12.2026; Odjazdy, Home, strona przystanku, okienko przystanku na mapie): przytrzymanie = podgląd, NIE okno przypomnienia (nie przywracać); dotknięcie otwiera kurs jak dotąd.
  Nowa tablica: `Modifier.podgladTablicy` na liście i `podglad = s::podejrzyj` w wierszu; okienko rysuje `PodgladNadTablica` w Powloka – w miejscu przytrzymanego odjazdu: środek okienka na środku WIERSZA (`srodekWiersza`, nie palca), odsunięty tylko przy brzegu ekranu (wymaganie 31.12.2026; stałe miejsce na dole z 1.21 odrzucone jako niewygodne – nie przywracać). Test: `*TestPodgladuTablic*`. PUŁAPKA testów: `czekaj(80)` między `down` i `up` przesuwa zegar Compose o ok. 500 ms, czyli to już
  przytrzymanie – dotknięcie zawsze przez `click(p)`.
  mKomputer: linia trasy bez białej obwódki przy obecnym przystanku; wskaźnik na mapce mały, obwódka niedokładności GPS najwyżej 26 dp (metry są przy ikonie satelity).
- **mKomputer WYŁĄCZONY na stronie i w aplikacji (decyzja użytkownika 1.01.2027), cały kod zostaje.** Przywrócenie sekcji: `MK_ON=true` (index.html, pierwszy skrypt), `MKOMPUTER_JEST = true` (Stan.kt) i `RECORD_AUDIO` w AndroidManifest.xml (mikrofon).
  Osobno ustawienia mKomputera w Zarządzaniu (zapowiedzi, komunikaty specjalne, zmiany tras, uprawnienia): `MK_ADM` (index.html i core/Komputer.kt) – bez nich kierowca zmienia wszystko sam, także angielskie nazwy dworców i drugi język, a dawne zakazy zapisane na kontach nie działają (danych na serwerze nie usuwać).
  Kierowca ma teraz zwykłe sekcje (mSIP, Odjazdy, Połączenia); `#mkomputer` otwiera Rozkłady, adres Zarządzania to `#zarzadzanie` (dawny `#mkomputer-ustawienia` działa). Nowy kod mKomputera zawsze za tymi flagami. Liczba przystanków na liście w aplikacji: `MK_DALSZYCH = 4`, jak na stronie (dawniej 8 – na tablecie za dużo).
  Test strony: t/mkwyl.js (VP=, WL=1 – z włączonym), testy widoków z `MK=1`; aplikacja: `*TestBoku*`, `*TestKomputera*` (sam włącza flagi).
- **Wiadomości administratora do kierowców WYŁĄCZONE na stronie i w aplikacji (decyzja użytkownika 1.01.2027), cały kod i serwer zostają.** Przywrócenie: `MSG_ON=true` (index.html, pierwszy skrypt) i `WIADOMOSCI_SA = true` (Stan.kt). Bez nich nie ma kafelka w Zarządzaniu, przycisku w tabeli kont,
  skrzynki ani zapytań o wiadomości; `#wiadomosci` otwiera Zarządzanie. Nie dotyczy komunikatów o utrudnieniach, Aktualności ani „Komunikatów specjalnych”. Na stronie skrzynka jest w mKomputerze, więc do czytania trzeba też `MK_ON`. Test: t/mkwyl.js, t/stany.js (sam włącza), `*TestKontaApki*`, `*TestKomputera*`.
- Tablet (wymagania 1.01.2027): pasek z boku NIGDY się nie przewija – ile pozycji się mieści, liczy `ileNaBoku`, reszta z ustawieniami jest pod „Więcej” (`OknoWiecejBok`, ciemny panel obok paska); gdy mieści się wszystko, „Więcej” nie ma. Odjazdy i wybór kursu w mSIP były za duże, bo `Powieksz` powiększało samą listę
  do 1,55× względem reszty ekranu – usunięte; wielkość całej aplikacji zmienia tylko `Skala`, nigdy jednej listy. Test: `*TestBoku*` (trzy rozmiary, `-Pzrzuty`).
- mKomputer, gdy włączony (`core/Komputer.kt`, `Komputer.kt`, `EkranKomputera.kt`, `MapkaKomputera.kt`): tylko dla konta kierowcy, które od niego zaczyna (pierwszy na pasku); funkcje i uprawnienia od administratora jak na stronie. `*TestKomputera*` – cała zmiana kierowcy na atrapie serwera kont
  (zegar przyspieszony; także z `-Pokno=w1280dp-h800dp-mdpi`). Atrapa `konta.mjs` pamięta ustawienia administratora między testami – przed `TestKont` uruchomić ją od nowa.
- Konta wspólne ze stroną (`core/Konta.kt`, `app/Konta.kt`): sesja zaszyfrowana kluczem telefonu, zmiany zapisywane jako operacje na dokumencie konta (działają bez internetu i nie nadpisują zmian ze strony). Klucze ustawień te same co na stronie (`ztm.theme`, `ztm.hideVar`, `ztm.hideDepot`, `ztm.tools`).
  Ulubione jak na stronie: rozkład przystanku linii i przystanek. Zasady haseł `pwPol` są w TRZECH miejscach: index.html, proxy/worker.js, core/Konta.kt.
- Zgodność ze stroną sprawdzają programy z `android/core/src/test`: wzorzec robi strona (`t/android/wzorzec.js`, `tablica.js`, `polaczenia.js` – serwer :8765, NODE_PATH), potem `android/uruchom.sh PorownajRozklady|PorownajTablice|PorownajPolaczenia …`
  („różnic 0”; tak samo `PorownajTakty`, `PorownajDiody`, `PorownajKomunikaty` z wzorcami `takty.js`, `diody.mjs`, `komunikaty.js`; `PorownajMowe` – `mowa.mjs`, `PorownajMkomputer` – `mkomputer.js`; `PorownajWiazki` – układ linii na mapie, `wiazki.js`); `SprawdzTrasy` – trasy na mapie bez prostych odcinków, `RysujWiazki` – rysunek zaznaczonych linii do pliku PNG, `TestMagazynu` – pobieranie i praca bez internetu, `TestMiejsc` – miasto według położenia, `TestKont` – konta z prawdziwym kodem workera (`t/android/konta.mjs`, :8771; nigdy na prawdziwych kontach).
- Symbol ustawień w aplikacji: koło zębate (`assets/ikony/ustawienia.svg`, wymaganie 31.12.2026) – nie suwaki.
- Ekrany bez telefonu (Robolectric, z `-Pzrzuty=KATALOG`): `*TestPowloki*` (wyszukiwarka, cofanie, sekcje, mapka), `*TestTablicy*` (Tablica Kierunkowa: plansze, zapis, kolejność, usuwanie, pełny ekran), `*TestKontaApki*` (konto w aplikacji), `*TestAktualizacji*` (nowa wersja zgłasza się sama), `*TestKursu*` (kurs na mapie po północy, kurs brygady z innego dnia), `*TestLaczen*` (łączenia i ostatnio wyszukiwane), `*TestMiasta*` (zmiana miasta według położenia), `*TestObjazdow*`, `*Zrzuty*` [-Pekrany=…] [-Pmotyw=ciemny] [-Pmiasto=…] [-Pokno=w1280dp-h800dp-mdpi] – obejrzeć (opis w Zrzuty.kt; dane i kafelki: `t/android/serwer.py`).
  Dużej mapy tam nie ma: emulator. Emulator bez przyspieszenia: `ANDROID_I_WANT_MY_TCG=yes`, `-accel off`. Cały ekran czarny (także pulpit) = interfejs systemu nie zdążył wystartować w 20 s i restartuje się w kółko, a nie błąd aplikacji: `adb root`, `setprop ro.hw_timeout_multiplier 8`, `stop; start`,
  potem `locksettings set-disabled true`, `svc power stayon true` i `cmd wifi connect-network AndroidWifi open`; w czasie startu nie uruchamiać obok budowania. `adb root` i `stop` dopiero, gdy działa `system_server` (inaczej start zawisa na zawsze); brak internetu mimo połączenia – `svc wifi disable; svc wifi enable` i połączyć jeszcze raz. Duża mapa rysuje się tam 20–60 s.
- Przed zapisaniem na `main`: `gradle :app:lintRelease` – workflow zatrzymuje się na błędach lint, choć aplikacja się kompiluje.
- Wydanie: podnieść `kod` i `nazwa` w `android/wersja.properties`, dopisać zmiany do `android/zmiany.txt` (to widzi użytkownik w oknie aktualizacji), zapisać na `main` – workflow „Aplikacja na Androida” buduje, podpisuje i publikuje w Releases
  (`narzedzia/wydanie.py`), a aplikacje znajdują nową wersję same (`releases/latest/download/wersja.json`). W Releases nie publikować niczego innego jako „latest”.
- Klucz podpisu ma użytkownik (sekrety repozytorium `ZI_KLUCZ`, `ZI_HASLO`); nigdy w repozytorium ani na czacie. Innego klucza nie tworzyć: telefony odrzucą aktualizację (`odcisk_klucza.txt`). `applicationId` bez zmian na zawsze.
- Przyczyny błędów: (1) `sn` linii w indeksie to NAZWY przystanków, a nie słupki – słupki brać z pliku linii albo mapy; (2) „Pokaż na mapie” przed pierwszym otwarciem mapy gubiło linię, bo mapa zerowała swój stan przy otwarciu (`mapaMiasta`);
  (3) w Kotlinie `fun f() = …; dalej` w jednym wierszu nie jest poprawne – funkcja lokalna w osobnym wierszu; (4) porzucone okno instalatora zostawiało „Trwa instalowanie…” (`poOknie`); (5) `return@key` w `key{}` w Compose = `ClassFormatError` przy uruchomieniu
  (kompilacja przechodzi) – treść wydzielić do osobnej funkcji; (6) pole klasy `Stan` użyte przed swoją deklaracją (`nav` przed `konta`) = błąd przy starcie – kolejność pól ma znaczenie; (7) mapka na Home jako drugi silnik mapy (`MapSnapshotter`) długo nie dawała obrazu,
  a emulator się przy niej wyłączył – teraz jeden obraz rysowany z kafelków w tle (`Podklad.kt`, `core/Kafelek.kt`), kolory jak w `assets/mapa_*.json`; (8) szerokość kolumny nie wynika z szerokości ekranu – ile godzin zmieści się w wierszu, liczyć z miejsca, które wiersz naprawdę ma;
  (9) nazwy przystanków na mapie nachodziły na symbole: MapLibre przydziela miejsca od najwyższej warstwy, więc warstwa symboli musi być NAD nazwami i bez `iconIgnorePlacement`; (10) przejazd kamery do punktu liczyć ze środka części mapy nad panelem (`najedz`), a nie całego ekranu.
  (11) linie na mapie rysowane prosto między przystankami: plik linii ma tylko przebieg główny, a warianty – same przystanki; przebieg każdego wariantu brać z pliku mapy (`MapData`, `przebiegi`), w Bydgoszczy, Krynicy i Nowym Sączu z `map.json` (`MapData.path`);
  (12) (dawny układ linii `Bundles` – zastąpiony, niżej 23); (13) `info:true` w komunikatach (przebudowa Kartuskiej) = Aktualności, nie utrudnienia – pole musi być czytane w `Komunikaty.kt`; Aktualności mają tylko te miasta co na stronie; (14) Takty przy przystanku liczyły dwa słupki pod rząd
  jako dwa odjazdy (także na stronie – `depsAtKey`); (15) GitHub Pages po każdym wdrożeniu zmienia ETag WSZYSTKICH plików – telefon pobierał co rano całe miasto od nowa. Teraz spis odcisków `data/pliki.json` (`pliki.py`: budowanie i krok „Zapisz zmiany”; po ręcznej
  poprawce danych `python3 pliki.py`), aplikacja pobiera tylko różnice (`Baza.sync`); (16) numer brygady i „Dla nerdów” działają tylko po zalogowaniu – tak jak na stronie; (17) plan brygad zaczyna się od dnia budowania – dla kolumny „Dni robocze” brać pierwszą datę, która ma dane; (18) wyłączony gest szuflady (`enabled=false`) zamieniał ruch w bok w dotknięcie
  wiersza pod palcem – gest zostaje włączony i nic nie robi; (19) `dotyk("…")` ustawia opis dotknięcia, a nie `contentDescription` – przycisk z samą ikoną potrzebuje `semantics`; (20) słupek dotknięty na mapce najbliższego przystanku nie zawężał tablicy, bo numer był brany tylko dla `wybrany`. (21) godzina w powiadomieniu liczona była w strefie telefonu, a nie rozkładu – zawsze `ZEGAR().zone`; (22) dzień kursu z rozkładu brygad (`Ekran.Kurs.dzien`)
  nie był używany, więc kurs z innego dnia pokazywał pojazd „teraz” – `bezPojazdu`: sama trasa, a w nagłówku brygada i data; minuty kursu na mapie po północy przelicza `DaneKursu` (`StanKursu.dz`).
  (23) linie na mapie rozjeżdżały się i nachodziły na siebie (30.12.2026): aplikacja miała własny, uproszczony sposób – każdy kawałek ulicy osobno przesuwany w bok (`lineOffset`), z szerokością inną niż odstęp. Teraz `core/Wiazki.kt` to dokładnie `parCore` ze strony (434 układy, 3,2 mln punktów,
  0 różnic; nawet `hypot` liczony jak w przeglądarce – różnica ostatniego bitu zmieniała układ), `core/LinieMapy.kt` – przystanki, krańce i prostokąt dotkniętego przystanku jak w renderLabels, `app/LinieNaMapie.kt` – rysowanie. Zmiana `parCore` na stronie = zmiana w `Wiazki.kt` i `PorownajWiazki`. ZASADY: geometria dla
  skali na ekranie (w ruchu co 8 %, po zatrzymaniu dokładnie), źródła bez upraszczania (`withTolerance(0)`), szerokość zapisana przy linii i rosnąca razem z mapą (`sk`, najwyżej 2×; dalej dawny układ blednie), zwykłe przystanki zostają do pierwszego gotowego układu. Nie wracać do `lineOffset`.
  (24) przy szybkim przybliżaniu z całego miasta do ulicy było widać rozciągnięty dawny układ linii – znika już między 1,8× a 4× (`kryje` w Mapa.kt); (25) podpisy dolnego paska ucięte („Połącze…”): jedna wielkość i krój dla wszystkich podpisów naraz (`podpisDla`), wszystkie przyciski tej samej
  szerokości; (26) klawiatura wyszukiwarki ściskała ekran pod spodem i mapka na Home rysowała się od nowa – przy otwartym wyszukiwaniu układ pod nią się nie zmienia (`szuka` w Glowna.kt); (27) ramka rysowana POD treścią traciła rogi pod wierszami z własnym tłem – `ramka` rysuje na treści.
  (28) testy ekranów: `performScrollToNode` przy zatrzymanym zegarze nigdy się nie kończy – `przewinDo` w Zrzuty.kt; (29) `uruchom.sh` w trakcie testów ekranów przebudowuje `core` i daje pozorne `NoClassDefFoundError` – nie uruchamiać obok; (30) `ZEGAR` jest wspólny dla klas testów z jednego procesu – po teście przywracać,
  daty w testach liczyć od dziś (dane zaczynają się od dnia budowania); (31) kolejność linii jak w obiekcie JS: identyfikatory liczbowe rosnąco, potem reszta (`Index.order`) – przy remisie decyduje o wyniku; (32) element dołożony na początek przewijanej listy jest poza ekranem (lista trzyma miejsce) – znak nad listą, nie w niej;
  (33) własny komunikat ustawiony w teście przed pierwszym wczytaniem komunikatów miasta zostaje nadpisany pustą listą – poczekać na `alertyBrak = false`.
  (34) `Canvas` w `BoxWithConstraints` bez rozmiaru ma 0×0: rysunek widać (wychodzi poza element), a gesty nie działają – zawsze `fillMaxSize()` i `clipToBounds()` (bez przycinania rysunek wchodził na boczny pasek tabletu); (35) położenie na schemacie liczone przed wczytaniem właściwego zestawu dawało pusty widok –
  współrzędne każdego zestawu są inne; (36) jednowyrazowe fragmenty ze słownika strony psuły nazwy przystanków („Głosków” → „Voiceków”) – w aplikacji fragmenty tylko wielowyrazowe; (37) szerokość napisu mierzyć po przetłumaczeniu – podpisy paska dobierane do polskich były po niemiecku ucięte.
  (38) układ dolnego paska: działało tylko pierwsze przeciągnięcie – `pointerInput(x, …)` trzyma funkcje z pierwszego rysowania, a po zapisie lista była nowym stanem (`remember(klucz)`), więc gest zmieniał dawną. Funkcje wołane z gestu zawsze przez `rememberUpdatedState` albo stan w kluczu
  `pointerInput`; o zamianie wierszy decyduje droga palca i stała wysokość wiersza, nie `layoutInfo` (po zamianie jeszcze dawne). Na pełnym pasku zostaje sekcja przeniesiona, a schodzi poprzednia ostatnia. Test: `*TestPaska*` (kilka przeciągnięć pod rząd, przewijanie przy krawędzi, układ z boku) – przeciąganie testować zawsze więcej niż raz.
  (39) nieaktywna ikona miała ciemniejsze miejsca, w których stykają się kreski (dyskietka): kolor półprzezroczysty rysowany osobno dla każdej ścieżki. `Ikona` rysuje pełnym kolorem, a przezroczystość daje całej warstwie – półprzezroczystych kresek nie rysować wprost;
  (40) nazwa w dwóch wierszach na pasku i w „Więcej” zachodziła na kolorową kreskę: 21 + 3 + 2 × 14,4 dp nie mieści się nad kreską w `PASEK`. Teraz wiersze `LH2` (`zwarte`), odstęp `POD_KRESKE`, a `podpisDla` ogranicza też wysokość (duża czcionka telefonu); za mała wysokość pola ucina drugi wiersz bez błędu. Test: `*TestPaska*` (dwaWiersze).
  (41) znaki linii w treści komunikatu ucięte w ostatnim wierszu (1.01.2027): znak miał 1,7 wielkości pisma, a wiersz 1,5, do tego Compose przycina górę pierwszego i dół ostatniego wiersza do `lineHeight`. Teraz `T(…, inline=…)` sam daje wiersz co najmniej `WIERSZ_ZNAKOW` bez przycinania (`Trim.None`),
  a znak ma `ZNAK_W_TEKSCIE` (Styl.kt) – element w tekście zawsze niższy od wiersza. Test: `*TestZnakowTekstu*` (zrzut zt_komunikat.png).
  Panel „Linie”, ustawienia trasy (wymaganie 1.01.2027): kierunek i wariant pokazuje i chowa dotknięcie numeru zaznaczonej linii W NAGŁÓWKU panelu – sam panel zostaje taki, jaki był (zwinięty jest podnoszony, żeby było co widać); bez strzałki (nie przywracać). Domyślnie schowane. Każda zaznaczona linia ma własny wybór
  (`StanMapy.trasy`, `trasa(id)`, `wybierz`, `otwarta`). Test: `*TestTrasLinii*`.
  Pojazdy na mapie suną (wymaganie 31.12.2026): duża mapa `MapaZi.pojazdy` 1,4 s, śledzony kurs – pojazd i mapa w tej samej klatce (`sledz`), podgląd kursu – `Ruch` i `miedzy` w PodgladKursu.kt. Przeskakiwały, bo (a) podgląd rysował wprost ostatni odczyt, (b) przy śledzeniu najpierw sunął pojazd,
  a dopiero potem mapa, (c) prawdopodobnie też źródło „poj” układane w tle przy zmianach co klatkę – ma `withSynchronousUpdate(true)` (nie potwierdzone pomiarem). Nowy widok z pojazdem: nigdy nie rysować odczytu wprost. „według rozkładu” zawsze czerwone (`OpisKursu`, `WG_ROZKLADU`).
  Odjazdy podzielone na dwie tablice według kierunku słupków (wymaganie 31.12.2026; Ustawienia → Rozkłady → „Dziel odjazdy według kierunku”, `Stan.kierunki`, domyślnie włączone, tylko w telefonie): `Boards.sides` = depStopBoard ze strony; telefon – jedna pod drugą, szeroki ekran – obok siebie. Test: `*TestKierunkow*`.
  Emulator: MapLibre rysuje przez Vulkan i wywraca się w emulatorze bez karty graficznej – z odmianą `android-sdk-opengl` (podstawić w libs.versions.toml, nie zapisywać) działa, ale ikon na mapie nie rysuje, więc ruchu pojazdów na dużej mapie tam nie sprawdzić. Podgląd: `*TestPodgladu.plynnie`.
  Śledzony kurs na mapie – BEZ położenia użytkownika (wymaganie 31.12.2026; strona i aplikacja), po zamknięciu kursu wraca: aplikacja `bezMnie`/`moje` w Mapa.kt, strona `drawMe`, `meArrow` (`RUN.d`). Test strony: t/bezmnie.js (VP=).
  (42) aktualizacja na tablecie „znikała” po zgodzie w oknie systemu (1.01.2027; przyczyna ustalona z kodu, na tym tablecie NIE potwierdzona): (a) 2,5 s po zamknięciu okna instalacja była uznawana za porzuconą, a ponowne „Aktualizuj” kasowało trwającą sesję (`abandonSession`) – na wolniejszym urządzeniu trwa ona
  znacznie dłużej; (b) odmowa zabezpieczeń (`INSTALL_FAILED_VERIFICATION_FAILURE`) ma ten sam kod `STATUS_FAILURE_ABORTED` co anulowanie i była pomijana bez słowa; (c) wynik skasowanej sesji trafiał do następnej. Teraz wynik tylko dla własnej sesji (`moja`), „Anuluj” po 20 s, każda odmowa z odpowiedzią systemu
  i przyciskiem „Pobierz plik w przeglądarce”. Telefon często instaluje bez pytania (wersja zainstalowana już przez samą aplikację) – okno systemu sprawdzać osobno. Test: `*TestAktualizacji*`, zrzut `-Pekrany=bladinstalacji`.
  Tablica Kierunkowa (`TablicaKierunkowa.kt`, wybór użytkownika 30.12.2026): zakładki Tekst / Wygląd / Zapisane, na szerokim ekranie Zapisane stale z prawej; dane te same co na stronie. „Pobierz jako JPG” (31.12.2026): `obrazTablicy` – widoczna plansza, 1648×240 px, rysowana tym samym kodem co ekran (`diodowa`); miejsce zapisu w oknie systemowym, bez zgody na pliki; tekst przewijany zmniejszany, żeby nie był ucięty.
  Liczenie przyspiesza `app/src/main/baseline-prof.txt` (kod aplikacji kompilowany z góry). Dotknięty przystanek pod panelem – mapa się odsuwa.
- Połączenia w aplikacji (wymagania 31.12.2026; test `*TestPolaczen*`, także `-Pokno=w1280dp-h800dp-mdpi`): początek podróży domyślnie = położenie telefonu (`PoczatekTutaj`: po otwarciu sekcji, gdy pole jest puste; skasowane nie wraca do następnego otwarcia; bez zgody na położenie
  i dalej niż 5 km od przystanków miasta – puste); cofnięcie z wyników i z samej mapy wraca do formularza z zachowanymi punktami, dopiero następne zmienia sekcję. Przyczyna trasy zostającej na mapie po skasowaniu punktu (aplikacja i strona): pole zerowało sam punkt, a nie wynik – punkt zmieniać tylko przez
  `StanPolaczen.tekst`/`miejsce` (oba wołają `bezWyniku`), na stronie `input` w polach `#jpFrom/#jpTo`. Test strony: t/jpkasuj.js (VP=390x844).
  Okienko węzła: nazwy przystanków po przecinku w jednym nagłówku, stacja kolejowa na końcu (`Miasto.wezel`, `smNode`), bez drugiego wiersza szarym krojem.
- Schemat sieci (`core/Schemat.kt`, `app/Schemat.kt`) = moduł `SM` ze strony: te same pliki `data/schemat/`, zestaw z zaznaczonych linii (`smWant`), widoczność nazw tylko ze skali (`smRanges`). Wybór: przycisk „Schemat” na mapie, nad „Pojazdy” (wymaganie 31.12.2026; w ustawieniach aplikacji wyboru podkładu NIE MA – nie przywracać; na stronie zostaje w ustawieniach mapy, tam przycisku nie ma); pojazdów na nim nie ma. Zmiana `smDraw`, `smPrep`, `smStrokes`
  na stronie = zmiana tam. Węzeł przesiadkowy – pole `w`. Test: `*TestSchematu*` (także `-Pokno=w1280dp-h800dp-mdpi`, `-Pmiasto=waw`).
- Języki te same co na stronie (Ustawienia → Ogólne; wspólne z kontem, `ztm.lang`; domyślnie język telefonu). Kluczem jest polski tekst. Teksty tylko z aplikacji: `i18n_app.txt` (`pl|en|de|sk|cs|nl|no`, symbole `{}` tekst, `{n}` liczba, `{d}` data, `{g}` godzina), reszta ze słowników strony;
  po zmianie `python3 build_i18n.py` (albo samo `python3 i18n_app.py`) → `assets/jezyki/*.json`. `T()`, podpisy przycisków, `dotyk`, `contentDescription`, `stateDescription` tłumaczą same; `tr()` pisać tylko poza nimi (powiadomienia, Toast, pomiar szerokości napisu). Nazw przystanków otwartego miasta (`Slowa.nazwy`)
  nie tłumaczy nigdy; słowo interfejsu, które bywa nazwą przystanku („Biała”, „Polska”) – `slowo()`. Zapowiedzi głosowe i komunikaty przewoźników zostają w języku oryginału. Test: `SprawdzJezyki data android/app/src/main/assets/jezyki`, `*Zrzuty* -Pjezyk=de` – w katalogu zrzutów `brak_de.txt` = teksty bez tłumaczenia (przejrzeć).
- Zmiana reguły na stronie w innej sesji (np. S2 w Osowej: przyjazdy i odjazdy, `chgAt`) – sprawdzić `git log` i przenieść do `core`, potem wzorzec i porównanie.
- Testy poza telefonem uruchamiać z `Feeds.RELAY=false` / `-PbezPosrednika` – bez tego aplikacja przy zablokowanym serwerze przewoźnika sama sięga przez `proxy/worker.js`.

## Wierność danych GTFS (wymaganie użytkownika 24.12.2026, stałe)
- Dane przewoźnika obrabiać w jak najmniejszym stopniu: przystanki, słupki, godziny i dni kursu dokładnie jak w pliku. Uproszczenia tylko w wyglądzie strony, nigdy przez usuwanie danych w build.py.
- Dozwolone (i tylko te): wiersze bez wsiadania i wysiadania (zajezdnia, postój techniczny), ten sam słupek zapisany dwa razy pod rząd, kierunek z kolejności przystanków, gdy `direction_id` jest błędne,
  podział kursu „tam i z powrotem” (Gdynia, SPLIT_AT), dni przewidywane po końcu pliku (oznaczone),
  podwójny wpis „granica …” MPK Nowy Sącz (granica stref biletowych – dwa numery w jednym punkcie i o tej samej minucie).
- Kontrola działa też w samym budowaniu (`kontrola.py`, niżej) – nie osłabiać progów, żeby „przeszło”; najpierw znaleźć przyczynę różnicy.
- Po każdej zmianie w build.py: `W=1 python3 t/miasto_build.py <miasto> <plik>` – „identyczne” = „kursy” (każdy przystanek, słupek i minuta każdego kursu); wyjątki: Gdynia (podział), warszawskie M1/M2 (częstotliwości).

## Wymagania użytkownika dotyczące wyglądu (stałe)
- Styl ZbiorkomInfo w każdym nowym elemencie, bez przypominania: szarości, minimalizm, zaokrąglenia „średnie” jak w aplikacji (wymaganie 30.12.2026 – zastępuje dawne „bez zaokrąglonych rogów”; strona i NetworkMaker).
  Tylko ze zmiennych: `--r` (8 px – przyciski, pola, karty, listy, menu), `--rOk` (14 px – okna, panele wysuwane z dołu: same górne rogi), `--rM` (5 px – pola wyboru, małe znaczki i próbki); znaki linii 19 % (długie `.43em`), symbole przystanków `SYM_ROG`.
  Proste zostają: paski na całą szerokość ekranu, wiersze tabel, tablice pełnoekranowe (Odjazdy, mSIP), tablica diodowa i wydruki. Nowy element – sprawdzić t/rogi.js.
- Przyciski jak najmniejsze, same ikony bez widocznych podpisów; podpis tylko po najechaniu kursorem (także w NetworkMakerze).
- Żadnych szarych dopisków-instrukcji w interfejsie („kliknij X, aby…”).
- Mapy (każda obecna i przyszła, także w NetworkMakerze): autorzy i źródła ZAWSZE pod szarym „i” w prawym dolnym rogu, nigdy jako napis na mapie (`srcBtn()`; wymaganie 26.12.2026).
- Styl opisów (wymaganie 29.12.2026) – uwagi, legendy, komunikaty, na stronie i w aplikacji:
  - miejsce po dwukropku, pełną nazwą i w mianowniku, bez odmiany i skrótów: „Przyjazd pociągu z: Gdańsk Wrzeszcz”, „Odjazd pociągu w kierunku: Gdynia Główna” (nie „z Gdańska”, „w kierunku Gdyni”); nazwa brana z danych, nie wpisana ręcznie;
  - linia jako jej symbol, nie tekst („Linia [S2] kursuje…”) – `chip(r,'small inl',true)`, w aplikacji `zeZnakami`;
  - wyjaśnienie pełnymi, rzeczowymi zdaniami: najpierw fakt (na jakich odcinkach, od której do której stacji), potem co pasażer ma zrobić i gdzie – „Linia S2 kursuje na dwóch odcinkach: Gdańsk Główny – Gdańsk Osowa oraz
    Gdańsk Osowa – Gdynia Główna. Celem kontynuowania podróży z Gdyni do Gdańska konieczna jest zmiana składu na stacji Gdańsk Osowa.” (nie urwane „Przesiadka w Gdańsku Osowej.”);
  - opis, w którym jest kierunek podróży, zgodny z kierunkiem oglądanym na ekranie (w rozkładzie do Gdyni „z Gdańska do Gdyni”, w przeciwnym „z Gdyni do Gdańska”);
  - ton urzędowo-rzeczowy, bezosobowo, słownictwo kolejowe i komunikacyjne („odcinek”, „skład”, „stacja”, „konieczna jest”), bez potocznych skrótów; nadal bez dopisków-instrukcji obsługi strony. Teksty podane przez użytkownika wstawiać dosłownie (poza literówkami).
- Podpisy przycisków: nie pytać w trakcie pracy – dobrać zgodnie z dotychczasowymi zasadami i wypisać wybrane podpisy na końcu raportu.
- Komunikat o czynności NIGDY obok przycisku drobnym szarym napisem (wymaganie 30.12.2026; strona i aplikacja). Na stronie tylko wspólnymi funkcjami: `btnSt` – stan w samym przycisku (kółko „Trwa wysyłanie…” → ✓ „Wysłano” → dawny napis; w przycisku z ikoną sama ikona),
  `msgErr` – błąd zwykłą wielkością ze znakiem ostrzeżenia (`.accMsg`), pole w czerwonej ramce, `errAt` – błąd pod wierszem ustawienia, które zapisuje się samo, `okTick` – ✓ przy tym ustawieniu, `cntT` – liczba w napisie przycisku („Usuń 12 kont”). Jedyny przycisk formularza – na całą szerokość (`bFull`).
- Okienka postępu (ładowanie, tworzenie) w ZbiorkomInfo i NetworkMakerze: kręcące się kółko w osobnej kolumnie z lewej, na środku
  wysokości całej treści okienka (tytuł, pasek, liczby), nie obok tytułu – dotyczy też przyszłych okienek.
- Po każdym wdrożeniu przetestować zmienione działanie (nie tylko składnię) i zapisać przyczyny znalezionych błędów (sekcja niżej).

## Znane przyczyny błędów (nie powtarzać)
- **i18n:** w `i18n_src.py` są dwie listy: `ROWS` (całe frazy, klucz = tekst polski) i na końcu pliku `PHRASES`
  (fragmenty podmieniane WEWNĄTRZ dowolnego tekstu). Nowe etykiety dopisywać do `ROWS`, nigdy na koniec pliku –
  krótkie słowo w `PHRASES` (np. „Do”) psuje wszystkie teksty, które je zawierają („Dodaj”).
- **Ten sam polski klucz o dwóch znaczeniach** (np. „Komunikaty” = zapowiedzi mKomputera i ogłoszenia miast) ma jedno
  tłumaczenie – dla drugiego znaczenia osobny klucz z dopiskiem i polska etykieta podana wprost.
- **`typeof X` na `const`/`let` zadeklarowanym niżej w tym samym skrypcie rzuca błąd (TDZ)** – w funkcjach wołanych wcześnie
  odwoływać się do `self.NAZWA` / `var`, nie do późniejszego `const`.
- **Komentarz `//` wstawiany w środek jednowierszowego kodu** połyka resztę wiersza – w kodzie jednowierszowym tylko `/* */`.
  `node --check` tego NIE wykrywa, gdy reszta wiersza była np. deklaracją (`const out=[]` zakomentowane → błąd dopiero w działaniu) –
  dlatego po zmianie zawsze wywołać zmienioną funkcję w przeglądarce.
- **Zamiany tekstu w skryptach Pythona:** zawsze `assert s.count(a)==1` (wzorzec może wystąpić dwa razy albo wcale).
- **Elementy SVG przebudowywane co klatkę (`innerHTML` całej warstwy, filtry `drop-shadow`) migają** – elementy z kluczem,
  przy ruchu zmieniać tylko `transform`; nie wywoływać `appendChild` istniejącego ostatniego dziecka; tekst/zmienne CSS
  ustawiać tylko przy zmianie.
- **Drugi peron („b”, „_a/_b”) w Krynicy/Muszynie** używa przebiegu peronu głównego – bez przycięcia linia kończyła się przy
  innym słupku (przystanki obok linii, trójkąty). Pozycje ręczne sprawdzać względem drogi (OSM).
- **Upraszczanie linii (RDP) usuwało skrzyżowania** w sieci pieszej → sieć w kawałkach, trasy na przełaj. Punkty wspólne
  kilku dróg zachowywać, końce dróg dołączać do sąsiednich.
- **kolej_zb.py gubił `shape_id`** → pociągi rysowane prosto. Przy łączeniu plików GTFS przenosić też shapes.txt.
- **Kolor linii z częstotliwości:** okno szczytu 3 h (2 h kolorowało linie z dwiema godzinami kursów co 15 min).
- **Wygląd zależny od zaznaczenia (np. kolejność dodawania testowych danych) nie oznacza poprawności** – test na danych,
  które użytkownik widzi (prawdziwe miasto, prawdziwa linia).
- **Start strony:** cała strona jest ukryta klasą `html.booting`, aż `bootEnd()` (sekcja z adresu otwarta albo rozkłady gotowe)
  i – przy zapisanym koncie – `bootAccDone()` (konto sprawdzone, najdłużej 2,5 s). Nie zdejmować `navBoot`/`booting` bezpośrednio,
  tylko przez `bootEnd()`. Motyw ciemny ustawiany w pierwszym skrypcie `<head>` (inaczej biały błysk).
- **Panel administratora – reguła `.admMsgI label span{width:6.5em!important}`** dotyczy KAŻDEGO `span` w etykiecie (także
  przycisku listy `.ssel>span`) – kontenery w etykietach jako `div`, a `.ssel>span` nadpisany. `flex:1 1 0%` na textarea w kolumnie
  flex ściska ją do jednej linii.
- **Ronda nie mają `oneway` w kafelkach OpenFreeMap** – zamknięty pierścień drogi wykrywać samemu (drogi.py) i ustawiać kierunek
  przeciwny do ruchu wskazówek zegara. Właściwości obiektu wieloczęściowego są wspólne dla wszystkich części – kierunek tylko na część.
- **Kolory z pliku przewoźnika omijają regułę częstotliwości** – kolory z feedu tylko tam, gdzie to zamierzone (metro/S-Bahn), nie dla całych miast.
- **Kursy „atrapy” w GTFS** (dwa razy ten sam przystanek, zero minut – Bratysława ❄) tworzyły nieistniejący kierunek – pomijać kursy z <2 różnymi przystankami.
- **GTFS-RT bez `vehicle.id`** (OVapi – Amsterdam, Haga): wszystkie pojazdy miały ten sam klucz i rysował się jeden. Klucz: vehicle.id → id encji → numer+kurs.
- **Entur (Oslo) podaje w trip updates tylko opóźnienia, bez czasów** – pozycje z rozkładu przesuniętego o opóźnienie (estVehicles + rtRunDelays).
- **Testy Playwright z czasem rozkładowym: ustawić `timezoneId`** (Europe/Warsaw / Europe/Oslo) – domyślnie UTC i kursy się „nie zgadzają”.
- **Przesunięcie linii równoległych (updatePar)** (ZASTĄPIONE 25.12.2026 – „Linie równoległe – nowy układ”) zmieniane skokowo dawało uskok linii i przystanek obok niej – wygładzane na kilku szerokościach.
- **Podkład CARTO przy przybliżaniu**: rysowanie w każdej klatce zamawiało kafelki wszystkich pośrednich powiększeń (~150 na jedno
  przybliżenie) i bieżące czekały w kolejce. W klatkach ruchu tylko kafelki z pamięci, kafelki opuszczonych widoków przerywane.
- **Zmiana algorytmu tras po ulicach nie działa na stare wpisy `drogi_cache.json`** – klucz z wersją (`r2|`), stare liczone na nowo.
- **Kolejność reguł w `city_kind`**: ogólna reguła „typ 0 → tramwaj” stoi przed blokami miast – wyjątek miasta (S-Bahn Monachium
  zapisany jako typ 0) musi być na początku funkcji. Po zmianie sprawdzić funkcję wyciętą z build.py (`ast` + `exec`) na prawdziwych typach.
- **Nazwy sekcji w wąskiej kolumnie (128 px)**: długie złożenia (niem., nid., norw.) wychodziły pod numery linii. Krótsze tłumaczenie
  albo miękki dywiz `­` w złożeniu; po zmianie tłumaczeń sprawdzić `scrollWidth > clientWidth` nagłówków `.shead` we wszystkich językach.
- **Lista obszarów przepisana w kilku plikach rozjeżdża się** (ixsplit.py nie miał nowych miast → brak data/ix/<miasto>.json →
  strona wczytywała cały index.json, kilka MB, przy każdej zmianie miasta). ixsplit czyta SEP_AREAS z index.html; linia kilku
  obszarów (pociągi km+ns) trafia do każdego z nich. Nowe miasto: sprawdzić, że powstał jego plik w data/ix.
- **Sekcje Nowego Sącza wypisane ręcznie** (`city==='ns'`) – nowy rodzaj linii (kolej) trzeba tam dopisać, inaczej znika z listy.
- **Podpis źródła z ogólną regułą „reszta = mkuran.pl”** dawał nieprawdziwe źródło każdemu nowemu przewoźnikowi – tylko jawne wpisy.
- **Tłumaczenie strony (MutationObserver) zmieniało tekst w polach edycji** (textarea, contenteditable): wpisane „linia” → „Linie”,
  polski tytuł komunikatu po niemiecku. Pola edycji i podgląd tekstu użytkownika w `trSkip`.
- **`execCommand('bold')` nic nie robił w panelu**, bo reguła `.admMsgI label span{font-weight:700}` sprawiała, że przeglądarka
  uznawała tekst za już pogrubiony. Pole edycji poza zasięgiem takich reguł (nadpisanie) – test: wywołać przycisk i sprawdzić HTML.
- **Kolej Krynicy/Nowego Sącza: linie po przedrostku przewoźnika** (`PR_` → K7) zlewały K7, K7P, K46, K3P w jedną linię, a Koleje
  Małopolskie (K7P, K71) były pomijane; pociągi spoza korytarza Krynica–Kraków (Jasło, Marcinkowice) odcinane. Teraz mapa po route_id
  i obszar wokół Nowego Sącza. Blok sprawdzać na scalonym pliku kolej_zb (exec bloku z atrapami choose/build_routes).
- **i18n_nlno.py ma dwa słowniki: `NLNO` i na końcu `WEEKDAYS_NLNO`** – dopisywanie „przed ostatnim `}`” trafiało do dni tygodnia
  i tłumaczenia nl/no nie działały (pokazywał się angielski). Dopisywać przed `}` słownika NLNO (przed `\n}\n\nWEEKDAYS_NLNO`).
- **Nazwy w menu miast wpisane w języku kraju** („Bayern”) nie dostawały polskiej nazwy – w HTML zawsze nazwa polska, reszta języków w ROWS/NLNO.
- **Własne łączenia zapisywane same numerami linii** pokazywały się w każdym mieście z takimi numerami (2+6 z Gdańska w Nowym Sączu).
  Zapis `{c: miasto/grupa, l: linie}`; stare listy = Trójmiasto.
- **Pojazdy estymowane „obok ulicy”**: segPos brał najbliższą z linii rysowanych na mapie (inny wariant, odcinek prosty), a śledzenie –
  przebieg kierunku z pliku linii. Teraz oba z przebiegu kierunku (`estShape`), przystanki po kolei wzdłuż przebiegu; segPos tylko awaryjnie.
- **Przebiegi z pliku „tylko przystanki połączone prosto”** (Bratysława DPB: 363 z 374 kształtów, ~500 m między punktami) –
  dopasowanie do dróg robiło z nich zygzaki przez łąki i rzekę. W NEW_AREAS takie kursy (poza metrem/koleją/promami) po ulicach
  i torach (street_shapes). SHAPES wczytywane są później – grubość kształtu sprawdzać na shapes.txt miasta.
- **Jedno źródło przebiegu dla wszystkiego, co widać na mapie** (linia, pojazd, śledzenie) – nie dopisywać nowego widoku z własnym liczeniem pozycji.
- **Okienka panelu (admDlg) przy zmianie zawartości zamykane i otwierane od nowa** – tło i animacja → miganie całej strony.
  Otwarte okienko: podmieniać tylko tytuł i treść.
- **dBoard – zmiana symbolu zmieniała napisy obok**: miejsce na tekst liczono od szerokości bitmapy symbolu (`W-3-pic.w`), więc każda
  poprawka symbolu przesuwała tekst i zmieniała dobrany krój (węższy pociąg → napis pogrubiony zamiast cienkiego). Teraz stałe miejsce
  `PIC_SLOT` (23 kolumny), symbol wyśrodkowany w nim. Powiększanie symboli zaokrąglać W DÓŁ i ograniczać do 24 wierszy i PIC_SLOT
  (zaokrąglenie w górę dawało 25 wierszy – ponad tablicę). Po zmianie symbolu: test, że tekst (kolumny poza miejscem symbolu) jest
  identyczny dla każdego symbolu i z wersją sprzed zmiany.
- **dBoard – litery równej szerokości**: wyrównanie robione na szkieletach źródłowych (`monoSk` na L_SK, M_SK, S_SK, LC_*), z których
  liczone są wszystkie kroje; krój B liczony z L_SK przeskalowanego 6→7 – wąskie litery dla niego z oryginału (`L_SK0`, `LC_B`);
  kroje dynamiczne `D…` – szerokość z 6 kolumn dla każdej litery (`tw6`), litery 7-kolumnowe przy parzystej szerokości z `DISP6`,
  m/w z `monoMW`. Test: zmierzyć `w` wszystkich liter w FONTS (także `D…` po wyrenderowaniu napisów) – jedna szerokość na krój.
- **Przebiegi rysowane prosto od przystanku do przystanku w nowych miastach (Oslo, Amsterdam, Haga, Bergen, Kilonia, Frankfurt (Odra),
  Kolonia)**: lista plików kształtów `SHAPE_SRC` w build.py była wpisana ręcznie i nie miała miast dodanych później – kursy miały
  `shape_id`, ale kształty nie były wczytywane. Teraz `SHAPE_SRC` uzupełniane automatycznie z `NEW_AREAS`; kurs z odwołaniem do
  kształtu, którego nie ma w pliku, traktowany jak kurs bez kształtu (po ulicach i torach, metro torami). ZASADA: w każdym mieście
  (obecnym i przyszłym) przebiegi w śladzie ulic i torów. Test po zmianie danych: dla każdego data/map_*.json odsetek odcinków > 150 m
  (zdrowe miasto ≈ 5–20 %; ≥ 40 % = proste między przystankami).
- **Cięciwa przez rondo na styku kierunków (190 w Gdyni przy Dworcu)**: `_runs_off` (merged_lines, leaving_runs) doklejał część
  drugiego kierunku prosto do rzutu na pierwszy z odległości do ~45 m. Teraz część dociągana wzdłuż własnego przebiegu, dopóki
  wyraźnie zbliża się do drugiej linii (łuk ronda, zbiegające się ulice) – przy dwóch jezdniach jednej ulicy najwyżej 3 kroki
  (inaczej podwójna linia z łącznikiem). Test: merged_lines starą i nową wersją na kształtach z dopasowanie_cache (t/gl.py) i rysunek
  na tle dróg OSM (t/plot2.py) – nowa nie może rysować więcej linii obok.
- **Odświeżenie w sekcji z ukrytym przyciskiem paska** (Konta – otwierane z Zarządzania; Takty, Brygady, dBoard przy wyłączonych
  narzędziach; mSIP): start i powrót po zalogowaniu klikały tylko WIDOCZNY przycisk – strona zostawała na rozkładach z adresem sekcji.
  Teraz `navCan(v)` (uprawnienie, nie widoczność); gdy nie wolno – `navDrop()` czyści adres. Listy adresów sekcji są w trzech
  miejscach (pierwszy skrypt `<head>`, skrypt paska `H`, `NAV_HASH`) – zmieniać wszystkie; usunięta sekcja (#kreator) przekierowana.
  Test: t/navr.js dla każdego adresu – po przeładowaniu ten sam adres, ten sam widok, zaznaczony przycisk.
- **Przystanki znikające przy przesuwaniu mapy (oddalenie)**: w widoku scalonych przystanków symbol nachodzący na inny był pomijany,
  a kolejność zależała od kadru – po przesunięciu znikała część przystanków. Teraz każdy przystanek w kadrze; miejsce szukane tylko
  dla nazw. Test: t/stp.js – liczba symboli w kadrze = liczba przystanków w kadrze, po kilku przesunięciach.
- **Hub – przycisk wciśnięty (`aria-pressed`) w pasku górnym**: reguły podświetlenia pod kursorem (`html.flat button.plus:hover`,
  `#topMoreMenu .plus:hover`, osobno `… :hover svg{color}`) są silniejsze i ustawiają kolor także na samej ikonie – po kliknięciu
  ołówek był ciemnym kwadratem bez ikony. Stan wciśnięty musi mieć równie silny selektor dla przycisku I dla `svg`. Test: zrzut
  po kliknięciu (kursor zostaje na przycisku).
- **Hub – skala**: wszystko w `calc(…*var(--hk))` (`hubScale`, 1 przy 1440×900, 0,8–1,8); nowy element Huba bez `--hk` nie skaluje
  się. Test: t/hubt.js w 390×844, 1024×700, 1440×900, 1920×1080 – `scrollWidth > clientWidth` widżetów i tablic = 0.
- **dBoard – litery niesymetryczne (O spłaszczone u dołu, dolny ogonek S krótszy)**: `shrinkOrGrow`/`rescale` liczyły pasma wierszy
  od góry, więc dolna połowa litery dostawała inne pasma niż górna. Teraz dolna połowa = lustro górnej; małe litery skalowane strefami
  (`lcScale`: wydłużenie górne, wysokość x – nieparzysta, dolne). Szkielety też muszą być symetryczne (Z, N, z poprawione).
  Test: t/sym.js – S, Z, N obrotowo, O, C, X w pionie we wszystkich krojach (także `D…` po wyrenderowaniu napisów).
- **Hub w zwykłym widoku za duży na dużym monitorze**: skala `--hk` do 1,8 także poza pełnym ekranem. Teraz powiększanie (>1) tylko w `html.hubFs`.
- **Koraliki**: SVG w arkuszu `.ps.korPs` (bez paddingu siatki `.ps`) → `vectorPDF` (svg2pdf, czcionki Roboto/RC). Szerokość arkusza zmienna
  (`data-w` w mm, stały odstęp przystanków), wysokość A4/A5 – `vectorPDF` bierze format z `data-w`. Ulice tylko ze źródła (Gdańsk:
  data/ulice_tri.json, tylko przystanki obszaru `gda` – identyfikatory liczbowe innych miast by się pokrywały) albo z nazwy dwuczłonowej
  (km/kmx/ns/byd) – reszta strony bez zmian nazw.
- **dBoard – grubość**: pogrubianie `dx=1`, `dy` tylko dla krojów ≥15 wierszy; Z ze środkiem jednokolumnowym (dwukolumnowy wyglądał jak Ż).
- **Luka w kursach w środku dnia**: `hourUnion` zwracał tylko godziny z odjazdami – teraz ciągły zakres (`o.real` = godziny z kursami,
  do `roundClock`), puste godziny luki mają klasę `gp` i nie są ukrywane jak zwykłe `eh` w widoku zakładek/zawijania.
- **Linie na mapie przy rondach (wiązka linii)** (ZASTĄPIONE 25.12.2026 – „Linie równoległe – nowy układ”): przesunięta linia po wewnętrznej stronie ostrego zakrętu cofała się (ząbki). updatePar pomija
  punkt, do którego przesunięty odcinek biegnie wstecz. Wygładzanie samych przebiegów (Chaikin w build.py) sprawdzone i odrzucone –
  parLayout rozjeżdżał wiązkę (strzałki przy rondzie). Test: t/krmap1.js (wszystkie linie Krynicy przy Kraszewskiego – Szpital).
- **Ulice, dzielnice, miejscowości przystanków (koraliki)**: ulice.py z kafelków OpenFreeMap (transportation_name, place) → data/ulice/<obszar>.json,
  pamięć w reczne/ulice_cache.json (dodana do commita w update.yml). Miejscowość z najbliższego punktu OSM bywa sąsiednią wsią przy granicy
  miasta – w miastach z obszaru (gda/gdy/sop) albo nazwy przystanku, z OSM tylko poza miastami (oth, km, kmx). Dwie ulice przy skrzyżowaniu –
  wybór po sąsiednich przystankach. Nazwy ulic zawsze 4,2 mm, za długie – na ukos.
- **dBoard – litery w naturalnej szerokości**: wyrównanie wszystkich liter do jednej szerokości (monoSk) dawało za dużo miejsca wokół I, l, t –
  wycofane na życzenie; zostały tylko węższe M/W/m/w.
- **Hub – tło**: `#tdHub` ma `min-height` do dołu okna (hubScale), inaczej tło kończyło się z widżetami. Nazwa miejsca pogody z przystanków
  (bez Nominatim, bez podpisu OSM).
- **Osiedla w Krynicy/Muszynie (koraliki)**: OSM nie ma tam dzielnic – części miejscowości (TERYT/SIMC: Słotwiny, Stara Droga, Zawodzie…;
  w OSM jako neighbourhood/hamlet) z najbliższego punktu bywały sąsiednim osiedlem („Czarny Potok - Osiedle” → Krynica Wieś). Część
  wymieniona w nazwie przystanku ma pierwszeństwo; środek miejscowości = „Centrum”; pojedynczy inny przystanek między dwoma tej samej części –
  do sąsiadów. `python3 ulice.py data --osiedla` liczy osiedla od nowa po zmianie reguły.
- **Koraliki – przesunięcie początku (`x0`) dla pochylonych ulic**: `xl` (położenie ostatniego przystanku) liczone wcześniej zostawało stare –
  linia kończyła się przed ostatnim przystankiem (Bydgoszcz 2). Po zmianie `x0` przeliczać `xl` i odcinki. Nazwy: dworce/stacje zawsze z
  miejscowością, pierwszy człon będący osiedlem/dzielnicą (z ulice.py) zostaje w nazwie przystanku.
- **Dzielnice Gdańska (koraliki)**: najbliższy punkt dzielnicy z OSM dawał złe dzielnice – teraz urzędowy spis ulic dzielnic („Gdańskie dzielnice –
  tu mieszkam, tu działam”, gdansk.pl/download/2018-12/119497…119531.pdf; reczne/narzedzia/dzielnice_gda.py → data/dzielnice_gda.json). Pozycje
  spisu zaczynają się od punktora (U+F09E w pdftotext -layout) – bez tego nazwy z drugiej kolumny i przeniesione do następnego wiersza się zlewały;
  spis bywa na kilku stronach (nagłówek strony pomijać, nie przerywać). Ulica w kilku dzielnicach (Grunwaldzka) – zawężenie po dzielnicy z OSM,
  inaczej cała ulica dostawała dzielnicę pierwszego przystanku. Orunia Górna-Gdańsk Południe nie ma spisu w wydaniu 2018.
- **Koraliki – pasek dzielnic/osiedli wyłączony** (`KOR_DIST=false`; dane i kod zostają). Ulice skrótowo (`korShort`): bez „Aleja/ulica”, tytułów
  i imion z listy `KOR_IMIONA`; „Świętego” zdejmowane tylko przed imieniem (Świętego Ducha zostaje), imię z liczbą rzymską i przydomek zostają.
  Test: t/ksh.js (lista przykładów).
- **Koraliki – skróty ulic: imię przed „z/od”** („Jana z Kolna” → „z Kolna”) – imię i tytuł zostają; imiona połączone „i” zdejmowane razem;
  pseudonim w cudzysłowie po nazwisku pomijany tylko u osób; tytuł przed samym imieniem zostaje (Księcia Bolesława, Św. Antoniego);
  nazwisko nieodmienne (Plater, Callas) – z imieniem. Test na wszystkich ulicach z data/ulice + ulice_tri: t/ks_all.js (zmiany przejrzeć).
- **Koraliki – wersja szeroka** (`ztm.korVer='w'`): ulice zawsze poziomo, odstępy w odcinku ulicy powiększane (pozycje przystanków z tablicy
  odstępów `G`, nie `i*sp`); kompaktowa – stały odstęp i pochylone ulice.
- **S2 w dwóch częściach – kierunki** (już raz poprawiane): kierunek kursu z direction_id pliku albo z najdłuższego kursu (kurs z Somonina, kurs
  Wrzeszcz – Sopot – Gdynia – Karwiny – Osowa) wrzucał „Wrzeszcz → Osowa” i „Gdynia → Osowa” do jednego kierunku – przesiadka w złym miejscu,
  przystanki w złej kolejności. Teraz odniesienie dla S2 to ciąg Wrzeszcz – (przez Rębiechowo) – Osowa – (przez Karwiny) – Gdynia Główna (`_via`).
  Test: t/s2h.py (sekcja kolei + add_rail + blok Trójmiasta na pliku kolej_zb w /tmp/kz/tr) i t/s2p.js (strona z podmienionym data/rp).
- **Ręczna poprawka danych między aktualizacjami nie widoczna od razu**: sw.js podaje zapisaną kopię plików data/ (do 6 h), a adres pakietu
  linii zawiera tylko `generated` z indeksu – po podmianie data/rp/… zmienić też `generated` w data/ix/*.json i data/index.json.
- **S2 – stacja przesiadki dwa razy** (koniec pierwszej części → przesiadka → Osowa z odjazdami drugiej części): build_routes zostawia drugi
  wiersz tej samej stacji (`base = first + second`), a `pat_idx` dla przystanku początkowego obecnego w kilku wierszach bierze wiersz tuż przed
  następnym przystankiem kursu (inaczej druga część zaczynała się w pierwszym wierszu). Test: t/s2d.js – odjazdy w obu wierszach Osowej.
- **Uwagi „Kurs rozpoczyna się na przystanku …” – miało ich nie być**: build.py już ich nie tworzy (kurs zaczynający się dalej bez uwagi;
  bez zabezpieczenia `late` wpadał w „kurs nie zatrzymuje się na: …”), a strona czyści je w danych sprzed zmiany (`noteClean` w loadRoute).
- **S2 na próbę bez podziału na części** (`split_ok` bez kS2). direction_id w pliku kolej_zb jest dla S2 pomieszany (w jednym kierunku kursy
  w obie strony) – kierunki dalej z ciągu Wrzeszcz – Osowa – Gdynia.
- **Koraliki – symbol linii** w lewym górnym rogu, linia zaczyna się na prawo od niego (`x0 = M+BS+8`); wersja bez ulic – wysokość arkusza z treści.
- **Okno eksportu (pvDlg) – siatka `.depDlg` (place-items:center) rozszerzała kolumnę do szerokości powiększonego podglądu** – okno wyjeżdżało
  poza ekran. `.pdfPv{grid-template-columns:minmax(0,1fr)}` + `min-width:0` na kolejnych pojemnikach flex. Panele ustawień (#expPanel, #korPanel)
  przenoszone do okna na czas eksportu i odkładane – nie dodawać im zamykania kliknięciem poza panelem. Test: t/kexp.js (zmiana ustawień →
  przerysowanie, kółko myszy → przycisk „Cały plik”, pobranie).
- **Kolor linii ze zmiennej CSS (`var(--night)`) w SVG koralików** – svg2pdf nie zna `var()`, linia nocna znikała z PDF. Kolor rozwiązywany przez getComputedStyle.
- **Mapa – „Oba kierunki” pokazywało wszystkie warianty**: `varOfLine(id,'main')` bez wybranego kierunku dawał `{main:true}` (cała linia, warianty
  blado). Teraz przy dostępnym wyborze kierunku – trasa podstawowa obu kierunków (`both:true`, przystanki jako zwykłe kropki). Test: t/mapboth.js.
- **Kolonia (VRS) – „rozkład nie został jeszcze opublikowany”**: plik VRS kończy się 12.12.2026 (zmiana rozkładu 13.12), `opEnd` KVB = 20261212 –
  to prawidłowy komunikat. POPRAWKA 24.12: linie KVB SĄ w nv_free z gtfs.de (pod związkiem
  „Verkehrsverbund Rhein-Sieg”, nie pod KVB) – stamtąd rozkład, gdy plik VRS jest nieaktualny (niżej).
- **Koraliki – odgałęzienia wariantów**: jak na schematach przewoźników – własny tor `KVO` niżej, ukośne zjazdy z zaokrągleniem, nazwy przystanków
  odgałęzienia POD torem (tym samym skosem, `text-anchor=end`); ich długość nie liczy się do wysokości nazw nad linią, miejsce pod linią `VB`.
- **Symbole przystanków na mapie**: kwadraty w kolorze rodzaju transportu z białą ikoną z `ICONS` (te same co w sekcjach rozkładów, `SYM_IC`),
  kreska 3,4 w jednostkach ikony. Dawne okrągłe znaki z literą zachowane jako `symSVG_ring` (nieużywane) – powrót: zamienić nazwy funkcji.
  Ikony brać z `ICONS` (nie przepisywać ścieżek ręcznie – w podglądzie zgubiły się światła pociągu i okno promu). Test: t/symt.js (Gdańsk, Praga).
- **Koraliki – wysokość arkusza z treści we wszystkich wersjach** (nie A4/A3… – pusty pas nad nazwami przystanków), margines górny `top=24`.
  Pasek boczny okna eksportu: nagłówki grup (`.expFmt>span`) wielkimi literami NAD opcjami (`.pdfPvSide .expFmt` w kolumnie).
- **Linia trasy w tabeli przystanków arkusza rozkładu**: ramka `border-left:.5mm` (zaokrąglana do pełnych pikseli, przesunięta względem kółek)
  z `opacity:.6`, a w skróconej liście (`tr.gap`) kropkowana bez przezroczystości – linia „przerywała się i bladła”. Teraz pasek `background`
  szerokości .5mm w pełnym kolorze, bez kropkowania przy pominiętych przystankach (kropkowanie tylko `tr.brk`). Test: t/ttl.js (podgląd i PDF).
- Strona przystanku: usunięty przycisk „← Wszystkie linie” (rolę pełni strzałka przy logo).
- **Koraliki – pasek z nazwami miast**: przełącznik `ztm.korTown` (domyślnie włączony) w panelu eksportu i w druku seryjnym; zapis w `KOR_OPT.town`
  (warunek przy `bands.push('town')`). Test: t/town3.js (N3 – pasek włączony i wyłączony) i t/town2.js (trasy z paskiem).
- **Koraliki – odgałęzienia wariantów w jednolitym jasnym kolorze**: obrys półprzezroczysty (`stroke-opacity`) nakładał się w miejscach
  styku (kropka na linii, skrzyżowane odcinki) i wychodził ciemniej niż reszta. Teraz pełny jasny kolor `korPale(lc)` bez `stroke-opacity`.
  Test: t/palet.js (N=127, warianty włączone) – w SVG nie ma `stroke-opacity` .38/.45, zrzut kropki na odgałęzieniu jednolity.
- **Spójność wyglądu (przegląd 12.2026)**: jeden przycisk główny – tło `var(--fg)`, tekst `var(--bg)` (jak `.accBtn.pri`), nie czerwony `--brand`;
  tytuły sekcji 1,35rem/700 (`.boardH`, `.jpSide h2`, `.tdBody>h2`), nagłówki podsekcji .98rem/600 (`.side h2`, `.notes h3`); przyciski
  ikon w treści `var(--ib)` (nie stałe 40 px); przyciski mapy Połączeń z klasą `mapZoom` (te same co w Mapie, nie osobny styl `.jpZoom`);
  ikony w przyciskach opcji 18 px. Test: t/audit2.js (zaokrąglenia, cienie, kolory przycisków, rozmiary nagłówków we wszystkich widokach) i t/vfix.js.
- **Mapa – przystanki i etykiety (12.2026)**: przy oddaleniu powyżej `SYM_K1` przystanki jako kropki (jedna ścieżka na kolor, `vector-effect:
  non-scaling-stroke` – stała wielkość w pikselach także w klatkach przybliżania); etykiety „wszystkie albo żadna”: do `SYM_KL` każdy
  przystanek ma nazwę (12 miejsc wokół symbolu, a bez wolnego – miejsce z najmniejszym nakładaniem), dalej żadnych; perony osobno (`split`) –
  każdy peron z nazwą i numerem ze znakiem słupka (`g.msp`). Wszystkie pociągi (SKM, S-Bahn, Esko, kolej) jednym zielonym symbolem `SYM_R`.
  Przycisk czyszczenia (#mapClear) przenoszony przez renderMapList do wiersza Kafelki/Lista – referencję brać PRZED `box.innerHTML=''`.
  Test: t/np.js (Nowy Port i Śródmieście przy kilku przybliżeniach – liczba symboli = liczba etykiet), t/mtop.js.
- **Hub – przenoszenie widżetów**: HTML5 drag & drop dawał półprzezroczystą kopię i kursor zakazu. Teraz własne przeciąganie (pointer events,
  `setPointerCapture`): widżet `position:fixed` za kursorem, w jego miejscu `.hubPh`, kolejność z DOM po puszczeniu (widżety ukryte w stylu – zostają).
  Test: t/hubdrag.js.
- **Hub – „skok” lewej części po kliknięciu notatek**: kolumna boczna obejmuje dwa wiersze siatki (`main side`/`wide side`); pasek formatowania
  notatek (widoczny tylko przy fokusie) wydłużał ją, a nadmiar wysokości szedł do wiersza `main` – sekcja `wide` zjeżdżała w dół. `.hubS-a` ma
  `grid-template-rows:auto auto 1fr` (nadmiar trafia do ostatniego wiersza). Test: t/hubdrag.js (położenie `.hubWide` przed i po fokusie).
- **Hub – przypomnienia** (`hubUI().rem`, widżet `rem`): data strzałkami albo kliknięciem dnia w kalendarzu (dodaje widżet, jeśli go nie ma), godzina
  wpisywana (bez systemowego wybieraka). Kalendarz: przełączanie miesięcy (`HUB.calOff`), znacznik pod dniem z przypomnieniem. Test: t/hubrem.js.
- **i18n_src.py – kolejność języków w ROWS: pl, en, de, sk, cs** (wcześniej dopisano „Pasek z nazwami miast” z cs i sk zamienionymi). NLNO: (nl, no).
- **Wstawianie CSS do index.html: NIE przed pierwszym `</style>`** – pierwszy taki tekst jest w napisie `document.write('<style id="thBoot">…</style>')`
  w skrypcie `<head>` (motyw ciemny przed startem); wstawka tam psuje skrypt startowy. Wstawiać przed `</style>` bloku z regułami, do których się dopisuje.
- **Mapa – przystanki tylko w dawnym kadrze**: renderLabels liczy przystanki dla widoku z chwili rysowania, a część zmian widoku (śledzenie pojazdu
  `runCenter`, dopasowanie, powrót) wołała samo `applyVB()` bez renderLabels – po oddaleniu/przesunięciu przystanki były tylko tam, gdzie wcześniej
  widok. Teraz applyVB po 120 ms porównuje `MAP.lblVB` (widok ostatniego renderLabels) z `MAP.vb` i rysuje ponownie. Test: t/runf.js.
- **Śledzony pojazd**: bez numeru linii obok symbolu i bez symboli linii przy krańcach (`term` pusty dla `vs.l==='run'`) – numer jest w nagłówku.
- **Hub „Kafelki” – siatka** (`hubGridRender`, `hubPack`, `hubGridDnD`): 12 kolumn (8 przy ≥600 px, 4 na telefonie: mały – pół, średni/duży – cała),
  wiersz 64 px·hk; `u.grid[klucz]={s,x,y}` (klucz: typ widżetu albo `st:<id przystanku>` – przystanki mają stałe `id`); rozmiary w `HUB_SZ` (na typ),
  zawartość wg `data-sz` kafelka (CSS + hubCal/hubRem/hubFill). Pakowanie „grawitacją w górę” – brak dziur i nakładania. Test: t/hubgrid.js
  (rozmiary s/m/l bez przewijania treści, zmiana rozmiaru, przeniesienie, 0 nałożeń) i t/hubt.js.
- **Hub na tle**: widżety, tablice i pasek powitania z matowego szkła (`--hubGlass` = `--bg` 80 % + `backdrop-filter`), nie białe prostokąty.
- **Komunikaty – pogrubione pierwsze zdanie urwane na skrócie** („Z powodu awarii tramwaju na p.” – „p.” = przystanek): koniec zdania szukany
  po kropce, a `AL_ABBR` nie miał „p.”. Dopisane skróty: p, przyst, kier, ostr i stopnie/tytuły (gen, płk, prof, dr…). Test: t/alp.js.
- **Hub – siatka, poprawki 12.12**: wiersz siatki 16 px (krok 32 px), wysokości w `HUB_SZ` dobrane pomiarem treści (t/hubmeas.js – każdy kafelek
  osobno, klon poza siatką; pomiar w siatce przekłamuje, bo kafelki w jednym wierszu wyrównują wysokość). Animacja przestawiania (FLIP, `el.animate`)
  tylko przy zmianach – przy rysowaniu (`hubGridRender`, ResizeObserver) `still=true`, inaczej pomiary w trakcie animacji (np. przycinanie wierszy
  tablicy) zostawiały 1 wiersz. Tablica w kafelku: wierszy tyle, ile się mieści (przycinanie po wyrenderowaniu), `--nrows=1`.
  Tablica upuszczona na tablicę ≥6 kolumn: obie po połowie (`g.w`), para trzymana, dopóki kursor nad partnerem albo nad ramką (inaczej ramka
  spychała cel spod kursora i para „mrugała”); `hubUnpair` przywraca pełną szerokość samotnej tablicy. Tryb edycji: treść kafelków
  `pointer-events:none` (wybór przystanku `.hubSE` i perony – wyższa specyficzność), przyciski kafelka nad treścią. Tablicę dodaje się z menu
  „Dodaj widżet” (pusta, przystanek wybierany w tablicy). Test: t/hubg2.js (menu, pusta tablica, wybór, klik w edycji, para, przywrócenie), t/hubg3.js.
- **Mapa – linie w wiązce różnej szerokości i nieprzylegające** (ZASTĄPIONE 25.12.2026 – „Linie równoległe – nowy układ”): (1) kreska zaznaczonych linii 6 px przy miejscu 4,4 px – linie rysowane później
  zasłaniały sąsiednie (widoczne 2–10 px); (2) punkty linii zapisywane `toFixed(2)` w jednostkach mapy – przy dużym przybliżeniu 0,01 j. ≈ 1,7 px,
  więc sąsiednie linie rozjeżdżały się i nachodziły o ±0,8 px. Teraz miejsce = kreska = `PAR_W` (5 px), dokładność punktów zależna od skali
  (`DP`, błąd < 0,05 px), a pod wiązką kopie linii o 0,8 px szersze (`#mapLinesU`, `parUnder`, widoczność z obliczonego stylu linii,
  MutationObserver) – wypełniają szczeliny wygładzania krawędzi. Test: t/parm.js (odległości prostopadłe sąsiednich linii = 5,00 px w kilku miejscach),
  t/parw.js (zrzuty DPR 2), t/paru.js (kopie = widoczne linie po zmianie zaznaczenia).
- **Mapa – przystanki obok przesuniętych linii**: kółko przystanku stało w punkcie z danych (oś ulicy), a linie wiązki są przesunięte w bok – przystanek
  wypadał obok swojej linii. renderLabels rzutuje przystanek na narysowane (przesunięte) polilinie zaznaczonych linii przystanku (środek rzutów,
  gdy przystanek obsługuje kilka). Test: t/stpar.js (odległość znacznika od najbliższej linii ≤ pół szerokości miejsca).
- **Zapowiedzi – „Janowo SKM” z pauzą**: `gdTownSay` dzielił nazwę z miejscowością z listy TOWNS („Janowo: SKM”). Sam dopisek stacji (PKP/SKM/PKM/PKS)
  nie jest częścią miejscowości – bez podziału. Skróty czytane literami dopisywać do GD_SAY („ROS” → „er o es”, inaczej głos czyta „rosyjski”).
- **mKomputer – ustawienia (Wygląd, Zapowiedzi)** jako duże przyciski wyboru `.mkSO` (aria-pressed), nie listy rozwijane; łapa „na żądanie” zaraz
  po nazwie (`.mkStops b{flex:0 1 auto}`, `.pf` z `margin-left:auto`) i w kolorze tekstu wiersza (biała na tle aktualnego przystanku).
- **Ekran przystanku**: ustawienia (`data-ctx="sp"`, wybierane przy adresie `#s…`) – tylko „Pokazuj przeszłe kursy” (`ztm.spPast`, domyślnie
  wyłączone; minione kursy ukryte, opóźnione wg odjazdów na żywo zostają). Lista dnia dopisuje kursy dnia poprzedniego po północy (godziny ≥ 24:00
  z `prevDs`, przesunięte o −1440) – bez tego linii nocnych nie było rano. Minitablica: dotknięcie → `openRunOnMap(d, sch)`.
- **Leaflet (NetworkMaker) – rysowanie własne w `_updatePath` po niewidocznym kole**: `_fillStroke` zostawia `ctx.globalAlpha` = fillOpacity (0),
  więc własny rysunek był niewidoczny. Ustawić `ctx.globalAlpha=1` w `save()`. Symbole przystanków jak na mapie ZI (STOP_IC/STOP_C), podkład domyślnie CARTO.
- **Etykieta peronu na mapie**: symbol słupka rysowany PO numerze (`text.msn.msp`) – obwódka tekstu (stroke 5 px) numeru zasłaniała prawy górny róg symbolu.
- **Przycisk w `html.flat`**: reguła `html.flat button:not(...)…{border-color:transparent!important}` ma dużą specyficzność (wiele `:not()`) – ramkę
  przycisku nadawać selektorem z id (`#mapClear`, `#jpPrefB`…), klasa nie wystarcza.
- **Cofanie tylko w obrębie sekcji** (`navStep`): zmiana sekcji paskiem zwija historię (`history.go(-_i)`, popstate/hashchange przechwycone w fazie
  capture, zarejestrowane PRZED innymi) i zastępuje pierwszy wpis. Przejścia z treści do innej sekcji – `navLink()` przed otwarciem (kurs na mapie,
  „Pokaż na mapie”, mSIP z mapy, Konta z Zarządzania) albo zmiana `location.hash` przy `NAV_SILENT` (przystanek z mapy, z Aktualności) – zwykły wpis.
  Po własnym `replaceState` w przechwyconym popstate wywołać `navHistSync()` (licznik `_i` dla wpisów z samego adresu), inaczej `_i` rośnie od starej
  wartości i `history.go(-_i)` wychodzi poza historię (nic nie robi). Test: t/navb.js, t/navb2.js.
- **Pojazd bez rozpoznanego kursu**: ten sam widok śledzenia (`d.noRoute`, `runTickNR` – pozycja z `gdVehicles()` po id), w panelu „Brak informacji o trasie”.
- **Mapa – pojazd dotknięty w widoku pojazdów**: `runInit` (ukrycie mapy do ustawienia widoku) tylko przy wejściu z innej sekcji; z samej mapy
  mapa zostaje (`RUN.fly`), `mapKeepView(r0)` przesuwa widok tak, by po zmianie układu (panel, ukryta lista) mapa stała w miejscu, a `mapFly`
  zbliża płynnie (skala wokół stałego punktu, `previewVB` w klatkach, dotyk/kółko przerywa). Panel wsuwa się (`.rpIn`), na telefonie stała wysokość 42 %.
- **Mapa na telefonie**: „Lista linii” w pasku nad mapą (`#mlTog` przenoszony do `.mapHead`), bez +/−, ortofotomapa w ustawieniach (`mapOrtoSw`,
  przycisk `#mapOrto` ukryty, ale zostaje – przełącznik go klika), liczba pojazdów w pasku przy dolnej nawigacji. Kolory opóźnień: `ztm.vehDl`,
  `vehDlOf` (ZTM Gdańsk – `vehDelay` jak na tablicach, wcześniej wartość z pliku; zbiorkom/VBB/szacowane – `delay` w s), `vehDlCol`.
- **Pasek utrudnień przy przełączaniu sekcji**: między zamknięciem jednej sekcji a otwarciem drugiej `NAV_CUR` chwilowo = 'tt' i Rozkłady (z paskiem)
  były widoczne. Kliknięcie paska ustawia `NAV_GOING`; `abSync()` (w navMark) ukrywa pasek (`html.abHide`) i treść Rozkładów (`html.navGo #app`),
  dopóki sekcja docelowa się nie otworzy (najdłużej 2 s). Test: t/swf.js (klatki: pasek/`#app` w trakcie przejścia).
- **Zmiana rozkładu 13.12.2026 – pociągi ze starego rozkładu**: budowanie o 0:59 wzięło pliki przewoźników z zbiorkom.live sprzed zmiany
  (nowe wystawione o 5:30), a codzienne uruchomienie (cron 2:30 UTC) GitHub opóźnia o wiele godzin albo pomija. Skutek: cały dzień stary
  rozkład pociągów, WKD zniknęła (jej stary plik kończył się 12.12). Teraz kolej_zb.py zapisuje Last-Modified plików (data/kolej_wersje.json),
  a co godzinę `kolej_zmiana.py` (bramka w update.yml) uruchamia budowanie, gdy przewoźnik wystawił plik z nowszego dnia. Po zmianie rozkładu
  sprawdzić: liczby tras/kursów w logu (`kolej zbiorkom.live: …`) względem bieżących plików i trasy kolejowe znikające z indeksu (t/railchk.js).
  Nowe oznaczenia tras w plikach przewoźników (np. „IC” bez kategorii) dopisywać do KR_LINES.
- **Przejścia między sekcjami (View Transitions, `railVT`)**: w wywołaniu `startViewTransition` przeglądarka nie rysuje klatek – oczekiwanie na
  otwarcie sekcji przez `requestAnimationFrame` nigdy się nie kończyło (obraz zamrożony). Sprawdzać `setTimeout`-em; najdłużej 550 ms.
  Nie przy starcie (`booting`/`navBoot`/`!NAV_READY`).
- **Wstawianie przed znacznikiem, który występuje też w komentarzu**: `rindex('<script id="gestTest">')` trafił w tekst komentarza wewnątrz tego
  skryptu – styl wylądował w środku JS. Szukać pełnego otwarcia z początkiem treści (`'<script id="gestTest">/*'`) i sprawdzać `count==1`.
- **Wersje próbne do usunięcia jednym poleceniem**: gesty – element `<script id="gestTest">`, większe pola dotyku – `<style id="t44Test">`
  (przed `</body>`); nic poza nimi od nich nie zależy.
- **Telefon – panele przeciągane** (`sheet()` przy `BRAND`): `#mapList`, `#runPanel`, `#mapPop` (okienko przystanku jako panel u dołu); uchwyt
  `.shGrab` dokładany MutationObserverem (treść paneli jest przepisywana `innerHTML`). Wysokość w stylu elementu, progi w ułamkach wysokości mapy.
- **Start**: zarys strony `#bootSk` widoczny tylko z `html.booting`; konto i jego dane pobierane równolegle (`dP` w accLogin0), limit czekania na konto 1,8 s.
- **Widoki mapy w górnym pasku**: `.mapViews` przenoszone przy starcie do `header.top` (klasa `topViews`), widoczne tylko z `html.secMap`
  (navMark) i poza śledzeniem (`#mapModal.run`); `.mapHead` widoczny tylko w widoku kursu. Motyw/język/konto/ustawienia
  zawsze w „⋯” – przyciski wstawiane do paska ustawiać przed `#topMoreW`, NIE przed `.langWrap` (ta jest już w menu – gdFull lądował w menu).
- **Lista linii na telefonie = stały panel** (`sheet(L,{peek:52,label:'Linie'})`): zwinięty pasek u dołu, przeciąganie/dotknięcie uchwytu.
  Przy `setPointerCapture` cel `pointerup` to panel, nie uchwyt – „dotknięcie uchwytu” zapamiętywać w pointerdown (`st.grab`).
  Etykieta uchwytu tworzona w `ensure()` (treść panelu przepisywana `innerHTML`). Test: t/mlist.js.
- **Mapa – rozmiar SVG z ResizeObservera** (`elWH`, unitsPerPx/baseUPP): `clientWidth` czytany w klatce po zmianie atrybutów wymuszał
  przeliczenie układu (najdroższa funkcja JS w profilu przybliżania). Przy `resize` okna pamięć unieważniana (`_whG`). Pojazdy: indeks tras
  `VEH.rix` (zamiast `IDX.routes.find` na każdy pojazd) i płynne przejście położenia (`vehXY`, `VEH_AN`, rAF tylko w trakcie przejść,
  skok >2 km bez animacji, prefers-reduced-motion – bez). Test: t/vanim.js, profil t/mprof.js.
- **Odjazdy – lokalizacja**: najpierw ostatnie położenie (≤90 s, `ztm.here`), w tle odczyt (koniec ≤25 m albo 4 s, maximumAge 15 s);
  tablica zmieniana tylko przy przesunięciu >30 m. Testy geolokalizacji: zi.test to http – Chromium odmawia; podmieniać `navigator.geolocation`
  w addInitScript (t/dloc2.js).
- **Planer – środki transportu jako pola wyboru** (`label.jmCk`): reguła `display:flex` przesłania atrybut `hidden` – dopisany `[hidden]{display:none}`.
- **Wyszukiwarka – brygady** (`k:'g'`, „6/3”, „106/03”): tylko gdy przewoźnik linii w BG_SRC i `navCan('bryg')`; otwarcie klikiem przycisku
  paska (zmiana `location.hash` na #brygady nie otwiera narzędzia), `BG.want` rozwija i przewija brygadę. Test: t/bgs.js.
- **Hub na telefonie** (`hubPhone`, ≤600 px, poza edycją): jedna kolumna – powitanie z pogodą, zmiany w ruchu, „Najbliżej ciebie”
  (2 przystanki z `hubNearStops`, położenie tylko przy udzielonej zgodzie albo świeże `ztm.here`; inaczej przycisk), ulubione tablice
  i rozkłady ☆, przypomnienia. Ołówek – zwykła siatka. Klasa `.hubPh` jest ZAJĘTA (miejsce przeciąganego kafelka, obrys kreskowy) – układ
  telefonu to `.hubPhn`. Ramki/linie w przyciskach przez pseudoelementy (`html.flat button` zeruje border i box-shadow).
  Hub domyślnie na pasku (`persCfg` `hub1`) i – na telefonie, z kontem, bez adresu sekcji – ekran startowy (`hubStartPhone` w accLogin).
  Test: t/hph1.js, t/hph5.js (komunikaty: `ALERT_BY.tri={list}` – `alertsOf` to const, podmiana window.alertsOf nic nie daje).
- **Brygada z wyszukiwarki = okienko z rozkładem tej brygady** (`bgPop`), nie sekcja Brygady (może być wyłączona). Test: t/bgs2.js.
- **gdFull poza mSIP**: topFit przywraca przeniesione elementy na miejsca w pasku po `gdTopBtns(false)` – przycisk zostawał w pasku/menu
  w innych sekcjach. Widoczność z `html.secGuide` (navMark), wygląd w menu `#topMoreMenu #gdFull`. Widoki mapy w pasku – same ikony z title.
- **Sekcja Brygady usunięta** (`toolAllowed('bryg')` = false, przycisk paska usunięty – NAV_DEF czytane z DOM): rozkład brygad linii w okienku
  z widoku trasy (`#bgLineBtn` w `korLineBtns`, `bgLineDlg` → `bgList` do `#bgMain` w okienku). Test: t/bgl.js. **Wiadomości** – funkcja Zarządzania
  (`data-mka="msg"`, przycisk paska ukryty jak Konta).
- **Lupa na środku paska (telefon)**: `gsCenter()` po każdym topFit – `header.top.gsMid>#gsMob` absolutnie na środku, nazwa miasta przycinana
  przed lupą, a gdy przyciski z prawej sięgają środka – `gsFree` (dawne położenie). Reguła `html.secMap header.top:has(>.mapViews) .themebar
  {margin-left:0}` działa też w widoku kursu (widoki ukryte) – osobne `margin-left:auto` dla `#mapModal.run`. Test: t/gsc.js (środek lupy = W/2 we wszystkich sekcjach).
- **Obrócona mapa – pojazdy prosto**: płótno pojazdów obrócone z powrotem o `-MAP.rot`, strzałka i strona numeru z kąta `ang+MAP.rot`; setMapRot rysuje pojazdy
  od nowa. Widok kursu: bez X (`#mapRunX`), bez „Pokaż całość” (`#mapReset`, ikona SVG zamiast znaku ⤢), bez „→” przed kierunkiem. Trzy kropki pionowo.
- **Menu „⋯”**: etykiety bez bieżącej wartości (txt obcina po „: ”), kropka trybu konta przy ikonie (`#topMoreMenu #accTop.on::after`).
- **mSIP – przesiadki**: kierunek (`.dh`) i przystanek przesiadki (`.ds`) jedną wielkością (`--gs*.74*.85`). Test: t/gtr.js.
- **Lista linii – Kafelki/Lista jako ikony** (`.mlMode`, bez ramek, wciśnięty = ciemny kwadrat; `title` przejmuje system podpowiedzi jako `data-tip-t`), w panelu na telefonie odstęp 14 px od nagłówka. Test: t/mlt.js.
- **Telefon: `header.top` z prawym odstępem 4 px** („⋮” przy krawędzi); przyciski nad rozkładem (`.lhead .tools`) w jednym rzędzie (nowrap, 40 px, odstęp 2 px). Test: t/tb2.js, t/tb.js (360 px, dotyk).
- **Własna lista rozwijana (`sselOpen`) brała tło z przycisku** – półprzezroczyste tło przycisku (okienko brygad) dawało przezroczystą,
  nieczytelną listę. Tło/ramka listy tylko kryjące, inaczej `var(--bg)`/`var(--line)`. Okienka brygad: „Trwa wczytywanie…” na środku,
  bez przewijania (`.bgPopB:has(.loading)`). Test: t/bgdd.js.
- **NetworkMaker – plik z konta otwierał STARĄ wersję**: Cloudflare KV przez kilkadziesiąt sekund po zapisie potrafi oddać poprzednią
  wersję (pamięć odczytów w punkcie sieci) – otwierał się projekt sprzed zmian (np. z usuniętymi wariantami 112/212), a autozapis
  nadpisywał nim najnowszy. Teraz czas zapisu każdego pliku pamiętany w przeglądarce (`gdn-acc-saved`), `accFetchFresh` ponawia odczyt
  do ~1 min, starszej wersji nie otwiera (accOpenFile – komunikat, accAutoOpen – zostaje projekt z przeglądarki). Test: t/nmacc.js.
- **NetworkMaker – przystanki jak na mapie ZI**: powyżej 14,4 m/px kropki (`NM_DOT_MPP`, = SYM_K1), nazwy od 3,33 m/px (`NM_LBL_MPP`, = SYM_KL);
  `nmMpp()` z powiększenia i szerokości geograficznej środka. Test: t/nmdot.js.
- **Rozkład brygad w widoku linii** (`BG_INLINE=true`): `#l<id>-b` (przycisk `#bgLineBtn` przełącza, wciśnięty = ciemny – selektor także dla `svg`),
  `#l<id>-b<nr>` z wyszukiwarki (rozwinięta i przewinięta brygada, `scroll-margin-top` pod pasek). Widok zamiast kierunków (`.bgDirs`,
  `bgLineView` → `bgList`). Powrót do okienka: `BG_INLINE=false` (bgLineDlg/bgPop zostają). Test: t/bgin.js.
- **Widok brygad – układ**: dzień w miejscu przełącznika okresu (`.wkGrp` ukryty, `#bgDate.bgDaySel` przed nim), podsumowanie pod listą
  (`.bgFoot`), lista wyśrodkowana (760 px), przycisk śledzenia `.bgTrack` (wyszarzony bez pojazdu na żywo; `bgTrack` → `gdVehicles` po numerze
  taborowym → `vehOpen`). Liczba kursów `.bgN` w pionie: `grid-row` tylko na tyle wierszy, ile ich jest (`:has(.bgVeh)`) – span 9 dawał puste
  wiersze z odstępami. Linie w przyciskach przez `::before` (html.flat zeruje border). Test: t/bgin3.js.
- **dBoard – grubość jak na tablicach DPP (Praga)**: napisy jednowierszowe najpierw z kreskami 3-diodowymi (`dispFont(h,2,f)`, dy=dx przy h≥15),
  wolą niższe napisy (do 15 wierszy) niż cieńsze; 2-diodowe dopiero, gdy nic się nie mieści. Przy dx=2 W i M o 4 kolumny szersze (bez tego trzy
  pionowe zlewały się w blok). Symbol metra Praga: jeden świecący prostokąt 13×24 z ciemnym M i trójkątem. Podgląd siatki: t/dbth.js + t/dbimg.py.
- **Śledzony pojazd bez dodatkowego pierścienia** (`.rvRing` z animacją pojawienia migał przy każdej zmianie skali – innerHTML rysowany od nowa);
  położenie z rozkładu = przerywana krawędź samego kółka.
- **Hub 2** (`HUB2=true`, `hub2`, `h2Cfg` → `u.h2={order,off}`, `h2Edit`): karty o wysokości treści w kolumnach CSS (`column-width:350px`), nagłówek
  z powitaniem, pogodą i zegarem; personalizacja ołówkiem – sekcje (pokaż/ukryj, kolejność) i przystanki (dodaj/usuń/kolejność) w jednym panelu.
  Puste sekcje (bez przystanków, bez ulubionych) UKRYTE – bez podpowiedzi „dodaj…”. Treść kart z hubPhoneFill (`.hphStops`, `.hphFav`, `.hphNear`).
  Powrót do siatki kafelków: `HUB2=false`. Test: t/h2t.js (1440/1920/390, panel edycji: dodanie przystanku, wyłączenie sekcji).
- **uiAsk** (okno potwierdzenia): bez X (Esc/tło/Anuluj zamykają), mały odstęp tytuł–treść, przyciski do prawej. Test: t/uia.js.
- **Przybliżanie map (12.2026) – bez widocznego doczytywania** (drawTiles, wspólne dla Mapy i Połączeń): brak kafelka = grubszy (do 4 poziomów)
  i NA NIM drobniejsze już wczytane (z+1, z+2 – przy oddalaniu poprzedni poziom); nowy kafelek wchodzi przenikaniem 180 ms (`t.lt`, rAF);
  zapas na oddalanie: kafelki z−3 dla obszaru 4× większego; w ruchu kafelki zamawiane, gdy poziom stoi ≥120 ms (`TILES.zs`); pamięć LRU 1600.
  Połączenia: kółko płynnie (jak Mapa), w ruchu `jpDraw(true)` co klatkę (bez skalowania obrazu). NetworkMaker: `zoomSnap:0`, `zoomDelta:.5`.
  Dane mapy pobierane w tle po starcie (`mapPrefetch`, nie przy saveData/2g); `loadMapData` – jedno wczytywanie naraz.
  Test: t/mz.js (fałszywe kafelki z opóźnieniem – udział pustego płótna w trakcie i po przybliżaniu/oddalaniu = 0), t/mfps.js, t/jpz.js, t/nmz.js.
- **dBoard – grubość jak numer linii, napis na środku w pionie**: przy kreskach 3-diodowych (dx=2) poziome kreski 2-wierszowe (`dy=1`, a przy
  h ≥ 18 `dy=0` – przeskalowany szkielet ma już kreski 2-wierszowe; bez tego wychodziły 3-wierszowe) – tak jak NUM (dx 2, dy 1). Napis
  jednowierszowy wyśrodkowany w pionie razem ze znakami nad literami i ogonkami (`cap = needTop + round((H-needTop-h-dn)/2)`), nie na stałej
  linii bazowej 22. Test: t/dbth2.js (wiersze ASCII – grubość kresek poziomych i pionowych, wiersze puste nad i pod napisem).
- **dBoard – znaki diakrytyczne**: przycisk klawiatury przy polu górnego i dolnego wiersza (`[data-kb]`, wciśnięty = ciemny) pokazuje zestaw
  pod polami (`DBD.kb`); każdy znak raz, alfabetycznie w grupach liter podstawowych (`DBD_KBG` z `DBD_KB` – lista sprawdzona renderowaniem
  tablicy: t/dbkb.js; Ł do L, İ do I). Znak wstawiany w miejsce kursora ostatniego pola (`DBD.kbIn`), `pointerdown` bez utraty fokusu,
  wielkość liter wg ustawienia tablicy. Test: t/dbkb2.js. (Testy dBoard w Playwright: bez `bootEnd` pola są „niewidoczne” – fill/click czekają.)
- **mKomputer – klawiatury ekranu startowego** (`.mkEnter .mkKeys2`): wszystkie klawisze kwadratowe o boku `--ku` z szerokości `.mkEnter`
  (`container-type:inline-size`, cqw) i wysokości okna – numeryczna min(⅓ szer., 11,5vh, 112 px), literowa min(1/10 szer., 8vh, 64 px), odstęp
  `--kg` 5–8 px; funkcyjne (ABC/123, kosz, ⌫ jako SVG) tej samej wielkości, w osobnym wyśrodkowanym rzędzie; pole wpisu szerokości klawiatury;
  w trybie liter kolumna klawiatury szersza (`.mkSLine.abc` 62 %, do 740 px). Test: t/mkkp2.js (konto kierowcy; wymiary i zrzuty 412–1920).
- **Masowe tworzenie kont** (`admBulkDlg` → `admBulkDone` → `admBulkPDF`): wiersz = osoba („Imię [drugie] Nazwisko”, „Nazwisko, Imię” albo
  przełącznik Kolejność), nazwa = `admFold(nazwisko)+pierwsza litera imienia` (ł→l, bez znaków diakrytycznych, małe litery), przy powtórzeniu
  albo istniejącym koncie dwie pierwsze litery imienia, a gdy i te się pokrywają – numer 01, 02 … 99, 100 (`admNum`; test: t/bulkn.js); poprawki ręczne w tabeli, powtórzenia/zajęte podświetlone i blokują utworzenie. Każde konto: POST
  admin/konta, potem /haslo (hasło tymczasowe = kod jednorazowy); 409 (login zajęty u innego administratora) – PUT nowej nazwy z kolejnym
  numerem i ponowienie. Worker: po zalogowaniu hasłem tymczasowym `a.pw` usuwane (kod traci ważność), /konto/haslo przyjmuje zmianę przy
  `pwTmp` bez hasła. PDF: arkusze `.ps.accPs` (3×4 kartki do rozcięcia) przez vectorPDF → pdfPreview. Test: t/bulk.js (atrapa accApi).
- **Rozkład linii ↔ rozkład brygad bez migania strony**: renderLine z tym samym `#hc[data-rl=id]` (`swap`) podmienia tylko `#dirs` (klasa `swapIn` –
  krótkie przenikanie), nagłówek i pasek zostają; route bez animacji `pgIn` i bez przewijania na górę (ten sam numer linii). Brygady: przełącznik okresu
  jak w rozkładzie („Obecnie”, `weekPicker`, po zmianie okresu odświeżany także w trybie swap) i obok typ dnia (`bgTypes`: dni robocze / soboty /
  niedziele i święta – pierwszy taki dzień okresu od dziś). Wczytywanie brygad: komunikat u góry sekcji (`min-height:0`) – strona się nie przewija.
  Test: t/bgsw.js (ten sam `#hc` po przełączeniu, wybór typów dnia, brak przewijania przy wczytywaniu).
- **dBoard – M i W w dolnym wierszu (krój S, 7 px)**: w 6 kolumnach środek M pogrubionego wychodził „#.##.#” – M/W w S_RAW mają 7 kolumn
  (`##...## ###.### ##.#.##`). Test: t/dbth3.js (dwa wiersze, „przez CHEŁM”).
- **Menu „⋮”**: zmiana w miejscu (motyw, język) nie zamyka menu; panel z menu (#setPanel, #accMenu) na szerokim ekranie obok menu, przyklejony
  do jego lewej krawędzi (`right:calc(100% + 6px)`, ≥700 px); opcja otwierająca okno (alertDlg, #accDlg, #persDlg, #depDlg) zamyka menu
  (sprawdzane 80 ms po kliknięciu, nasłuch w fazie capture – przyciski menu zatrzymują propagację). Cień zostaje – listy rozwijane strony
  (sselList, lnAc, gsList, setPanel) też go mają. Test: t/menu2.js.
- **Hub – style**: Hub 2 tylko dla stylu „Kafelki” (`style 'a'`), Kolumna i Tablica dworcowa jak dawniej (wcześniej HUB2 przesłaniał wszystkie –
  „zmiana stylu nie działa”). W edycji przycisk „Dodaj widżet” (`h2AddPop`: ukryte sekcje + tablica odjazdów). Kalendarz w Hub 2: `data-sz="l"`
  i `--hk:1` (bez `--hk` siatka `calc(32px*var(--hk))` była nieprawidłowa – dni w jednej kolumnie). Test: t/h2s.js.
- **Adres sekcji**: navMark dopisuje wpis także, gdy sekcja się nie zmieniła względem NAV_LAST, a adres nie jest adresem sekcji (NAV_LAST po
  wejściu z treści/wstecz też aktualizowany). Test: t/navh8.js, t/navh7.js.
- **Wybór typu dnia brygad dokładany przy każdym wejściu**: lista strony (ssel) dokłada obok `<select>` własny przycisk – usuwanie samego
  `#bgDate` zostawiało przycisk. Wybór w opakowaniu `.bgDayW`, usuwanym w całości (i przed dodaniem nowego). Test: t/bgsw2.js (4× wejście/wyjście).
- **Start bez szarych pasków**: zarys strony `#bootSk` pokazuje tylko pasek górny (i dolny na telefonie) – pasków treści (`.bsC`) nie ma. Test: t/bsk.js.
- **Okno masowego tworzenia kont**: tło nic nie robi (`D.onclick=null`), krzyżyk/Esc/„Gotowe” → `ADM.dlg.guard` (dwa potwierdzenia `admAsk2`,
  gdy coś wpisano / kody niepobrane); Esc przy otwartym uiAsk nie zamyka okna. Na telefonie okno zakrywa też dolny pasek (`top/bottom:0`,
  z-index 9000) – inaczej dotknięcie paska zamykało sekcję razem z oknem. Przewija się tylko tabela (`.admBulkBox` flex, `max-height:100dvh-40px`).
- **Panel kont – zaznaczanie** (`ADM.sel`, „Zaznacz konta”): pole wyboru w komórce numeru, pasek `.admSelBar` – „Usuń konta” (dwa potwierdzenia,
  konta administratorów i własne pomijane) i „Kody jednorazowe (PDF)” (`admCodesGo`: konta ze stałym hasłem lub kodem dostępu → `admPermAsk`
  z listą do podejrzenia, „Pomiń te konta”/„Kontynuuj”; potem /haslo i `admBulkDone(R,'Kody jednorazowe')`). Szerokości kolumn: status bez
  stałej szerokości dostawał 0 px (suma stałych > tabela) – `.cAcc 15%`, `.cName 20%`, `.cRole 11%`. Test: t/admsel.js, t/bulk2.js.
- **Ostatnia aktywność** (kolumna panelu kont): worker zapisuje `la:<id>` przy logowaniu i w `who()` najwyżej raz na godzinę na sesję (w rekordzie
  sesji `se.la`, TTL sesji liczone od utworzenia – bez przedłużania); GET admin/konta dokłada `a.la`. Strona: `admLa` (dziś/wczoraj z godziną).
- **dBoard – małe napisy z kreskami 2-diodowymi** (dwa równe wiersze, `dispFont(h≤10,1)`): M/W ze szkieletu wychodziły z pełnym wierszem w środku –
  rysowane wprost (9 kolumn, V do połowy). Grubość: przy dx=2 zawsze `dy=1` (poziome 3-diodowe przy dużych), numer linii `build(N_SK,null,19,2,2)`
  – ta sama grubość. Test: t/dbth4.js, t/dbth5.js, t/dbth2.js.
- **Wybór roli pod nagłówkiem** (`.admRole` w kolumnie); w okienku masowym „Kolejność” w wierszu nagłówka (`.admBkTop .admRole` w wierszu).
- **Odświeżenie na dBoard/Hubie przenosiło do Rozkładów**: cfgLoad (konfiguracja komponentów) przychodzi PRZED kontem – compApply liczył rolę
  „gość” i dla sekcji wyłączonej gościom klikał Rozkłady. Teraz w trakcie logowania (token, brak ACC.user) bez przekierowania; po zalogowaniu
  compApply ponownie, już z rolą konta. Test: t/navdbd6.js (ślad wywołań closeTool / kliknięcia Rozkładów), t/navdbd7.js.
- **Personalizacja paska pokazywała sekcje wyłączone przez administratora** („Dostępne komponenty”, klasa `co-…` ukrywa przycisk) – Hub był
  na liście, ale nigdy na pasku. persRender pomija sekcje z `compOff`.
- **Zapowiedzi w Bratysławie – skróty w całości** (`GD_SAY_SK`, `gdSaySk` dla segmentów `sk`): lista ze wszystkich nazw przystanków data/ix/bts.json
  (MiÚ, Stn., nám., OC, ZŠ, BSK, SNP, P. Biskupice, Dev., V. hrdlo, T. P. Kolakoviča, II, „29. augusta”…). Nowe nazwy ze skrótami – sprawdzić
  skryptem z t/sksay.js (lista nazw z kropką albo ≥2 wielkimi literami) i dopisać.
- **Brygady – kurs na mapie i lista bez czekania** (`bgOpenTrip`, `d.noVeh`): kliknięcie kursu w rozkładzie brygad otwiera widok kursu (kurs rozkładowy
  linii najbliższy godzinie odjazdu, ±1,6 min, inaczej wiersz `.bgMissT`); poza czasem kursu albo w inny dzień `noVeh` – bez szukania pojazdu (runTick
  bez GPS/gdVehicles, drawVeh nic nie rysuje), bez wyróżnionego następnego przystanku, widok na całą trasę, w nagłówku brygada (i dzień). Lista brygad
  rysowana od razu – pozycje na żywo (`bgVehicles`, długie limity czasu) dopisywane później; plan brygad pobierany w tle po otwarciu linii. Test: t/bgtrip.js.
- **Hub 2 – układ na komputerze (12.2026)**: nagłówek (powitanie, data, pogoda, zegar), siatka `.h2Grid` – kolumna główna `.h2Main`
  (najbliżej, przystanki, zmiany w ruchu, ulubione) i boczna `.h2Side` 300–360 px (przypomnienia, notatki, kalendarz), kolejność z `u.h2.order`
  w obrębie kolumny. Każda sekcja = jeden panel z nagłówkiem `.h2H` w środku (dawne „etykiety” na tle i kolumny CSS dawały różne odcienie i dziury);
  tablice przystanków w siatce `auto-fit minmax(290px,1fr)` rozdzielone liniami, 4 odjazdy (`HUB.nDep`) od 1000 px. Na tle: panele 91 % `--bg` +
  rozmycie; reguła `#tdHub.hubHasBg .hubW{background:var(--hubGlass)!important}` dotyczy też sekcji Huba 2 – nadpisana selektorem `.h2 .h2S.hubW`.
  Edycja: jeden panel (Sekcje | Twoje przystanki), stopka z „Dodaj widżet” i „Gotowe”. Test: t/hubnow.js (szer. wys. motyw tło [e]), t/hubint.js.
- **Trzy kropki zawsze ostatnie**: `#topMoreW{order:99}` w `.themebar`; topFull w mKomputerze wstawiany przed `#topMoreW` (wcześniej przed
  `.langWrap`, która jest już w menu – przycisk lądował za kropkami). Test: t/dots.js (żaden przycisk paska na prawo od kropek, wszystkie sekcje).
- **Menu ⋮ – jedno miejsce na ikonę** (20×20, `.plus>:first-child`): flaga języka (22 px) i litera motywu „A” przesuwały napis.
- **Konta – zaznaczanie zawsze**: pierwsza wąska kolumna z polami wyboru (`.admCkC`, w nagłówku „zaznacz wszystkie” `#admSelAll`), „Usuń konta”
  i „Kody jednorazowe (PDF)” stale w nagłówku (nieaktywne bez zaznaczenia), „Dodaj konto” = okno masowego tworzenia (z „Wczytaj konta”), bez
  „Nowe konto”/paska zaznaczania. Reguły telefonu `nth-child` przesunięte o 1 i zawężone do `#tdAdm` (tabela okna `.admBulkL` też ma klasę admT).
  Tabela w oknie dodawania widoczna od początku, stała wysokość (`.admBulk .admBulkW`). Test: t/accnew.js.
- **Mapa – przystanki ukryte w kadrze**: (1) przystanki obsługiwane tylko przez warianty (Chełm Witosa) nie trafiały do `stopG` – buildStopSyms
  brał tylko `M.d`; teraz też `M.vr[].s` i `M.ve`; (2) zespół peronów o tej samej nazwie (do 6 j. od siebie) wybierany do kadru po środku zespołu –
  perony w kadrze znikały, gdy środek był poza nim (zwłaszcza po przybliżeniu). Teraz po zasięgu peronów `G.bb`. Test: t/mst3.js (6 miejsc ×
  7 przybliżeń: każdy przystanek/peron w kadrze ma symbol), t/mst4.js (kółko myszy).
- **Koraliki**: odgałęzienie bez połączenia z linią kończy się w środku kropki (nie `pad` dalej); wersja szeroka usunięta (`WIDE=false`), zamiast
  wyboru wersji przełącznik „Pokazuj nazwy ulic” (`ztm.korVer` c/n); nazwa pliku w oknie podglądu ukryta (`.pdfPvN`); w Zarządzaniu koraliki zawsze
  dla każdego przystanku (`korMake(J,fmt,true)`). Test: t/k6.js (linia 6, Chełm Witosa), t/kexp.js.
- **propApplyAll przed indeksem** (cfgLoad wcześniej niż IDX) wołał route → renderLine z IDX=null – teraz tylko przy wczytanym indeksie.
- **Przezroczyste okna (powracało)**: `.depBox` i pola/przyciski okien biorą kolory ze zmiennych `--d-*`, a te były zdefiniowane tylko w
  `.depModal` (tablica Odjazdów) – okno dodane do `<body>` bez nadpisania (np. Tło w Hubie) miało tło `transparent`. Teraz `:root` ma
  domyślne `--d-*` z kolorów strony. Test: t/varscan.js (reguły `background:var(--x)` z niezdefiniowaną zmienną w `:root` – dozwolone tylko
  zmienne ustawiane przez swój pojemnik: --lc, --bH, --sB, --bR, --sR, --sM, --g, --hubGlass), t/dlgbg.js.
- **dBoard – powiększanie liter (12.2026)**: szkielety 13-wierszowe powiększane `growRows` – powielane tylko wiersze bez poziomej kreski
  (`###`), równo i symetrycznie; wcześniej najbliższy sąsiad podwajał losowo poziome kreski (środek E/A grubszy niż góra, wcięcie w B).
  N, Z, K od 11 wierszy rysowane wprost linią (`diagSk`), noga R i ogonek Q dorysowane (`legFix`, Q z owalu O). Test: t/dbglyph.js
  (zrzut glifów krojów `D…` – `dpbInit().dispFont` udostępnione), t/dbascii.py, t/dbsheet.py; wysokość wszystkich wielkich liter = cap (t/dbchk.py).
  t/sym.js zgłasza 4 przypadki w stałych krojach (L Z, M S/H, B z) – parzystość wysokości/szerokości, nie do usunięcia bez zmiany wymiarów.
- **Okna nakładane w kolejności otwierania**: stałe z-index (okno kont `.admDlg` 9000, podgląd PDF `.depDlg` 70) chowały nowe okno pod
  oknem, z którego je otwarto. MutationObserver na `<body>`: dodane `.depDlg/.alertDlg/.progDlg/.updDlg` dostaje z-index ponad najwyższe
  otwarte okno. Postęp tworzenia kont, kodów i usuwania – `progDlg` (kółko i pasek). Test: t/bulk.js (z-index pdfPv > admDlg), t/bulk_s.js.
- **Dodawanie kont – dwa sposoby wpisywania** (`st.mode` 'txt'/'tab', `ztm.admBulkMode`): lista w polu tekstowym albo tabela (Imię, Nazwisko;
  Tab: imię → nazwisko → imię następnego wiersza, nazwa konta `tabIndex=-1`, Enter – następny wiersz; zawsze jeden pusty wiersz na końcu;
  przełączenie przenosi wpisane osoby). Tabela przebudowywana przy każdym wpisaniu – fokus i zaznaczenie przywracane po `data-r`/`data-f`.
  Błędy: `accApi` dokłada `e.ec` (pole `error` odpowiedzi workera), `admErrWhy` → ikona informacji `.admWhy` z `title` (okienko podpowiedzi);
  błąd po utworzeniu konta (nadawanie kodu) – „Nie udało się nadać kodu.”, nie „utworzyć konta”. Test: t/bulktab.js, t/bulk.js.
  W trybie tabeli bez nagłówka „Imiona i nazwiska”; w trybie listy tabela przewija się na dół, gdy przybywa osób (t/bulkscr.js).
- **Tworzenie kont – „błąd połączenia” po kilku kontach (przyczyna)**: KV przyjmuje najwyżej jeden zapis tego samego klucza na sekundę.
  Każde konto zapisywało licznik numerów `cnt:emp` (POST) i zaraz potem drugi raz `u:<id>` (/haslo) – przy szybkim tworzeniu `put` rzucał
  wyjątek 429, worker kończył się bez odpowiedzi z nagłówkami CORS i przeglądarka widziała tylko błąd sieci. Teraz: wyjątki w `konta()`
  → JSON `{error:'server', detail}` z CORS (strona pokazuje szczegół w ikonie ⓘ), licznik z ponowieniem (`empReserve`), a strona tworzy
  konta paczkami po 10 (`POST admin/konta/zbiorczo` – jeden zapis licznika na paczkę, loginy i hasła nadaje serwer, każdy klucz zapisany raz).
  Starszy worker (404 / odpowiedź nie-tablica) – dawne tworzenie po jednym. `admCreateRows` wspólne dla tworzenia, kodów jednorazowych
  i „Spróbuj ponownie” (tylko nieudane; po błędzie połączenia najpierw lista kont – konto, które jednak powstało, dostaje tylko kod, bez
  duplikatu). Test workera: /tmp/wt/run.mjs (atrapa KV z limitem 1 zapisu/s na klucz – stary worker: wyjątek, nowy: 20 kont w 1,3 s),
  strony: t/bulkfast.js, t/bulkfast2.js (utracona odpowiedź), t/codes2.js. Okienko postępu `progDlg` jak w NetworkMakerze (kółko obok tytułu,
  pasek, „k / n” i procent pod paskiem).
- **Okienka postępu (ZI `progDlg`, NetworkMaker `nmBusy`/`mapBusy`)**: kółko w OSOBNEJ kolumnie z lewej, na środku wysokości całej treści
  (tytuł, pasek, „k / n” i procent obok) – wymaganie użytkownika dla każdego obecnego i przyszłego okienka postępu. Test: t/nmbusy.js, t/bulk_s.js.
- **Pasek komunikatów w rozkładzie linii** (`.lhead .lineWarn`) wygląda jak pasek nad listą linii (`.alertBar`): szare tło
  `color-mix(fg 5%)`, kreska 4 px `--alert`/`--info`, ikona 20 px, tekst .97rem/500, `line-height` 1,4 (reguła `.lineWarn b{line-height:1.7}`
  podnosiła wysokość). Test: t/lwbar.js (atrapa `ztmAlerts`, obie wysokości przy tekście w jednym wierszu ≈ 40 px).
- **Podgląd PDF (`pvDlg`) – wszystkie podglądy**: okno prawie na cały ekran (`calc(100vw-48px)` × `calc(100dvh-48px)`, nad paskiem górnym,
  z-index 9100), bez przycisku Drukuj (kod obsługi zostaje, `prB` może nie istnieć); kółko – zwykłe przewijanie, Ctrl/⌘ + kółko (i uszczypnięcie
  gładzika) – powiększanie wokół kursora, lewy przycisk + przeciąganie – przesuwanie zawsze (nie tylko po powiększeniu). Test: t/pvnav.js.
- **Pasek komunikatów w rozkładzie linii – same nagłówki**: `.lhead .lineWarn` wypełnia miejsce między nazwami krańców (`.fromto2:has(+.lineWarn)
  {flex:0 1 auto}`) a przyciskami; każdy komunikat jednym wierszem (wielokropek), bez treści (`.lwTx`); lwFit nie zwija w `.lhead`; kliknięcie
  nagłówka → `alertShow` (okienko z pełną treścią). Test: t/lwbar2.js (1500 i 820 px, kliknięcie otwiera okienko).
- **Lista rozwijana (`sselOpen`) pod oknem**: stały z-index 400 listy był niższy niż okno podglądu PDF (9100) – lista otwierała się pod nim.
  z-index listy = najwyższy z-index przodków przycisku + 1. Test: t/kexp.js (wybór wariantu w podglądzie).
- **Przełącznik ortofotomapy w ustawieniach zamykał panel**: `ob.click()` na ukrytym `#mapOrto` szedł przez nasłuch kliknięć dokumentu
  (kliknięcie poza panelem → zamknięcie). Wołać `ob.onclick()`, nie syntetyczne `click()`. Podpis źródła podkładu (`#ortoAttr`, `MAP.attrK` w drawBase):
  ortofotomapa – GUGiK w Polsce, Esri poza nią; CARTO ukryte przy ortofotomapie. Test: t/om.js, t/om4.js (telefon).
- **Panel obok menu ⋮ nachodził na menu**: liczony od `.setWrap/.accWrap` (pozycjonowanych przycisków w menu), nie od menu – w menu
  wrappery `position:static`, panel `right:calc(100% + 6px);top:-1px`. Menu, listy i panele rozwijane bez cieni (wymaganie 12.2026 –
  zastępuje dawną uwagę „cień zostaje”). Otwarta pozycja menu (`aria-expanded`) jak pod kursorem – wcześniej biała ikona na przezroczystym tle.
- **Widok „Pojazdy” na mapie**: ikona = `ICONS.bus` (wstawiana skryptem po definicji ICONS, stroke 4,2 przy 22 px). Test: t/mvb.js.
- **Logowanie – „Użyj kodu dostępu”** jako `accBtn` z ramką (`html.flat #accMode` – ramka selektorem z id). Test: t/acm.js.
- **Mapa – „Scalaj kierunki” (próbnie, `ztm.mapMgDir`, przełącznik `#mapMgSw`)**: przy „Oba kierunki” (`vs.both`) layoutHL rysuje wynik
  `mergeDirs` – nitki obu kierunków ≤ `MG_D` (60 m), równoległe (|cos| > .8), ≥ 60 m razem: jedna linia środkiem (rzut na odcinki DRUGIEJ nitki,
  nie najbliższa próbka – inaczej zygzaki; własna nitka nie jest parowana sama ze sobą – pętle). 100 m łączyło już sąsiednie ulice (Plac Kaszubski).
  Przystanki rzutowane na wynik (`MAP.mg` w renderLabels). Tylko jedna zaznaczona linia (przy wiązce parLayout – bez scalania).
  `#mapHL` jest przepisywany przy każdej zmianie widoku – zmiany wprowadzać w layoutHL, nie w DOM. Test: t/mg.js (194 Gdynia, 127 Gdańsk).
- **Mapa – skupisko pojazdów** (`vehHits` → `vehPick`): kliknięcie zbiera pojazdy w promieniu 30 px i łańcuchowo te, których symbol nachodzi na
  już wybrane (do 12); przy kilku – okienko `#vehPick` (znak linii, kierunek, numer pojazdu), wybór → `vehOpen`; zamykane kliknięciem obok i Esc.
  Jeden pojazd – od razu widok kursu. Test: t/vp.js (atrapa VEH.list, komputer i telefon).
- **Usuwanie martwego kodu (przegląd 12.2026)**: narzędzia t/dc/dead.js (funkcje/stałe najwyższego poziomu bez użyć – iteracyjnie) i t/dc/csspr.py
  (reguły CSS, których klasy/id nie występują poza CSS; przedrostki budowane dynamicznie – `co-`, `bg-`, `hubW-`, `hubS-`… – wyłączone).
  PUŁAPKA: użycie przez rozwinięcie `...nazwa(` (korInfo, variantItems; tramExtra w NM) – lookbehind „nie po kropce” brał je za odwołanie
  do pola i funkcje zostały usunięte (koraliki przestały się rysować). Teraz liczenie z `...` (t/dc/dead.js). Po usunięciu zawsze kexp.js,
  mapboth.js i testy NM; t/dc/restore.js przywraca funkcję z kopii. Nie przycinać CSS NetworkMakera (klasy Leafleta tworzy biblioteka).
- **Odczyt `document.cookie` w store.get** (zapas dla kluczy bez localStorage) – przy rysowaniu pojazdów setki razy na klatkę (79 ms/4 s
  w profilu). `ck` trzyma kopię ciasteczek 1 s (czyszczona przy zapisie). drawVehs czyta `#mlTog.offsetWidth` najwyżej raz na sekundę.
  Profil mapy: t/mperf2.js / t/mperf3.js (M=lines|veh, z rodzicem wywołań wymuszających układ).
- **Jeden wygląd wczytywania**: pierścień `var(--line)` z łukiem `var(--fg)`, obrót 2,4 s – duży `.loading`, mały w treści `.ldSm`
  (mapa przystanku, strona przystanku, listy w Zarządzaniu, Połączenia: `#jpMsg.ldSm` w trakcie szukania), okienka `progDlg`/`updDlg`
  (pasek postępu `var(--fg)`, nie czerwony akcent), mapa `mtSpin`. Aktualności w trakcie wczytywania – `.loading`, nie ikona gazety.
  Nowe miejsca wczytywania tylko tymi klasami. Test: t/ldx.js.
- **Strona przystanku**: nieznana nazwa (`#s…`) → „Nie znaleziono przystanku” (`.loading.err`), wcześniej pusty nagłówek i samotne „Linie”;
  nagłówki zwijane `.spTog` i wiersze `.spLines li` bez wcięcia 6 px (w linii z resztą strony), `.spH` .98rem/600 jak nagłówki podsekcji.
  Test: t/spx.js, t/sp2.js. Skan tekstu (krój, ucięcia, wyśrodkowanie w przyciskach): t/txscan.js, t/txscan2.js.
- **Przejścia między sekcjami – czas** (t/navt.js mierzy `startViewTransition`: callback i całość): grupa `::view-transition-group(root)` ma
  domyślnie 0,25 s – trzeba ją skracać razem z old/new (teraz wszystkie .1s). Zamrożony obraz najwyżej 320 ms (wcześniej 550), sprawdzanie co 8 ms
  bez dopisanych 30 ms. Ciężka praca „w tle” przy otwieraniu sekcji (jpNet w openJP) odkładana o 450 ms – w trakcie przejścia blokowała obraz.
  Przed/po: Odjazdy/Rozkłady ~300 → ~140 ms, Mapa ~380 → ~200 ms, Połączenia ~420 → ~220 ms, pierwsze otwarcie mapy ~1000 → ~590 ms.
- **Przyciski z napisem (12.2026)**: główny ciemny (`.accBtn.pri`), pozostałe jasne z ramką `var(--fg)` (nieaktywne – `var(--line)`); `html.flat`
  zerował ramki `.accBtn` (`html.flat .accBtn{border-color:transparent!important}` i `html.flat button:not(…)×6`) – reguła ramki musi mieć wyższą
  specyficzność (`html.flat button.accBtn:not(…)×6`). Same ikony (icoBtn, dbdIco, dbdPl) bez ramki. Usuwanie NIE na czerwono (`.warn` = zwykły
  kolor), czerwone tylko potwierdzenie `.arm`. Skan przycisków bez ramki/tła i z czerwonym tekstem: t/btnscan.js (także panel kont i okno dodawania).
  Mój wcześniejszy skan tekstu pominął panel administratora i ramki przycisków – przy przeglądzie wyglądu zawsze także widoki za logowaniem.
- **Okienka postępu – tytuł jako zdanie** („Trwa usuwanie wybranych kont, proszę czekać…”, „Trwa tworzenie kont…”, „Trwa nadawanie kodów
  jednorazowych…”, „Trwa przygotowywanie plików…”), szerokość `progBox` 420 px. Okienko aktualizacji strony (`updDlg`) = to samo okienko
  (`progBox` + `progTx`: „Trwa wczytywanie najnowszej wersji strony”), test: t/upd.js (version.json z wyższym numerem, wstrzymane przeładowanie).
- **Dostępne komponenty**: tytuł 1,35rem (`#admMk h3` miało 1,1rem – nadpisane `#admMk .admHRow>h3`), grupy (`.compG`) wielkimi literami, szare,
  jak nagłówki grup listy linii; „Dostęp dla wybranych kont” z ramką, w linii z tabelą. Test: t/comp.js.
- **Menu i listy rozwijane – cień przywrócony** (na życzenie, po próbie bez cieni): jeden delikatny `0 4px 16px rgba(0,0,0,.12)` dla wszystkich.
- **Przejście do mapy bez View Transition** (`want==='map'||NAV_CUR==='map'` w railVT) – zrzut i ponowne rysowanie dużej mapy w przejściu dawało
  przycięcie; przenikanie pozostałych sekcji 0,07 s. Powrót do mapy: renderLabels tylko przy zmianie widoku (`MAP.lblVB`). Koszt ponownego
  pokazania mapy (~70 ms) to w większości „Commit” warstw (t/navtr.js – śledzenie), nie JS; `content-visibility` przy ukrytej mapie nic nie dało (cofnięte).
  Pomiar: t/navl.js (otwarcie, pierwsze klatki, długie zadania).
- **Daty przy kursach po północy (tablica Odjazdów)**: warunek `d.t>=1440&&d.t-nowM>=60` pomijał kursy po północy w ciągu godziny (00:19, 00:37
  bez daty, 01:19 z datą). Teraz każdy kurs po północy, a pokazywanie dat wyłączone na życzenie (`BRD_DAY=false`, kod zostaje).
- **Cofanie nie zmienia miasta**: renderStopPage przełączał miasto dla przystanku innego miasta – przy cofaniu (`NAV_BACK`, popstate ≤ 2 s)
  pokazuje przystanek z liniami jego obszaru bez zmiany miasta; przy wczytaniu strony z historii (`navigation.type==='back_forward'`) `?miasto=`
  z adresu pomijane. Test: t/backc.js.
- **Wyszukiwarka w Odjazdach**: tylko przystanki (`gsItems` filtruje `gsItemsAll`), wybór → `depStopBoard` (wydzielone z depNearest – perony
  na dwie tablice wg kierunku), lokalizacja wyłączana; podpowiedź „Wyszukaj przystanek”. Test: t/depgs.js.
- **Widoki mapy w pasku jak przyciski Odjazdów**: `gsCenter` ustawia `.mapViews` rozmiar #topMore i `margin-right = 2px − odstęp paska`
  (były w innym pojemniku niż przyciski Odjazdów – 18 px od kropek, 34 zamiast 44 px na telefonie). Test: t/topb.js.
- **Dwa przystanki w tym samym miejscu** (Nowy Sącz: słupek pod dwiema nazwami w plikach dwóch przewoźników): dwa symbole nałożone z przesunięciem
  1–2 px wyglądały jak autobus wychodzący z kwadratu – symSync rysuje jeden symbol (≤ 5 px, ten sam wygląd). Test: t/nssym.js.
- **Panel ustawień w oknie podglądu PDF** bez cienia i ramki (`.pdfPvSide>*`) – wspólna reguła cienia menu obejmowała `.expPanel`.
- **NetworkMaker – klatkowanie przybliżania**: po przejściu na ułamkowe powiększenia (zoomSnap 0, wheelDebounceTime 10) każdy obrót kółka dawał
  osobne powiększenie, przeliczenie wszystkich warstw Leafleta i redraw (układ linii równoległych). Teraz wheelDebounceTime 60, redraw 220 ms po
  zoomend, odległości wariantów od trasy głównej pamiętane (`NM_DD`, niezależne od powiększenia), układ dla powiększenia co 0,5 (`nmLZ`).
  Test: t/nmprof2.js, t/nmz2.js (jedno przycięcie na koniec gestu zamiast ciągłego klatkowania).
- **NetworkMaker – zdublowane napisy krańców** (Plac Solidarności, Dworzec Główny po wczytaniu zapisu): termMarkers grupował krańce po zespole
  z UOF, którego czasem jeszcze nie ma – teraz krańce o tej samej nazwie (bez numeru słupka) do 250 m to jeden napis. Test: t/nmterm.js.
  Menu Plik bez „…”, „Zapisz lokalnie”, „Usuń miasto” bez czerwieni.
- **Skaluj wydruki** (`ztm.prScale`, przełącznik `#prScaleSw` w ustawieniach rozkładów i `#btScale` w eksporcie zbiorczym, zsynchronizowane):
  buildSheet z klasą `fx` – stały rozmiar czcionki 10 px, symbol linii `--bsk:1`, tabela przystanków 80 mm; zmniejszanie tylko, gdy treść się nie mieści
  (112 w kier. 2: 9,8 px). Test: t/prsc.js, t/prsc2.js (wszystkie linie Gdańska).
- **Widok przystanku (12.2026, `.spV2`)**: kolumna główna – odjazdy dnia; boczna – „Najbliższe odjazdy” (jasna tablica w stylu strony, nie czarna
  minitablica) i „Linie na przystanku”; bez zwijanych nagłówków (`.spTog` usunięte). Reguła `.spFilt label{flex-direction:column}` obejmowała też
  etykiety listy kierunków (pole wyboru NAD tekstem) – `.spFilt .mselList label{flex-direction:row}`. Test: t/spv2.js (1500 i 390 px, lista kierunków).
- **Hub 2 – widżety i edycja (12.2026)**: nowe sekcje Pogoda (`weather`, domyślnie widoczna, na początku) i Zegar analogowy (`aclock`, ukryty) –
  treść przez `hubWidget(el)` (wszystkie sekcje `.h2S.hubW`), dla zegara `hubTick()`. Edycja bez listy ze strzałkami: przy każdej sekcji uchwyt
  „Przenieś” (`h2Drag`, pointer events, ramka `.h2Ph`, także między kolumnami – `u.h2.col[k]` 'm'/'s', domyślnie `H2_SIDE`) i „Ukryj”; ukryte
  wracają przez „Dodaj widżet”. W edycji puste sekcje i kolumny widoczne (`.h2E`). PUŁAPKA: reguły dopisane po `.h2Ed{grid-template-columns:…}`
  trafiły do bloku @media (szerokość) i nie działały – CSS Huba 2 dopisywać po `.h2Main:not(:has(...)){display:none}`. Test: t/h2drag.js, t/h2wx.js
  (hph3.js podaje pogodę z pustą prognozą dni – to atrapa), t/h2t.js.
- **Linia okrężna 177 (Sopot) – drugi kierunek i skrawek na mapie**: (1) fix_dirs brał pozycję przystanku z pierwszego wystąpienia nazwy, a w pętli
  nazwy się powtarzają (Okrężna, 23 Marca, Przylesie) – kurs skrócony Malczewskiego → Sanatorium „Leśnik” wychodził „wstecz” jako osobny kierunek.
  Teraz kurs będący kawałkiem pętli (ciąg nazw) należy do kierunku 0. (2) `trim` przy pętli (początek = koniec) szukał końca jako ostatniego punktu
  ≤ 30 m od przystanku, a kształt kończy się ~60 m przed nim – zostawały 4 punkty, przystanki rzutowane w jedno miejsce. Przy pętli koniec = najbliższy
  punkt w drugiej połowie. Test: funkcje wycięte z build.py (ast) na danych 177 z data/rp/sop_0.json.
- **Komunikat bez listy linii („Opóźnienia na liniach: 5, 6, 9, 12”) nie trafiał do rozkładu linii**: wzorzec szukania numeru w tekście (`nre`
  w lineWarnLive i alertsFor – DWA miejsca) wymagał spacji zaraz po „liniach”, a dwukropek ją przerywał. Teraz `\s*:?\s+(?:nr\.?\s*)?`.
  Test: t/lwph2.js (telefon, atrapa komunikatu bez `lines`, linie 9/12/2).
- **Budowanie zawieszone 16.12 na 3 h (anulowane po limicie)**: wypisy build.py są buforowane, więc w logu nie widać, gdzie stało. Teraz
  `python3 -u` w update.yml i `faulthandler.dump_traceback_later(6000)` na początku build.py (ślad stosu w logu po 100 min).
- **Komunikat w Odjazdach (`.dAlert`)**: tekst był 0,42 wysokości wiersza (kierunki `.dDest` 0,46, a w zwykłym widoku 0,37), a znaki linii
  1,7 em – wyższe niż pasek z `overflow:hidden`, ucinane z góry i z dołu. Teraz ta sama wielkość co `.dDest`, `line-height:1.5`, znaki `--hn:1.4`.
  Test: t/dal.js (atrapa `ALERT_BY[alertGrp(city)]`, tablica Brama Wyżynna, wiersze 61 i 41 px).
- **Okna u góry ekranu (12.2026)**: `.depDlg:not(.pdfPv)` – `align-items:start`, od paska górnego w dół (zwijanie treści nie przesuwa okna),
  bez cienia, tło strony `--dlgBg` (szare przyciemnienie). Wybór miasta: miejsce liczone w JS (`place` – `menu.style.top`, nadpisuje CSS) –
  teraz najwyżej `--top-h`+20 px; tło przez `box-shadow:0 0 0 100vmax var(--dlgBg)`. Strzałka zwijania komunikatu (`summary::after`) – maska SVG
  z zaokrąglonymi końcami (obrócony kwadrat z ramką wyglądał na ucięty). Test: t/dlgtop.js (położenie okna przed i po zwinięciu, wybór miasta).
- **Widok przystanku – tabela godzin ODRZUCONA przez użytkownika („nieprzejrzysta”) – odjazdy zawsze listą (`.spTable`), „Linie na przystanku” ukryte (`.spLinesW[hidden]`, kod filtrów zostaje).** Dawny opis: (`.spHrs/.spHr/.spM`): lista „Odjazdy z przystanku” powtarzała „Najbliższe odjazdy” obok.
  Teraz „Rozkład na cały dzień”: godzina + minuty, przy minucie znak linii (`.spMl`, tylko gdy w tabeli jest kilka linii), kierunek/peron w `title`;
  minione dziś przygaszone. Znaki linii w filtrze 32 px, na liście linii 40 px (tramwaje okrągłe). Okienko przystanku na mapie: numer peronu i słupek
  wielkości nazwy (`.mpH .spPole{font-size:inherit}`), przycisk „Przejdź do przystanku” bez strzałki. Test: t/spv2.js (C=gda S='Brama Wyżynna'), t/mpop.js.
  Podejrzana przyczyna: kursy z frequencies.txt rozwijane pętlą `while t < b0: … t += hw` – odstęp 0 s (nowy plik któregoś przewoźnika) =
  pętla bez końca (kolejne kopie kursu, rosnąca pamięć). Odstęp ≤ 0 pomijany.
- **PRAWDZIWA przyczyna zawieszania budowania (16.12)**: ślad stosu (faulthandler) – `kolej_tory.snap` → `TileRouter` pobierał kafelki OpenFreeMap
  dla nowych par stacji po zmianie rozkładu 13.12 (odległe pary = ogromna ramka kafelków z14, każdy do 4×60 s), a anulowane budowanie
  nie zapisywało reczne/kolej_tory.json – każde następne zaczynało od zera. Teraz pary > 30 km prosto (bez zapamiętania), łącznie
  najwyżej 12 min na nowe pary (reszta w kolejnych budowaniach), pamięć zapisywana co 10 par. (Odstęp 0 s w frequencies.txt też pominięty.)
- **Druga część zawieszenia (17.12)**: `SegGrid` wpisywał odcinek do WSZYSTKICH komórek prostokąta, który go obejmuje – prosty odcinek pociągu
  między odległymi stacjami (100 km ≈ 10⁶ komórek) zawieszał leaving_runs. Teraz komórki wzdłuż odcinka (próbki co ¼ komórki); wynik
  `nearest` sprawdzony z pełnym przeszukaniem (0 różnic w zasięgu komórki).
- **GZM – 101 linii zniknęło po budowaniu o 1:22 (17.12)**: gzm_gtfs wybierał „najwcześniejszy” plik z dniem powszednim, a po północy zbiór ma
  jeszcze plik z wczoraj – kursy tylko z minionego dnia, odrzucone potem przy wyborze dat. Teraz pliki bez żadnej daty ≥ dziś pomijane.
  Po budowaniu porównać liczby linii w logu (`ZTM GZM: N linii`) z poprzednim (≈ 489).
- **Mapa – przystanki tylko w części mapy (POWRACAŁO, przyczyna 17.12)**: SVG ma `preserveAspectRatio="xMidYMid meet"`, więc gdy kształt
  `MAP.vb` różni się od kształtu mapy, widać obszar szerszy/wyższy niż `MAP.vb` – a renderLabels rysuje przystanki tylko w `MAP.vb`. Kształt
  rozjeżdżał się przy zmianie rozmiaru samej mapy bez zmiany okna (przeciąganie krawędzi listy linii, panele). Teraz applyVB zawsze
  dopasowuje `MAP.vb` do kształtu mapy (rozszerza do widocznego obszaru), a ResizeObserver mapy (`elWH` → `o.on` z mapSvgWH) przy zmianie
  rozmiaru woła applyVB + renderLabels. Test: t/mst6.js (wąski MAP.vb: stara wersja 31 symboli, nowa 42 = cała linia 6), t/mlres.js.
- **Krawędź listy linii (`#mlRes`)**: bez paska przy najechaniu/przeciąganiu i bez podpowiedzi (`title`), dwukrotne kliknięcie – domyślna szerokość.
- **Muszyna Kościuszki / Kościuszki Szkoła – położenia zamienione** (reczne/krynica_muszyna.json, km91/km91b ↔ km92/km92b): wszystkie linie
  (3, 8, 9) jadą Pułaskiego → Kościuszki → Kościuszki Szkoła → Pętla, a „Kościuszki” leżał dalej od centrum niż „Szkoła” – trasa robiła zygzak.
  Szkoła Podstawowa nr 2 ma adres Kościuszki 54 (koniec ulicy, przy pętli). Po zmianie położeń przebudować dane (przebiegi po ulicach).
- **„Skaluj wydruki” w oknie podglądu eksportu** (`#expPanel`, obsługa w hookPrint), nie w ustawieniach rozkładów. Łącznik krańców w nagłówku linii
  (`.fromto2 s`): długość liczona w `ftLink` (od dolnej krawędzi kółka startu do górnej kółka celu – przy nazwach w dwóch wierszach się urywał),
  oś kółek i kropek 5 px (kółka 10/12 px). Arkusz: pominięte przystanki (`tr.brk`) – przerywana linia gradientem w miejscu ciągłej, bez trzech
  kresek. Ikona drukarki: taca `fill:var(--bg)` zakrywa obrys obudowy. Test: t/expsc.js, t/ttl.js.
- **Odnogi wariantów przy kilku zaznaczonych liniach** (127: Wrzeszcz PKP, Grudziądzka): klasa `pale` była nadawana, ale reguła
  `#mapSvg polyline.on{opacity:1}` ją przesłaniała – `#mapSvg polyline.var.pale.on{opacity:.38}`; linia bez wybranego wariantu = trasa podstawowa
  (curVariants). parUnder pomija linie o opacity < .5. Test: t/palev.js (127+227).
- **Rozkład „z następnego tygodnia” w bieżącym okresie (Gdańsk 4 – kursuje tylko 23.12 i 28–31.12, pokazywał się jako kursujący od 21.12)**:
  `tpKey` przy braku jakiegokolwiek klucza tygodnia brał plan z najbliższego tygodnia (zapas dla Bratysławy, gdy cały plik zaczyna się
  później). Linia z `xn<tydzień>` ma ten tydzień w danych – bez zastępowania (`d._xw` w loadRoute). Test: #t4-0-0 – „Obecnie” = „nie kursuje”.
- **Główna trasa z pierwszego tygodnia (Gdańsk 2 – od 23.12 przez Traugutta, w sobotę wszystkie kursy oznaczone „a”)**: `wk` w build_routes
  liczył kursy dni roboczych po równo dla każdego klucza – dwa dni starej trasy (21–22.12, w0) przeważały nad nową. Teraz waga = liczba dni
  roboczych, które klucz reprezentuje (`_wk_days`: dni do `xn`, od `xn` – następny tydzień, bez świąt i dnia `x`). Dane poprawią się przy
  najbliższym budowaniu. Strona: okres skrócony przez `xn` („20.12 – 22.12”) bez kolumn sobót/niedziel spoza okresu (`perTrim`).
- **Tryb testowy mSIP/mKomputera**: przycisk `#gdTTop` (kolba, tylko administrator, w mSIP i mKomputerze) zamiast sekcji „(TEST)”; stare adresy
  #msip-test/#mkomputer-test działają (wartości 'gdt'/'mkt' zostają w kodzie nawigacji, zaznaczają przycisk mSIP/mKomputer).
- **Wyszukiwarka wyłączona** (`GS_OFF` w navMark: NetworkMaker, Takty, Hub, Aktualności, Połączenia, Tablica Kierunkowa, mKomputer); na telefonie
  lupa wyszarzona. Okienko wyszukiwania na telefonie było przezroczyste przez `html.gsOff .gsWrap{opacity:.55}` – `body.gsOpen .gsWrap` z opacity 1.
  W Zarządzaniu wyszukiwarka szuka tylko ustawień (`mkaIdx/mkaItems/mkaGo`, element `k:'set'`).
- **Lupa przy prawych przyciskach paska** (nie na środku) – `gsCenter` wraca przed dawnym wyśrodkowaniem.
- **Arkusz rozkładu (komputer, ≥901 px)**: „Trasa” jako ciemny pasek jak nagłówki dni, bez nagłówków „min/Przystanek” i „godz./min” (usunięte
  z tabel godzin na życzenie), wiersz przystanku 32,5 px = wiersz godzin (padding 5 px, line-height 22,5 px). Test: pomiar `.side tr.r` i `.col tr.h`.
- **Obrót mapy – nazwy prosto w każdej klatce** (`mapRotUpright`): wewnętrzna grupa nazwy ma zawsze klasę `urot` (także przy obrocie 0), symbole
  i znaki linii – podmiana końcowego `rotate()` w transform. Test: kąt `getScreenCTM` nazw 60 ms po `setMapRot` bez renderLabels = 0.
- **Pojazdy na mapie przy przybliżeniu**: drawVehs rysował pojazdy w obszarze 3×3 kadru (zapas = cały kadr) – przy przybliżeniu setki symboli
  przeliczanych w każdej klatce. Zapas 12 % kadru (45 % przy obrocie) + 70 px. Widok „Mapa” usunięty, „Pojazdy” to przełącznik; z pojazdami
  przystanki od `SYM_KL`. Ślad: t/trace.py (Commit, Layout, Paint – przed: +6 ms/klatkę z pojazdami, po: ~0).
- **Telefon – panele mapy**: panel pojazdu ściągnięty na dół → `runExit` (jak strzałka) z zachowaniem kadru; tablica przystanku w panelu – do 40
  odjazdów przycinanych do wysokości (`mpFit`, ResizeObserver); przy tablicy panel „Linie” ukryty (`#mapModal:has(#mapPop)`).
- **Planer – oś kroków** (`jpSteps`): kroki jako lista z rodzajem (A, w, on, ride, off, B), połączenia `u?/d?` (c – kolor linii, g – szara, n –
  brak), pieszy – kreski przez cały krok z ikoną na środku. Przystanki pośrednie w kolumnach kroków (48/22/1fr) – godziny w jednej linii.
- **Karty komunikatów**: wiersz linii (+ przycisk strony przewoźnika z ikoną nowej karty, `title` = „Szczegóły na stronie …”), nagłówek bez
  przedrostka „Linia 11:” (`alTitleNoLines`), treść; bez strzałki.
- **Kolor nocnych w `depStyle`** był stały `#22262b` (jasny motyw) – w ciemnym mSIP i tablice pokazywały ciemnoszary zamiast czarnego. Teraz `var(--night)`.
- **Poprawki CSS zbiorczo w `<style id="fx2612">`** przed `</head>` (dopisywane skryptem t/css.py – zawsze na koniec tego bloku).
- **Linia bez kursów w całym okresie**: zamiast kolumn „Linia nie kursuje w …” jeden komunikat „Linia nie kursuje w dniu X. Najbliższy kurs w dniu Y”
  (`noRunMsg`, Y z `dayKeyOf`+`planOf` dla kolejnych dni; kliknięcie → okres tej daty, z uwzględnieniem `xn`). Kolumna soboty w okresie skróconym
  przez `xn` ZOSTAJE (na życzenie; `perTrim` nieużywane).
- **Menu ⋮ zamykało się samo po kilku sekundach (mSIP)**: `topFit` (wołany co chwilę) zaczynał od `M.hidden=true` – teraz otwarte menu po przeliczeniu
  otwierane ponownie (`wasOpen`). Żółta obwódka fokusu na pozycjach menu usunięta.
- **Kolej i linie regionalne/prywatne poza miastem** (`mapCropSync`/`cropRoute`/`mapCropMarks`, kategorie: `t==='rail'`, cat reg/xb/priv): przy jednym
  mieście (nie Trójmiasto, nie NM) przystanki i przebieg do 2 stacji poza obszarem miasta (`IDX.stops[id][4]`), przebieg ~25 % odcinka dalej (1–4 j.),
  strzałka + nazwa stacji końcowej. Dane pełne w `M._full`, przycięte w `M._cc[miasto]`; linia zaznaczona jawnie (w `MAP.hl` bez `MAP.stopHL`) –
  w całości (applyHL → drawMap przy zmianie). Schemat (podkład mapy) ma własne przycinanie (schematy.mjs, wpis 26.12.2026). Krynica: część przystanków Nowego Sącza
  linii RX1 ma w danych obszar `km` (zostają widoczne) – błąd oznaczenia obszaru w danych. Linie R3/R5/R31/RE31 Trójmiasta mają w danych przystanki
  z całej Polski (Modlin, Opole, Rawa Ruska) – błąd scalania plików kolejowych.
- **NetworkMaker – zaznaczona linia**: przyciski w karcie `.card.sel` (ikony, kierunki, warianty) z tłem karty, nie białe.
- **Pociągi Trójmiasta z przystankami z całej Polski (R3, R5, R22, R31, RE3, RE31 – Lotnisko Modlin, Bielany Wrocławskie, Opole, Рава-Руська)**: plik
  SKM Trójmiasto z zbiorkom.live ma w kursach poza województwem pomorskim błędne przystanki (co drugi „Lotnisko Modlin”, przejazdy setek km w minutę).
  kolej_zb.py `bad_trips`: kurs z przejazdem > 300 km/h między przystankami > 5 km albo – dla SKMT (`REGION_BOX`) – z przystankiem poza Pomorzem
  pomijany (log: „pominięte kursy z błędnymi przystankami”). Reguły „ta sama stacja dwa razy” NIE stosować – PR Łódź Kaliska – Fabryczna – Warszawa
  zawraca i odwiedza stacje dwa razy. Test: bad_trips na plikach /tmp/kz (SKMT 154 z 731, PR 0, KD 0) i pomiar prędkości kursów pozostałych.
  **POPRAWKA 20.12 (zgłoszenie: R3, RE3, RE31 mają mieć pełną trasę, także spoza Pomorza)**: te kursy to PRAWDZIWE pociągi (Elbląg, Iława,
  Słupsk, Ustka, Laskowice) z prawidłowymi godzinami, numerami i kalendarzami – zepsute są tylko przystanki w pliku zbiorkom.live. Pomijanie
  ich obcinało rozkłady. Teraz `repair_trips`: ten sam pociąg (przewoźnik, numer `trip_short_name`/`plk_train_number`, najbliższa godzina
  odjazdu ≤ 30 min) z pliku mkuran.pl – jego przystanki i godziny, stacje dopasowane po nazwie, brakujące jako `mk_…`; prostokąt Pomorza
  (`REGION_BOX`) usunięty. Test: repair_trips na /tmp/kz/skmt + /tmp/mk/pt.zip – 154/154 naprawione, 0 kursów zostaje „szybkich”,
  pełne kolej_zb.build: „naprawione z mkuran.pl: 154, pominięte: 0”. ZASADA: kurs z błędnymi danymi naprawiać z drugiego źródła, nie wyrzucać.
- **RX1 (RAFATEX) – Nowy Sącz, Łabowa, Nawojowa jako przystanki Krynicy (dwa razy: km i kmx)**: drugie perony `<id>b` z krynica_muszyna.json nie mają
  obszaru i dostawały domyślne 'km'. Teraz `_km_area` – obszar peronu głównego (prostokąt KM_BOX się nie nadaje: Berest, Polany, Muszynka, Leluchów
  należą do gmin, a leżą poza nim). Test: blok wycięty z build.py na prawdziwych plikach – perony b od Krzyżówki do Nowego Sącza 'kmx'.
- **Planer – oś kroków**: pieszy pełną sylwetką (`IC_WALK`, viewBox przesunięty o .5 – sylwetka nie była na środku), przystanki pośrednie kropką 8 px
  z obwódką w kolorze linii (nie białą przerwą), bez „→” przed kierunkiem, linie osi `left:67px` + `translateX(-50%)` (środek kolumny symboli).
  Punkt z mapy: nazwa przystanku (≤ 80 m) albo adres z Nominatim reverse (`jpRevAddr`, podmienia pole i kroki `[data-pt]`), nie „Punkt na mapie (okolice…)”.
  Test: t/jp3.py (DPR 3), t/jp4.py (atrapa odpowiedzi Nominatim).
- **PRZYCZYNA klatkowania przy przybliżaniu mapy (12.2026, ślad t/trace.py)**: „Commit” ~20 ms na klatkę także BEZ pojazdów – podkład (płótno
  `#mapBase`) rysowany w każdej klatce ruchu, więc całe płótno (telefon DPR 3 ≈ 12 MB) szło do kompozytora co klatkę; `MAP.baseMs` mierzył tylko
  rysowanie w JS (kilka ms), więc tryb „na żywo” był zawsze włączony. Teraz w ruchu płótno tylko przesuwane/skalowane (`transform`, warstwa
  kompozytora), rysowane na nowo najwyżej co 150 ms przy oddalaniu (puste brzegi) i co 450 ms przy przybliżaniu. Wynik: Commit 1640 → 280 ms na 80 klatek,
  mediana klatki 27 → 16,6 ms (z pojazdami i bez, 1440×900 i 390×844 DPR 3). NIE wracać do rysowania płótna w każdej klatce. Test: t/zp4.py, trace.py.
- **Śledzony pojazd – kółko z ciągłą obwódką** (dawniej przerywana przy położeniu z rozkładu – na życzenie usunięta). Przełącznik pojazdów zapamiętany
  na urządzeniu (`localStorage` 'zi.mapVeh', wcześniej sessionStorage – ginął z kartą). Dotknięty pojazd zostaje na płótnie jako `VH.keep` (bez wygaszania
  warstwy .3 s – był półprzezroczysty, „podświetlony” do czasu wczytania kursu), usuwany przez drawVeh. Test: t/vtap.py, t/vpers.py.
- **Cofanie zamyka okna** (podgląd PDF, potwierdzenia uiAsk, okna w `<body>` z klasą `.alertDlg/.depDlg`, bez `.progDlg/.updDlg`): MutationObserver na
  dzieciach `<body>` daje każdemu oknu krok w historii (`OVL.stack`, id `ovlD<n>`, `dataset.ovlDyn`); popstate → `dlgClose` (X `.depX`, inaczej Esc,
  inaczej kliknięcie tła; okno, które się nie zamknęło, dostaje krok z powrotem); zamknięte X/Esc – krok cofany (`OVL.skip`). Strzałka przy logo:
  przy otwartym oknie `history.back()` – ta sama droga co przeglądarka. Kurs otwarty z samej mapy (pojazdy, tablica przystanku) – krok `{runV}`
  (`runHistPush`), popstate bez runV → `runExit(true)`; runExit z panelu cofa krok (`RUNV.skip`). `ovlN()` jako deklaracja funkcji (OVL to const
  niżej – TDZ). Test: t/pvb.py (podgląd: wstecz/strzałka/X/Esc, uiAsk), t/runb.py (kurs z pojazdów: wstecz/strzałka/runExit).
- **Podgląd PDF na telefonie (≤700 px)**: `.pdfPvBox` jako siatka – tytuł i X w pierwszym wierszu (`.depHead{display:contents}`), „Pobierz PDF” na całą
  szerokość u dołu; bez fokusu przycisku na ekranach dotykowych (żółta obwódka). Test: t/pvm.py.
- **Przyklejone podświetlenie po dotknięciu (telefon)**: reguły `:hover` biorą tło z `var(--hover,…)`; `@media (hover:none)` ustawia `--hover:transparent`
  (wyjątki – rozwinięta pozycja menu i przeciągany element personalizacji). Nowe reguły :hover pisać z `var(--hover,…)`. Test: t/vbtn.py.
- **Brama Wyżynna 01/02 (tramwajowe) z symbolem autobusu – przyczyna**: tramwaj nocny N0 (sylwestrowy, route_type 900) miał rodzaj `night`, a symKey
  dawał dla każdego nie-tramwaju symbol autobusu. Teraz build.py ustawia `nt` dla nocnych linii o route_type 0/900 (blok ZTM Gdańsk i ROUTES_OUT),
  strona: symKey `r.t==='tram'||r.nt` (dotyczy też tramwajów nocnych Poznania i Krakowa), nightTrams oznacza N0 przed przebudowaniem danych.
  Test: routes.txt z pliku ZTM Gdańsk (tylko N0), t/mpop2.py (01:T, 02:T).
- **Okienko przystanku na mapie**: „Przejdź do przystanku” jako ikona słupka (`.mpGoI`) w nagłówku (na telefonie w miejscu X); odjazdy ukrywane tylko
  całe poza panelem – ostatni widoczny może być ucięty (mpFit po `top`, nie `bottom`). Ikona „Pokaż całość” (#mapReset) – strzałki do środka
  (narożniki wyglądały jak pełny ekran).
- **PRZYCZYNA wolnego przesuwania po dotknięciu przystanku (ślad: RasterTask ~170 ms/klatkę)**: przy każdej zmianie viewBox przeglądarka rysuje
  od nowa całe polilinie zaznaczonych linii (32 linie przez miasto, ~50 tys. punktów; linie nocne przerywane – kreski liczone na całej długości
  w px przy przybliżeniu; kopie pod wiązką `#mapLinesU` też przerywane; `opacity` na każdej polilinii = osobna warstwa). Teraz: `clipLines`
  (fragment polilinii w oknie 2,2× widoku, pełne punkty w `CLIP.src`, obserwator `points`, `stroke-dashoffset` = pominięta długość; od 25.12.2026 tylko dla `#mapHL` – wiązkę przycina
  parCore), brak kopii pod liniami przerywanymi, `.dim`/`.pale` przez `stroke-opacity`. 1440×900: 183 → 50 ms (programowe rysowanie w teście), 390×844 DPR 3:
  67 → 17 ms. Test: t/pan.py [stop] [--trace], t/clipt.py (linie po dalekim przesunięciu).
- **Glitche podkładu przy przesuwaniu (pas bez podkładu)**: po zmianie na przesuwanie płótna bez rysowania w klatkach przesunięcie odsłaniało
  pusty pas do następnego rysowania (450 ms). Płótno `#mapBase` większe od mapy (`inset:-25%`, `BASE_M`, rozdzielczość ≤ 2×), rysowane w ruchu
  tylko gdy widok wychodzi poza narysowany obszar (z marginesem) albo przy przybliżeniu > 1,8×. Test: t/align.py (zrzut w trakcie gestu).
- **Minitablice w jasnym motywie jasne** (okienko przystanku na mapie, strona przystanku) – `html:not([data-theme=dark]) .miniBoard` z paletą
  `.depModal.light` (tablica Odjazdów). Dotknięty przystanek na mapie: prostokąt `rect.mkStop` w poprzek wiązki, obejmujący rzuty na WSZYSTKIE
  zaznaczone linie (`it.pp`, kierunek z odcinków linii `it.tg`, nie z `SEG`); geometria w `stopRect` (ramka `bb`, zajęta w siatce nazw).
  Nazwa NIGDY na liniach wiązki: miejsca na przedłużeniu prostokąta za krawędzią wiązki (wiązka pozioma – nad/pod, pionowa – z prawej/lewej),
  dopiero potem pozostałe (wcześniej nazwa obok środka stała na poziomej wiązce). Test: t/srect.py
  (Odrzańska, Brama Wyżynna – zrzuty).
- **Linia 2 (21–22.12 przez Politechnikę SKM – tymczasowa trasa) jako „wariant a” w całym okresie – przyczyna**: plik linii ma JEDNĄ trasę
  podstawową na kierunek (z przewagi dni roboczych całego rozkładu), więc okres z inną trasą pokazywał wszystkie kursy jako wariant.
  Teraz `perMain(L)` (widok rozkładu linii i przystanku, `PER_LS`): w wybranym okresie (WEEK), gdy dni robocze okresu nie mają ani jednego kursu
  trasą podstawową, a inny przebieg o tych samych krańcach ma więcej kursów niż trasa podstawowa – ten przebieg jest trasą podstawową okresu
  (zwykłe przystanki, bez litery), dawna trasa dostaje uwagę „Kurs przez: …” (przystanek jak w build.py: najrzadszy w innych przebiegach,
  potem najwięcej linii – `IDX.routes[].sn`); uwagi przebiegów o tych samych krańcach liczone od nowej trasy. Mapa, odjazdy, mSIP – bez zmian
  (pats[0]). Test: t/l2.py (#t2-0-0, #t2-1-0 – uwagi bez „Politechnika SKM”, „Kurs przez: Traugutta” dla sobót od 23.12).
- **mSIP w oknie (nie pełny ekran) mniejszy i z mniejszą liczbą przystanków**: `gdScale` liczył `--gs` ×0,78 z górnym limitem 34 px (pełny
  ekran: clamp(16px,min(2.4vw,4.4vh),64px)). Teraz ten sam wzór od wymiarów samego wyświetlacza. Dopasowanie liczby przystanków zmniejsza ją
  także, gdy przesiadki pod nazwą nie mieszczą się w wierszu (`.gnRow` scrollHeight > clientHeight – były ucięte). Test: t/msip.py
  (2576×1313, 1440×900, 1920×1080 – zrzuty).
- **NetworkMaker – przystanek na żądanie** (`s.req`): przełącznik z łapką (`reqBtn`, wciśnięty = ciemny) w okienku przystanku obok rodzaju
  i w wierszu listy „Przystanki”; łapka (`reqMk`) przy nazwie w okienku i na listach przystanków linii/wariantów. Przyciski okienka liczone
  bez `.reqB` (`button:not(.reqB)` – inaczej bs[0] „Zapisz” wskazywał łapkę). Test: t/nmreq.py (bramka logowania zdejmowana w teście).
- **Kafelki CARTO przy szybkim przybliżaniu – błysk własnego podkładu**: drawTiles zwracał `false`, gdy kafelków w kadrze było > 200 (klatki
  szybkiego oddalania), i drawBase rysował wtedy własny podkład. Teraz poziom kafelków obniżany, aż jest ich ≤ 200 – własny podkład tylko,
  gdy CARTO naprawdę niedostępne.
- **Własny podkład – treść (12.2026)**: basemap.py dokłada tory tramwajowe (`tm`, z kafelków z14 – w z13 ich nie ma), nazwy ulic (`n`,
  transportation_name z z14) i miejsc (`p`, place: miasta, dzielnice, osiedla); strona – `bmLabels` (napisy w pikselach ekranu, bez nakładania,
  także na nazwy i symbole przystanków SVG). Podgląd: t/bmprev.py (wymusza własny podkład). Pozostałe miasta dostaną napisy przy
  najbliższym odświeżeniu podkładu (co 30 dni albo `--podklad`).
- **Planer – rysowanie przy dużym przybliżeniu**: trasa, kropki i A/B rysowane w przekształceniu jednostek mapy (współrzędne ~10⁴ × skala ~10³) –
  poza dokładnością płótna: różna grubość linii, poszarpane kreski pieszej trasy, zniekształcone kółka. Teraz w pikselach ekranu (`SP`).
  Test: t/jpz2.py. Symbole nocne (z księżycem) w krokach planera zastąpione zwykłym autobusem/tramwajem (rozkłady bez zmian).
- **Kolej w Gdyni – ukośne „cięciwy” między torami**: (1) stacje techniczne (Gdynia Postojowa, Gdynia Cisowa Postojowa) leżą przy torach
  postojowych – przebieg przez nie zjeżdżał na bocznice; build.py `_rail` pomija stacje „Postojow/Towarow/Rozrządow”; (2) kolej_tory.snap
  zaczyna kolejną parę stacji od końca poprzedniej (ten sam tor), nie od punktu stacji – przy stacjach z torami SKM i dalekobieżnymi kolejny
  odcinek zaczynał się na innym torze i łączenie dawało ukośny odcinek.
- **Przystanki przy przesuwaniu mapy**: renderStopSyms rysuje przystanki z zapasem 30–40 % kadru (wcześniej 20–40 px) – przy przesuwaniu nie
  pojawiają się dopiero po geście. sw.js zapisuje kafelki CARTO na urządzeniu (`zi-tiles-v1`, 30 dni, ≤ 6000).
- **dBoard – znaki diakrytyczne tylko małymi literami + Shift** (`DBD.kbSh`, przycisk `[data-ksh]` ze strzałką na początku zestawu, wciśnięty =
  ciemny, przełącznik): wielkie litery (`DBD_KBG.U`) dopiero po Shift, niezależnie od ustawienia wielkości liter tablicy. Po przełączeniu
  fokus i kursor wracają do pola. Test: t/dbkbs.py.
- **Postoje techniczne w rozkładach kolejowych** („Gdynia Postojowa”, „Gdynia Cisowa Postojowa” – nie ma ich w PKP/Koleo): plik SKM Trójmiasto
  z zbiorkom.live ma je w stop_times z pickup_type = drop_off_type = 1. kolej_zb.py pomija takie wiersze (log „pominięte postoje techniczne”).
- **Linia 2 – soboty „przez Traugutta” (powrót błędu)**: po przebudowie danych trasa podstawowa to już Traugutta (od 23.12), a perMain w okresie
  20–22.12 (tymczasowo przez Politechnikę SKM) zamieniał trasę podstawową i dawnej dawał uwagę – kolumna sobót tego okresu pokazuje soboty od 23.12,
  więc wszystkie kursy dostały „Kurs przez: Traugutta”. Teraz po zamianie dawna trasa podstawowa jest też trasą właściwą: bez uwagi, przystanki zwykłe.
- **Kolory linii (autoColors)**: wspólne przystanki par liczone raz (macierz), kolor wspólny przy ≥ 2 wspólnych przystankach, inaczej linie najdalej od
  siebie; sąsiednie numery na liście (142/143 w Pradze) nigdy jednym kolorem, także pośrednio. Warszawa 441 → ~70 ms.
- **Pojazdy na żywo po zmianie miasta (Praga)**: indeks tras pojazdów (`VEH.rix`) unieważniany tylko przy nowej tablicy IDX.routes, a idxJoin
  dopisuje trasy nowego obszaru do tej samej tablicy – po przejściu np. z Gdańska do Pragi wszystkie pojazdy były zastępcze („v…”): szare
  i „Brak informacji o trasie”. Klucz także po długości tablicy. Do tego vehRun porównuje godzinę początku kursu po północy (Praga „26:56”) także
  z −24 h. Test: t/prgsw.py (przed: 128/128 zastępczych, po: 0).
- **Wybór miasta – rozwinięcie Trójmiasta** na komputerze nie przekłada województw między kolumnami: przed kliknięciem kolumny „zamrażane”
  (`break-before:column` na początku kolumn, liczba kolumn = liczba odcinków), zdejmowane przy zmianie zakładki, rozmiaru okna i zamknięciu. Test: t/cm.py.
- **Łączenie linii**: kolejność jak na liście linii (rodzaj, potem numer) niezależnie od wpisania; brak wspólnego odcinka – `naBox` (symbol + tekst).
  Aktualności bez wpisów przewoźnika – symbol informacji (`INFO_ICO`), nie gazety.
- **Wyłączona wyszukiwarka (`html.gsOff`) ukryta całkowicie** (pole i lupa na telefonie; przyciski paska `margin-left:auto`). Przywrócenie wyszarzonej
  wersji: klasa `gsShowOff` na `<html>` albo usunięcie reguły w fx2612.
- **Własny podkład**: zarysy budynków w osobnym pliku data/base_bd.json (tylko Trójmiasto, pobierany przy s < .02); tory jaśniejsze w ciemnym motywie.
- **Połączenia – układ formularza**: przycisk zamiany A↔B w wierszu nagłówka (`.jpHd` z `h2` i `#jpSwap`), pola A i B na całą szerokość karty
  (= szerokość przycisków opcji i „Wyszukaj połączenie”). Test: t/jpform.py (środek przycisku = środek nagłówka, krawędzie pól = krawędzie #jpGo).
- **„NetworkMaker” mniejszym krojem w „Więcej”**: navMoreOpen kopiował podpis przez `textContent` (gubił `<wbr>`), więc jednowyrazowy podpis był
  zmniejszany przez navLblFit. Teraz `innerHTML`, a podpis z `<wbr>`/miękkim dywizem nie jest „jednowyrazowy” – łamany w dwa wiersze. Test: t/navnm.py.
- **Znak N0 (tramwaj nocny) w tekście komunikatu owalny**: reguła `.chip.small.night.nt{width:34px}` przesłaniała szerokość znaków w tekście
  (`.chip.small.inl.inl` – 2,3958em), więc N0 był szerszy niż wysoki. `.chip.small.inl.inl.nt` – ta sama szerokość co wysokość. Test: t/n0chip.py.
- **Linie spoza pliku przewoźnika** (tramwaj świąteczny 1 GAiT, 18–23 i 26–30.12.2026): reczne/linie_specjalne.json – trasa ze `stop_id` pliku
  przewoźnika (perony dobrane tak, by każda para kolejnych przystanków była parą w jakimś kursie tramwajowym pliku – skrypt w opisie: t/specpick.py (uruchamiać w katalogu rozpakowanego pliku GTFS),
  0 przerw), kursy i daty; build.py `linie_specjalne(P,'ztm')` dopisuje je do routes/trips/stop_times/calendar_dates przed czytaniem pliku
  (bez shape_id – przebieg po torach przez street_shapes). route_id `S1` (nie koliduje z numerami ZTM). Po sezonie wpis usunąć z pliku.
- **Ikona w symbolu przystanku obracana na obróconej mapie** (ikona „wypadała” z kwadratu w róg): mapRotUpright dopisywał `rotate()` każdej grupie
  z `scale(` w `#mapSyms`, także ikonie wewnątrz symbolu (`symSVG`) – obracała się drugi raz, wokół własnego rogu. Ikona ma klasę `sic`
  i jest pomijana (obraca ją grupa symbolu). Test: t/rotsym.py (środek ikony = środek kwadratu przy obrocie 0/23/140; stara wersja 3,9 i 19,8 px).
  Testy mapy w Chromium bez GPU: duże przybliżenie trwa minuty – `set_default_timeout` ≥ 400 s, inaczej wygląda jak zawieszenie.
- **Ustawienia mapy (12.2026)**: „Trasy linii po kliknięciu przystanku” i „Scalaj przystanki przy oddaleniu” usunięte z panelu – zawsze włączone
  (zapisane `ztm.mapStopRoutes`/`ztm.mapMerge` = false pomijane; ukryte pola `#mapStopSw`/`#mapMergeSw` zostają dla starego kodu). Przełącznik
  ortofotomapy zastąpiony wyborem podkładu `[data-mbase]` CARTO / Ortofotomapa / tOSM (`MAP.bgK`, `mapSetBase`, localStorage `zi.mapBase`;
  tOSM = własny podkład z basemap.py – drawTiles zwraca false; dotyczy też Połączeń). UWAGA: `MAP.base` to ZAJĘTA nazwa (prostokąt obszaru miasta) –
  wybór podkładu to `MAP.bgK`. W piaskownicy testów kafelki CARTO są zablokowane, więc zrzuty CARTO/tOSM wyglądają tak samo – sprawdzać `MAP.bgK`,
  podpis źródła i liczbę zamówionych kafelków. Test: t/mapset.py.
- **Szybsze położenie** (`GEO_KEEP` = 10 min, `geoWarm`): przy starcie i po powrocie do karty – gdy zgoda już jest (`permissions.query`) – przybliżone
  położenie w tle do `ztm.here`; Odjazdy (openDep, przycisk lokalizacji), mapa (meWatch, przycisk „moje położenie”) i mSIP używają od razu ostatniego
  położenia (do 10 min) i przybliżonego odczytu (`enableHighAccuracy:false`, 3 s), dokładny GPS poprawia później (tablica zmieniana dopiero przy
  przesunięciu > 30 m). Test: t/geoq.py (atrapa: przybliżone po 300 ms, GPS po 5 s) – tablica 5019 → 333 ms, mapa 2494 → 408 ms.
- **tOSM zawieszał stronę (12.2026)**: budynki własnego podkładu (data/base_bd.json, całe Trójmiasto) były JEDNĄ ścieżką Path2D – przy każdym
  rysowaniu podkładu po przybliżeniu (s < .02) przeglądarka rasteryzowała setki tysięcy wielokątów (pomiar JS drawBase pokazywał kilka ms, bo koszt
  jest przy malowaniu klatki – w teście 197 s na jeden krok). Dotąd widać to było tylko bez dostępu do CARTO; wybór tOSM wymuszał ten podkład.
  Teraz budynki w komórkach siatki (`BD_CELL` 1,5 j., `MAP.bm.bdC` z ramkami, `bd=true`), rysowane tylko komórki w kadrze (drawBase i jpDraw).
  Test: t/tosm.py (czas całego kroku z czekaniem na klatkę, nie samego drawBase – 197 s → 1,6 s).
  zmniejszany przez navLblFit. Teraz `innerHTML`, a podpis z `<wbr>`/miękkim dywizem nie jest „jednowyrazowy” – łamany w dwa wiersze. Test: /tmp/t/navnm.py.
- **Przybliżanie mapy – przycięcia i przeskoki podkładu (12.2026, przyczyna)**: kafelki CARTO były rysowane na JEDNYM płótnie `#mapBase`,
  przerysowywanym w całości przy każdym wczytanym kafelku, w każdej klatce przenikania (180 ms) i co 120 ms w trakcie gestu – pomiar: drawTiles
  50–90 ms na rysowanie, długie zadania do 170 ms; w trakcie gestu podkład przeskakiwał między rozmytym zastępczym a ostrym. Teraz kafelki
  głównej mapy to osobne `<img>` w warstwach poziomów (`#mapTiles > div`, `TL`, `tlUpdate`/`tlFill`/`tlPrune`): w ruchu zmienia się tylko
  `transform` warstw (kompozytor), obrazki dekodowane `img.decode()` przed wstawieniem, nowy poziom pokazywany w całości naraz (`tlReveal`), bez przenikania kafelków; poprzednie poziomy pod spodem,
  aż bieżący pokryje widok, zapas z−3 dla 4× większego obszaru. Płótno tylko dla własnego podkładu (kafelki niedostępne albo tOSM).
  WSZYSTKIE mapy tak samo: wspólny kod `tlLayer(T,…)`, instancje `tlNew` – Mapa `TL` (#mapTiles), Połączenia `JTL` (#jpTiles, `jpTiles`, płótno
  #jpCv tylko trasa i punkty, widok z `JP.vbC`); dawne drawTiles/tileImg usunięte; NetworkMaker – Leaflet (też osobne kafelki). Nowa mapa
  z kafelkami – nowa instancja tlNew, nie własne rysowanie. NIE wracać do rysowania kafelków na płótnie. Test Połączeń: t/zoom/jpz.js. Kafelki biorą widok z `MAP.vbS` (ten sam, co viewBox linii) –
  `MAP.vb` zmienia się w zoomMap przed narysowaniem klatki (z `MAP.vb` kafelki były w pojedynczych klatkach przesunięte o 10–70 px).
  Testy w t/zoom (NODE_PATH=$(npm root -g), serwer na :8765): zalign (rozjazd kafelek–linie w każdej klatce ≤ 0,12 px, także 390×844 DPR 3), zcover (punkty mapy bez wczytanego kafelka w każdej
  klatce szybkiego przybliżania i gestu dwoma palcami – 0), zperf/zprof (długie zadania w trakcie przybliżania – 0). Uwaga: w kontenerze
  bez karty graficznej czasy rastra/kompozycji są zawyżone – liczy się JS i długie zadania, nie liczba klatek 33 ms.
- **Odskok widoku po oddaleniu (przyczyna)**: gest (zoomMap, szczypanie) pozwalał oddalić do 3× obszaru miasta (`sb*3`), a `clampVB` dopiero
  w applyVB po zatrzymaniu ograniczał do 1,5× i wsuwał środek do obszaru linii – po puszczeniu widok skakał o połowę i w bok. Teraz granica
  `sb*1.5` w gestach i `clampVB()` w każdej klatce previewVB. Test: t/zoom/zclamp.js (szerokość widoku i środek przed/po zatrzymaniu bez zmian).
- **Ustawienia mapy nie otwierały się (22.12, przyczyna)**: przy usuwaniu dawnego drawTiles wycięto fragment „od tileImg do drawTiles”, a po scaleniu
  z main leżały tam też `mapBaseGet`/`mapBaseSeg`/`mapSetBase` – otwarcie panelu rzucało `mapBaseSeg is not defined`. Przy wycinaniu bloku
  między dwoma znacznikami porównać listę funkcji przed i po (zniknąć mogą tylko zamierzone). Test: t/setmob.js (⋮ → Ustawienia na telefonie).
- **„Spod podkładu przebija się inna warstwa” (22.12, przyczyna)**: przy zmianie poziomu kafelki nowego poziomu wchodziły pojedynczo, każdy
  z przenikaniem 0,18 s, na powiększony poprzedni poziom – przez chwilę mozaika dwóch poziomów i prześwitujące stare napisy/szczegóły. Teraz nowy
  poziom (gdy pod spodem coś już widać) jest ukryty (`L.hid`, visibility), dopóki nie ma wszystkich kafelków widoku (`tlFull`), najdłużej 450 ms i tylko nad w pełni wczytanym poprzednim poziomem,
  i pokazuje się naraz (`tlReveal`); kafelki bez animacji wejścia. Test: t/zoom/zvis.js (kafelki z numerem poziomu i kolorem – zrzuty klatek
  szczypania, przesuwania i oddalania; w żadnej klatce dwa poziomy obok siebie w widoku poza krótkim zapasowym z−3 przy krawędzi).
- **Podkład ładował się za długo (22.12, przyczyny)**: (1) kafelki zamawiane od rogu widoku, a zapasowy poziom z−3 (obszar 4×) i marginesy
  szły razem z widocznymi o łącze – teraz kolejność od środka, widoczne `fetchPriority='high'`, reszta 'low', z−3 po bieżącym; (2) nowy poziom
  ukryty do 1,5 s nad rozmytym podkładem (moja poprzednia zmiana) – teraz 450 ms; (3) w ruchu kafelki dopiero po 120 ms bez zmiany poziomu – 70 ms;
  (4) sw.js przeszukiwał pamięć podręczną (do 6000 wpisów) przed KAŻDYM nowym kafelkiem – teraz spis zapisanych adresów w pamięci (`tK`),
  nieznany kafelek od razu do sieci; (5) preconnect tylko do a.basemaps – dodane b/c/d. Wstępne pobieranie (`tlPre`): gdy widok pełny i mapa
  stoi – następny poziom dla środkowej połowy widoku (niski priorytet, poziom `pf` nie usuwany przez tlPrune; nie przy saveData/2g).
  Pomiar t/zoom/zload.js (stałe 250 ms na kafelek, 6 naraz, świeża strona): przybliżenie o ~1,6 poziomu 1090 → ~700 ms, o 1 poziom 274 → ~0 ms.
- **Kropka położenia zniekształcona przy szybkim przybliżaniu**: promień w jednostkach mapy (`8*unitsPerPx`) przeliczany dopiero po geście –
  w klatkach rosła/malała (7–47 px). Teraz kreska zerowej długości z zaokrąglonymi końcami i `vector-effect:non-scaling-stroke` (stałe px),
  przepisywana tylko przy zmianie położenia. Test: t/zoom/zme.js + t/zoom/zme.py (rozmiar plamki w klatkach nagrania: 15–16 px).
- **Koraliki – długi symbol linii** („Krynica-Bardejov”): kwadrat `BS` ucinał napis – teraz prostokąt `BW` z szerokości napisu (`korTW`·0,88 – RC
  węższy od Roboto), linia przesunięta (`x0`) tylko tyle, by pochylona nazwa pierwszego przystanku nie zachodziła na symbol (po przesunięciu
  przeliczać `xl` i `SR`). Nazwy przystanków: z paskiem miast (`TB` – ten sam warunek co `bands.push('town')`) bez miejscowości, bez paska –
  `labF` (miejscowość ze źródła: „Kowale Szkoła Metropolitalna”, „Krynica Zdrojowa - Bank” → „Krynica Bank”). Wybór wariantu schowany
  (`KOR_PAT_UI=false`, kod zostaje; nagłówek grupy „Opcje”). Test: t/korsym.py, t/korpan.py. PDF w piaskownicy nie do sprawdzenia (cdnjs zablokowany).
- **Klatkowanie przybliżania i obrotu mapy – symbole i nazwy przystanków (22.12; część o obrazkach `SPR` ZASTĄPIONA 25.12.2026 – „Mapa klatkowała”; przyczyny, ślad t/zoom/zframe.js)**: (1) obrót dwoma palcami: obsługa
  gestu czytała `getBoundingClientRect`/`offsetWidth`/`clientWidth` po zmianie stylu w każdym ruchu (przeliczenie stylu i układu całej mapy), a kąt
  był zmienną CSS `--rot` na `#mapRot`, dziedziczoną przez wszystkie elementy SVG – teraz `mapAreaRect()` (pamięć, odświeżana przy dotknięciu,
  resize, scroll), wymiary z `elWH`/`R._wh`, kąt wprost w `transform`; (2) ~90 % rastrowania warstwy mapy to nazwy (tekst z obwódką 5 px) i ikony
  symboli – każda zmiana viewBox i prostowanie nazw rasteryzowały je od nowa. Teraz to obrazki (`SPR`: `sprSymbol`, `sprLabels`, płótno w DPR,
  PNG przez toBlob, pamięć po treści i kolorach, motyw → renderLabels); tekst zostaje w DOM ukryty (`visibility`), symbol z `<title>`; bez
  obrazka (czcionka niewczytana, nieznany element) – zwykłe SVG. Telefon DPR 3, gest obrotu: JS 1852 → ~600 ms, raster 1547 → ~400 ms; średnie
  przybliżenie: JS 5228 → 730 ms, długie zadania 47 → 1. Nowy element w `#mapLabels` z tekstem/ikonami – też przez SPR. t/rotsym.py nieaktualny
  (ikony nie są już w SVG) – obrót sprawdzać zrzutem. Przyciski +/− mapy usunięte (na życzenie); w Połączeniach były już ukryte.
- **Miganie nazw i symboli po każdym geście (22.12, przyczyna; ZASTĄPIONE 25.12.2026 – nic nie jest już podmieniane)**: po zatrzymaniu przybliżania renderLabels rysuje nazwy od nowa; sprLabels chował
  tekst od razu po wstawieniu obrazka, a obrazek (adres blob) na telefonie pojawia się dopiero w następnej klatce – przez klatkę mapa bez nazw;
  symbol podmieniany `innerHTML` – to samo. Teraz tekst / dawna treść symbolu znika dopiero po zdarzeniu `load` obrazka (`sprSymSet`).
  W Chromium bez karty graficznej obrazek jest od razu – mignięcia nie widać w teście; t/zoom/zflick.js (klatki nagrania: piksele nazw
  i symboli, przebłyski całego obrazu A→B→A; BIG=1 duży zakres, TZ_DIR kafelki w kolorze poziomu, LAT opóźnienie kafelków).
- **Miganie paska górnego z logo przy przybliżaniu (22.12, przyczyna – kompozytor)**: pasek (`position:fixed`) nie miał własnej warstwy i był
  doklejany do warstw mapy, które w trakcie gestu powstają i znikają; do tego po każdym geście ~250 symboli przystanków z animacją
  `el.animate` (każda animacja = osobna warstwa) – do 277 warstw naraz. Teraz `header.top,nav.rail{will-change:opacity}` (stała warstwa;
  NIE transform/filter – menu w pasku są `position:fixed`), animacje symboli tylko przy ≤ 8 zmienionych symbolach. Wynik: ≤ 30 warstw,
  jedna warstwa paska przez cały gest. Test: t/zoom/zlayers.js (NODE_PATH=$(npm root -g)).
- **Przystanki tylko na wariantach linii bez odjazdów (22.12, Godętowo, Bożepole Wielkie, Lębork; R3 nie miał nawet Redy/Rumi/Wejherowa)**:
  `sn` w indeksie (build_routes) to przystanki samej trasy podstawowej (`pats[0]`), a odjazdy (depFor, depLive), strona przystanku,
  wyszukiwarka i Połączenia szukały linii przystanku po `sn` – mapa (warianty `vs`) je pokazywała, ale „Brak odjazdów”. Teraz build.py
  dopisuje `sv` (przystanki tylko na wariantach), strona – `rSA(r)` (sn + sv) we wszystkich pytaniach „które linie obsługują przystanek”;
  `sn` bez zmian dla kolorów, podobnych linii i „Kurs przez”. Test: t/varstop.js (sv policzone z data/rp – odjazdy, okienko, strona przystanku).

- **Przegląd całej strony (23.12.2026)** – narzędzia w t/audyt (NODE_PATH=$(npm root -g), serwer :8765): audyt.js (wszystkie widoki × rozmiar × motyw
  × język, ADM=1 – za logowaniem), okna.js (okna i panele), malpa.js (losowe klikanie, SEED=…), miasto.js (zmiana miasta z zaznaczoną linią),
  jezyki.js (polskie teksty w innym języku, LG=de), plynnosc.js (długie zadania przy 4× wolniejszym procesorze). Znalezione przyczyny:
  - **Mapa bez przystanków po zmianie miasta z zaznaczoną linią**: `MAP.hl/varOf/dirOf` zostawały z poprzedniego miasta → wyjątek w varRow/lineColor
    i przerwane rysowanie. openMap zostawia tylko linie istniejące w nowym mieście. Między `MAP.vb=null` a wczytaniem mapy opóźnione relayout/updatePar/
    renderLabels rzucały wyjątek – sprawdzają `MAP.vb`.
  - **Strona dużego przystanku (~1750 odjazdów) blokowała obraz ~1,3 s**: cała tabela budowana dwa razy i co 30 s, `chip()` i `late()` w każdym wierszu.
    Teraz porcje `.spPart` po 60 wierszy (`content-visibility:auto`, stała kolumna znaku `--spCw`), znak linii z pamięci `chH`, bez zmian – bez rysowania.
  - **`localeCompare` z opcjami w sortowaniu** tworzy Collator przy każdym porównaniu – wspólny `NUM_COL`.
  - **Teksty składane z danymi** („Trasa podstawowa: X – Y”, „przystanek X”, „24 przystanki, 36 min”, „N brygad”) nie trafiają w klucz ROWS – wzorzec w `trS`;
    tekst w CSS `content:"…"` tłumaczyć regułami `html[lang=…]`.
  - **Odświeżanie w tle przez `innerHTML`** (Wiadomości co 30 s) zabierało fokus w trakcie pisania – przywracać fokus i kursor.
  - **`scrollIntoView` podstrony** chował górny odstęp (tytuły na różnej wysokości) – nowa podstrona Zarządzania od `scrollTop=0`.
  - **Podwójna strzałka „Dni robocze ▾▾”**: `.wksel::after` i strzałka listy ssel naraz. Panel wariantów na telefonie przykrywał przyciski mapy (`--mvH`).
- **Odjazdy – ekran wyszukiwania przystanku (`DEP.st`: wait/none/ask, `depMsgDraw`, `depFind`)**: przy pierwszym otwarciu po uruchomieniu (dla miasta spoza
  `DEP.okC`) zawsze wyszukiwanie, bez ostatniej tablicy; odświeżenie strony (F5) tablicę zachowuje (sessionStorage `ztm.depOk`). Wynik „brak”/„inne miasto”
  dopiero po ostatnim odczycie położenia (przybliżony bywa daleko). Ustawienie przystanku skądkolwiek → `depOk()` (przerywa wyszukiwanie), inaczej spóźniony
  odczyt GPS nadpisałby wybór. „Nie” – bez ponownego pytania o to miasto do dotknięcia przycisku lokalizacji (`DEP.no`).
- **Miasto według położenia** (`cityNear`): data/miasta.json (ixsplit.py `city_grid`, siatka 1/200° z przystankami miast, bez kolei) – nie wczytywać do tego
  indeksów innych miast. `oth` = okolice Trójmiasta (pasuje do każdego z trzech miast), `kmx` = `km`. „Automatyczne dopasowanie miasta” – `ztm.autoCity`,
  `autoCityStart` raz po uruchomieniu; nie przy adresie konkretnej linii/przystanku ani przy mieście przypisanym kierowcy.
- **Gest odświeżania** (`PTR` w gestTest: Odjazdy, Rozkłady, Aktualności) – **ikona nachodziła na nagłówek (przyczyna)**: była `position:fixed`, a treść przesuwana
  `transform`-em; gdy palec wracał w górę, strona zaczynała się przewijać i treść wjeżdżała pod nieruchomą ikonę. Teraz `.gePtr` to biały pas w układzie strony
  nad treścią (`PH` 52 px, ikona wewnątrz, `overflow:hidden`) – przewija się razem z treścią; przy zwijaniu część przewinięta poza ekran znika razem ze
  `scrollTop`. W Odjazdach tablica przewija się w środku – pas `abs` nad nią. `atTop` nie liczy przewinięcia Rozkładów pod otwartą sekcją (blokowało gest
  w Aktualnościach i Odjazdach). Test: t/dfind.js (G=1 – tylko gest: ciągnięcie, cofnięcie palca, przewijanie w trakcie wczytywania; pas nie nachodzi na treść).
- **Numery dłuższe niż 3 znaki w kółku małej tablicy** („SKA1” wychodziło poza symbol): `sqCls` dawał klasę tylko do 3 znaków. Teraz `len4` (mniejszy krój
  w `.mb.circle`) i `long` (szerszy symbol) – mała tablica, widok kursu, tytuł mapy, mSIP. Test: t/heading.js (szerokość napisu < szerokość symbolu).
- **Strzałka kierunku przy położeniu na mapie** (`meArrow`, `meHead`, `meOri`, `#mapMeA`): osobny element HTML w `#mapRot`, nie część SVG (zmiana kierunku nie rysuje
  mapy od nowa); położenie liczone razem z viewBox (`MAP.vbS`). Kompas: `deviceorientationabsolute` / `webkitCompassHeading` (iOS – zgoda dopiero po dotknięciu
  przycisku położenia), bez kompasu – kierunek z GPS w ruchu, bez obu – sama kropka. NIE rozpoznawać iOS po `requestPermission` – nowe Chromium też
  je ma. Test: t/heading.js.
- **Linie regionalne Krakowa** (K2, K3, K5, K7, K7P…, S3/S7/S34 – build.py, id `kk<numer>`): wcześniej tylko SKA. Tylko kursy przez Kraków. Stacje poza siecią SKA mają
  obszar `krkx` (jak `kmx`), inaczej mapa Krakowa obejmowałaby pół Polski; przepisane listy obszarów (podkład Trójmiasta, ixsplit `tri`) muszą go
  pomijać. Test: t/krkreg.py (sam blok na prawdziwym pliku kolej_zb).
- **Nazwy przystanków zaznaczonej linii obracały się w trakcie obrotu mapy (przyczyna)**: `mapRotUpright` dopisywał obrót każdej grupie z `scale(` w `#mapLabels` – także
  zewnętrznej grupie przystanku, której wewnętrzna `.urot` jest już trzymana prosto (obrót podwójny; po geście renderLabels to poprawiał). Grupy z dzieckiem
  `.urot` są pomijane. Miejsca nazw liczone od nowa w trakcie obrotu tą samą funkcją (`rotRelabel`, odstęp wg czasu rysowania), najpierw dotychczasowe miejsce
  (`L.pc`, `MAP.npc`), więc po geście układ się nie zmienia; prostokąt dotkniętego przystanku do szukania miejsca – w układzie ekranu (`it.rk`). Test: t/rotlab.js.
- **Dni szczególne (24.12, 25.12, 31.12…) znikały, a wyglądały jak zwykły rozkład całego tygodnia (23.12.2026, przyczyny)**: (1) `choose()` pomijał wszystkie święta
  z góry („w święto rozkład niedzielny”), więc plan przewoźnika na 24/25.12 (Gdańsk 3 do Nowego Portu) nigdy nie trafiał do danych; (2) wzorcową sobotą tygodnia
  była 26.12 (święto) – cały tydzień dostawał rozkład świąteczny; (3) strona nie miała Wigilii na liście świąt; (4) najwyżej jeden dzień szczególny na tydzień, a przy
  okresie z kilku tygodni czytany był tylko pierwszy; (5) w łączeniu linii porównanie bez uwag (kurs wydłużony wyglądał jak zwykły). Teraz: `SPEC` (święta, Wielki
  Piątek, Wielka Sobota, 31.12) nigdy nie jest dniem wzorcowym, każdy porównywany z planem swojego typu dnia, różny (także brak kursów) = `dates['x<RRRRMMDD>']`
  i żółta kolumna z datą (`xDays`, `xLbl`; te same rozkłady w kilku dniach – jedna kolumna). `dates['x<data>']='h1'` = odesłanie do zwykłego planu (bez kolumny).
  Test: t/swbuild.py [RRRRMMDD] (build na prawdziwym pliku), t/dnispec.js, t/dnispec2.js (kopia strony z podmienionymi data/rp, udawany zegar).
- **Krynica/Muszyna – święta i ferie** (reczne/km_dni.json – dni bez kursów wg legend przewoźników; `nie` przy kursie w km_dodatkowe.json): Zapopradzie 6 i 9
  „w soboty i niedziele oprócz świąt”; MPGK i RAFATEX nie jeżdżą 1.01, 25.12 i w Wielkanoc (RAFATEX 26.12, Poniedziałek Wielkanocny, Boże Ciało – tylko kursy z „+”);
  Bardejów nie 24.12–1.01 i od Wielkiego Czwartku do wtorku; Podegrodzie nie 24–26.12, 1.01, Wielkanoc, Boże Ciało. Kursy MPGK z „f” tylko w dni szkolne, z „H”
  (ferie.pdf) tylko w ferie i przerwy (`days` 'w' / 'wf' / 'f'; `sch` – linia bez kursów „f” ma w ferie pusty rozkład). `SCH_OFF` w build.py i index.html – te same daty.
  Legendy części plików są tylko na obrazie (pdftoppm). Tabele trasowe MPGK (2020–2024) były starsze niż przystankowe (16.02.2026): brakowało 10 kursów
  powszednich, a 4 miały zły przebieg/godziny – poprawione (reczne/narzedzia/km_powszednie.py). PRZYCZYNA: dane z tabel tras, nie z tabel przystanków –
  po każdej zmianie rozkładu porównać każdy odjazd z tabel przystankowych z kursami w krynica_muszyna.json i odwrotnie. Tabele przystanków podają też
  PRZYJAZD na przystanek końcowy (cel = ten sam przystanek) – to nie jest brakujący kurs.
- **Berest, Piorunka, Czyrna – przystanki obok drogi i linie przez pola** (położenia zgadywane z punktów wsi; także odcinki bez przebiegu w `legs`): położenia ze
  słupków OSM (reczne/narzedzia/km_berest.py), a kolejność i czasy z tabel. Gdy OSM jest zablokowany: Overture Maps na S3 (overturemaps-us-west-2, parquet,
  czytany fragmentami – słupki w base/infrastructure, drogi w transportation/segment). Każda nowa para przystanków musi mieć wpis w `legs`, inaczej linia prosto.
  Numer `km149` jest zajęty w mpgk_slupki.json (parking) – nowe przystanki km160 (Berest Koczwarówka), km161 (Czyrna Banica), km162 (Czyrna Świetlica).
- **Ten sam przystanek dwa razy na trasie MPGK (słupki a/b)**: słupek wybierany po celu kursu, a przy przejeździe wsi w obie strony cel jest na obu tabelach.
  Teraz najpierw godzina z tabeli słupka (`h` w mpgk_slupki.json, dni powszednie), cel tylko w zapasie. Po zmianie rozkładu odświeżyć `h`.
- **Rozkład linii – odstęp trasa–tabela** (`.tt{gap}`) = margines strony (16 px, jak od tabeli do prawej krawędzi).
- **GZM – znikające linie i dni (23.12.2026)**: portal dzieli rozkład na kilkanaście plików po 1–4 dni, a gzm_gtfs brał tylko najbliższy z dniem powszednim, sobotą
  i niedzielą – brakowało 20 linii szkolnych, wszystkich dni po 27.12, a 24.12 jako jedyny „dzień powszedni” zostawiłby GZM bez kursów w dni robocze. Teraz wszystkie dni od
  dziś (data z najnowszego pliku, który ją ma – bywa w dwóch), jednakowe kursy raz. Test: t/gzmt.py [RRRRMMDD] – kursy i linie każdego dnia = plik źródłowy.
- **Linia zawieszona na przerwę świąteczną pokazywana jako kursująca „Obecnie”**: tpKey przy braku kursów w tygodniu brał następny tydzień. choose() zapisuje `nw`
  (tygodnie, które plik obejmuje, a linia nie jeździ) → `_xw` w loadRoute → „Linia nie kursuje w dniu X. Najbliższy kurs w dniu Y”.
- **Lista wyszukiwania – długi symbol linii** (Krynica-Bardejov) ściskany we flex i łamany poza kolorowym tłem: `flex:none`, jeden wiersz, nazwa słowna nad trasą (`.gsW`);
  lista ma co najmniej 300 px przy wąskim polu. Test: t/gslist.js.
- **Kursy w złym kierunku (Gdańsk 3: Łostowice → Nowy Port Zajezdnia jako „do Łostowic”; 8, 210, Wrocław 15/914/D, 67 linii w Łodzi – 24.12.2026)**: `direction_id`
  w pliku przewoźnika bywa błędny (Wrocław – pół na pół). `orient_dirs` w build_routes (wszystkie miasta, bez kolei) porównuje każdy przebieg z najczęstszym po
  kolejności nazw przystanków; log „poprawione kierunki kursów”. PUŁAPKA: kopia pliku Gdańska z zbiorkom.live ma dobre kierunki, budowanie używa pliku ZTM (ckan) –
  testować na pliku, którego używa build.py (`SOURCES`). Test: t/kier.py plik.zip 3,8,210 (liczba kursów zajezdniowych w obie strony równa).
- **Przebudowa uruchomiona ręcznie „znikała” (24.12.2026)**: GitHub trzyma w grupie `concurrency` tylko jedno czekające zadanie, a cogodzinne sprawdzenie w update.yml (które
  zwykle nic nie buduje) było w tej samej grupie i anulowało czekającą przebudowę. Teraz `gate` to osobne zadanie poza kolejką, w kolejce tylko `update`. Po uruchomieniu
  przebudowy sprawdzić, że nie ma `cancelled` i że commit poprawki jest przodkiem zbudowanej wersji.
- **Przystanki wariantu po złej stronie krańca (Gdańsk 3: Nowy Port ZA Brzeźnem Dom Zdrojowy zamiast przed; w drugą stronę przed zamiast za)**: listę
  przystanków linii build_routes składał po identyfikatorach słupków, a kursy z Nowego Portu stają w Brzeźnie na innym peronie (02/03) niż kursy, które tam
  kończą (01) – cały wariant trafiał przed następny wspólny przystanek. Teraz `merge_variants`: inny peron przystanku trasy podstawowej (ta sama nazwa, między
  sąsiednimi wspólnymi przystankami kursu) to ten sam punkt trasy; gdy pogorszyłoby to kolejność któregoś kursu (pętle) – dawny sposób. Na liście linii
  (`thru` w renderLine) peron wariantu jadącego dalej przez kraniec ma własny wiersz – z peronu krańcowego nie ma odjazdów tych kursów. Test: t/scal.py
  [linie] (wszystkie linie: „gorzej: 0”), t/peron3.js.
- **Kraniec obsługiwany z dwóch słupków = jeden wiersz „01 / 02”** (decyzja użytkownika 24.12.2026; dwa wiersze sugerowały, że tramwaj staje na 02 i potem na 01):
  `endTw(d)` (wiersz drugiego słupka → kraniec; tylko sąsiednie wiersze, nie pętle, nie linie w dwóch częściach), `twNum` (numery), `depsTw` (wspólny rozkład),
  kursy z drugiego słupka BEZ litery – godzina na pastelowym tle (`span.tw`, `--tw1/--tw2`, także na wydruku), w uwagach próbka tła i „Odjazd z przystanku Brzeźno Dom
  Zdrojowy 02” (`twMarks`, `twText`; gdy odjazdy są tylko z drugiego słupka – sama uwaga, `twAll`).
  Kraniec, na którym kursy podstawowe kończą: wiersz otwiera odjazdy wariantu, cel w nagłówku i minuty z `twBest`. `departures()` zostaje dla JEDNEGO słupka (łączenie
  linii, eksport zbiorczy – arkusz na każdy słupek). Adres drugiego słupka (#t3-0-7) otwiera wspólny rozkład. Test: t/slupki2.js (CZ=0/3…2/3, wszystkie linie), t/slupki3.js.
- **Przeciągnięcie w dół w Rozkładach = przeładowanie całej strony z najnowszą wersją** (wymaganie 24.12.2026; `reAll` w gestTest): wcześniej strona przeładowywała się tylko
  przy nowszych DANYCH (`generated`), a nowej wersji samej strony nie sprawdzała (`appVerCheck` tylko przy starcie i po godzinie, raz na numer). Teraz `appVerCheck(true)`:
  nowsza wersja → okienko aktualizacji i przeładowanie z wyczyszczoną pamięcią, ta sama → zwykłe przeładowanie, brak połączenia („off”) → bez przeładowania, odświeżany widok.
  WYŁĄCZNIE na ekranie wyboru linii (`#app>#board`) – na stronie linii, przystanku i łączenia gestu nie ma (wymaganie 24.12.2026); odświeżanie wbudowane
  w przeglądarkę wyłączone (`html{overscroll-behavior-y:none}` w gestTest). Odjazdy i Aktualności – jak dotąd odświeżana tylko treść. Test: t/ptrupd.js; sam gest: t/dfind.js (G=1).
- **Kolumna dnia szczególnego (24.12…) tylko na części przystanków**: `dropSameX` porównywał odjazdy z jednego przystanku – tam, gdzie godziny były jak w niedzielę, kolumna znikała.
  Rozkład szczególny obowiązuje na całej trasie (wymaganie 24.12.2026): o kolumnie i łączeniu takich samych dni decyduje rozkład całej trasy (`lineSig`; od 25.12.2026 tylko pokazywanego kierunku – „Tygodnie i kolumny” niżej).
  Test: t/slupki4.js (A=miasto, CZ=k/n) – „rozne” puste.
- **„Zniknął wybór okresu” (24.12.2026) – to nie błąd**: wybór jest tylko, gdy w danych są co najmniej 2 różne zwykłe rozkłady (`periodsOf`). Do 22.12 były (nowy rozkład od 23.12, a święto 26.12 udawało
  zwykłą sobotę); plik ZTM Gdańsk obejmuje 23.12–6.01 i zwykły rozkład zmieniają w nim tylko 127, 199, 269, 512 (od 4.01) – te linie wybór mają. Sprawdzać na pliku źródłowym, dzień po dniu.
- **GZM – po północy portal ma tylko kilka dni** (usuwa wszystkie pliki i wystawia nowe po jednym co ~45 min, komplet ok. południa) → 24.12 zniknęło ~20 linii. `gzm_gtfs.build(prev=…)`: dni, których
  portal jeszcze nie ma, z poprzedniego wyniku (cache/zrodla/gzm.zip). Test: t/gzmprev.py RRRRMMDD N (część + kopia = pełny zbiór).
- **Rozkład tydzień po tygodniu (24.12.2026, wymaganie; wszystkie miasta)**: okresy („Obecnie ▾”) zastąpione tygodniami poniedziałek – niedziela (‹ 21.12 – 27.12 ›, `wkSpan`, `WEEK` =
  numer tygodnia od bieżącego, NIE indeks `IDX.weeks`). Kolumny (`wkCols`) z konkretnych dat tygodnia od dziś: klucz = rodzaj dnia + pierwsza data (`w20261228`), `grpOf(k,deps)` = opis
  (dates, until). „Dni robocze” tylko gdy w tygodniu został zwykły dzień roboczy; daty z różnych tygodni nigdy w jednej kolumnie. Dane bez zmian – kursy daty z `planAt` (dayKeyOf + planOf).
  Zmiana rozkładu w środku tygodnia = druga kolumna i ramka `.untl` „Rozkład obowiązuje tylko do wtorku, 5 stycznia” (tylko dni robocze; pojedynczy dzień szczególny to nie zmiana).
  PUŁAPKI: (1) okna `IDX.weeks` zaczynają się od dziś, więc koniec pliku przewoźnika (Praga 6.01, Warszawa 30.12) wyglądał jak zmiana rozkładu – koniec zakresu = ostatnie okno z kursami
  linii; (2) dzień bez kursów (GZM 31.12) to nie nowy rozkład; (3) święto w tygodniu zmiany (168, 6.01) może należeć już do nowego rozkładu. Wydruk zbiorczy – pierwszy pełny tydzień.
  Test: t/tyg.js (A=miasta – każda data w jednej kolumnie i jej kursy = kursy daty: „bad: 0”, `unt` przejrzeć), t/tyg2.js (ekran), t/tyg3.js (łączenie, wydruk, brygady, języki, dymny).
  Nagłówki kolumn: sam rodzaj dnia; daty (`dayDt`) tylko, gdy w tygodniu są dwa rozkłady dla tego samego rodzaju dnia albo ramka „tylko do…” (wymaganie 24.12.2026); żółte kolumny – zawsze z datą.
- **GZM – autobus zastępczy T-13 doklejony do tramwaju T13** (31.12: 144 kursy zamiast 36; linii T-13 nie było na liście): identyfikator linii (`rk`) gubi znaki spoza
  liter i cyfr. `T-<numer>` ma teraz `gzTz<numer>`. Gdy liczba linii w logu jest mniejsza niż w pliku, sprawdzić zlane oznaczenia. Test: t/gzmid.py KATALOG_GTFS [linie]. To samo w Łodzi: autobus „6.” w tramwaju 6 (teraz `ld6z`).
- **PRZEGLĄD DANYCH WSZYSTKICH MIAST (24.12.2026) – rozkład każdej daty zamiast „dni wzorcowych”**: dane trzymały po jednym dniu roboczym / sobocie / niedzieli na tydzień (`w0`, `s0`…), a strona zgadywała
  z nich resztę dat – stąd wracające błędy. Teraz plik linii ma `d0` i w każdym kierunku `dt` (numer planu dla KAŻDEJ kolejnej daty, −1 = nie jeździ), `est` (dni przewidywane), `end` (ostatni opublikowany dzień); strona:
  `dtInit`, `planD`, `dtKinds` (rodzaj daty: zwykła / szczególna / piątki / zmiana), klucz planu `d<data>`. Stare klucze zostają tylko dla starszych kopii strony. NIE wracać do zgadywania.
  - **Koniec pliku przewoźnika w środku tygodnia (Gdańsk 3 bez soboty 9.01 – plik ZTM do czwartku 7.01)**: `day_map` uzupełnia tydzień do niedzieli ostatnim opublikowanym dniem tego samego rodzaju; kolumna z samych
    takich dni ma ramkę „Rozkład przewidywany – opublikowano do …” (`estTx`). To samo dla dziury w środku pliku (Wejherowo: styczeń) i dni, w których plik ma tylko ślady kursów (progi względem najpełniejszego dnia, nie mediany).
  - **Plik nieaktualny nie zastępuje dobrego** (`feed_old` w fetch_src): kopia hvv z Mobility Database skończyła się 12.12 i nadpisała zachowaną → Hamburg bez linii; plik VRS też do 12.12 → Kolonia bez linii.
    Zapas: gtfs.de (`ham_de`, `ham_s` z rv_free – S-Bahn, `kol_de` w de_miasta.py; linie związku z przystankami w mieście).
  - **Warszawa**: plik zbiorkom.live ma pełne dni tylko do 1.01, dalej po 4 kursy → dni po nim z mkuran.pl na tych samych przystankach (`merge_waw`, `full_until`).
  - **Poznań**: adres ogólny ZTM oddaje tylko NAJNOWSZY z wielu plików (24.12: plik od 26.12, jeden dzień) → `poz_all` składa wszystkie pliki z listy, każdy dzień z najnowszego, który go ma; plik z dzisiejszym dniem bez przedrostka kursów.
  - Okno danych kończy się w niedzielę (`WIN_SUN`) – od czwartku kończyło się w środę i ostatni tydzień był bez soboty i niedzieli.
  - Test: `t/miasto_build.py <miasto> <plik>` (każda linia i data = plik przewoźnika, `bad: 0`; miasta z de_miasta – plik najpierw wyciąć), `t/kopia.py` (kopia strony z tymi danymi), `t/tygdt.js` (A=miasta P=port: każda data dokładnie w jednej
    kolumnie i z planem tej daty, `bad: 0`; `szczeg`/`zmiany`/`przewid` przejrzeć), `t/tygzrz.js` (zrzuty). Sprawdzone na plikach: wszystkie miasta oprócz Ostrawy, Kilonii i Flensburga (źródło niedostępne z piaskownicy – przez wynik budowania).
- **Łączenie 2+6 usunięte w Trójmieście** na życzenie (`COMBO_OFF`; także zapisane wcześniej na urządzeniu/koncie; dodane od nowa ręcznie ma `u:1` i jest widoczne). Test: t/combo26.js.
- **Kierunki po łączeniu dwóch plików (24.12.2026)**: „bad: 0” z miasto_build sprawdza kursy linii i daty, NIE kierunek – po dołączeniu do Warszawy dni z mkuran.pl kursy M1, M2, 126
  od 2.01 były w przeciwnym kierunku (drugi plik numeruje kierunki odwrotnie, a kolei i metra `orient_dirs` nie poprawia). `merge_waw` ustala kierunek z par kolejnych przystanków
  pierwszego pliku. Plik gtfs.de (Hamburg, Kolonia) nie ma direction_id i podaje każdy tor jako osobny przystanek – S1 miała ~100 wierszy z powtórzeniami; `one_platform` w de_miasta.py
  (kierunek z kolejności stacji, jeden peron stacji na linię i kierunek). Test po każdym nowym źródle: `t/wstecz.py` (przebiegi wstecz – pojedyncze tylko na pętlach i dojazdach) i
  `t/powt.py` (zbędnie powtórzone przystanki; objazdy z innymi peronami dają część powtórzeń).
- **Gdańsk 6 – odnoga Chełm Witosa tylko w kierunku Jelitkowa (24.12.2026)**: trips.json ZTM nazywa poranny kurs Strzyża PKM → Chełm Witosa (3:52) „Zajezdnia Wrzeszcz – Chełm Witosa”, więc cały był wyjazdem
  z zajezdni i przy „Ukryj trasy kursów z/do zajezdni” znikał, a powrót Chełm Witosa → Jelitkowo (4:33, zwykły kurs) zostawał. `depot_short` w build.py: gdy z krańca zwykłe kursy tylko odjeżdżają, a dojeżdżają
  do niego tylko kursy z zajezdni (albo odwrotnie), dojazd jest zwykłym kursem skróconym (dziś: 6 i N0 – Węzeł Groddecka). Przystanek przy zajezdni ma wyjazdy i zjazdy – pomijany (12, Strzyża PKM).
  Test: `ZTRIPS=trips.json python3 t/miasto_build.py gda plik.zip` (bez ZTRIPS nie ma kursów zajezdniowych), t/odnoga6.js (H=1 – ukrywanie włączone, H=0 – wyłączone).
- **Znikające słupki – dwa słupki jednego przystanku pod rząd (24.12.2026)**: build_routes usuwał drugi słupek (na początku kursu – pierwszy), choć pojazd staje na obu i na obu można wsiąść (Gdańsk 168: Siedlce 05 i 06, 117: Oliwa 04 i 05;
  Gdańsk 5 % kursów, Wrocław 37 %, Bydgoszcz 43 %, Warszawa prawie każdy) – odjazdów z usuniętego słupka nie było na stronie. „bad: 0” tego nie wykrywał, bo liczył tylko kursy. Teraz zostają oba. Strona: endTw nie łączy słupków, gdy jeden kurs
  staje na obu; lista linii pokazuje oba; tablica liczy kurs raz i pomija przejazd na drugi słupek tego samego krańca; łączenie linii nie robi z tego przerwy. Test: t/slupki5.js (kopia strony), t/slupki6.py KATALOG (ile kursów).
- **Porównanie ze stroną ZTM Gdańsk kurs po kursie (24.12.2026, linie 3, 8, 210)**: t/ztmstrona.py (`pobierz`/`porownaj` – strony kursów ztm.gda.pl), t/ztmdni.py (każda data, 10 słupków), t/ztmekran.js (godziny z ekranu). Wykryte: trzy kursy
  linii 8 w soboty (Strzyża PKM → Oliwa → Jelitkowo, 2.01) mają w pliku ZTM zły `direction_id`, a `orient_dirs` ich nie poprawiał, bo z trasą podstawową mają wspólne tylko trzy ostatnie przystanki. Teraz także kurs z dwiema parami wspólnych
  przystanków w zgodnej kolejności, kończący na krańcu trasy podstawowej, a zaczynający poza nią (9 linii we wszystkich miastach). NIE rozszerzać na kursy bez wspólnego odcinka (dojazdy z zajezdni – zmieniało 136 linii).
  To NIE błędy strony: 1.01 linia 3 – plik GTFS ma układ jak 25.12 (część kursów do/z Nowego Portu), a strona ZTM jak w zwykłą niedzielę (rozbieżność u ZTM); 8 o 9:34 (sobota) kończy wg pliku na Jelitkowo 32, wg strony na 31; słupki wyjazdu
  z zajezdni inną ulicą nie mają u ZTM własnych tabliczek; po północy strona ZTM pisze raz „24:01”, raz „0:01”.
- **Okno wyboru miasta ucięte na dole na telefonie (25.12.2026)**: `max-height` (100dvh − pasek górny − 40 px) nie odejmowało dolnej nawigacji (60 px), a okno zaczynało się na pasku górnym – ostatnie miasta były pod nawigacją. Teraz do 760 px
  okno od `--top-h`+8 px, wysokość `100dvh − --top-h − 76px − safe-area` (jak `.depDlg`); w poziomie okno nie wchodzi na pasek górny. Każde nowe okno na telefonie: odjąć dolną nawigację. Test: t/cmtel.js (7 rozmiarów, każda zakładka kraju, „zakryte” puste).
- **NetworkMaker – płynność przy dużym projekcie (158 linii, 1485 przystanków; 25.12.2026, przyczyny)**: (1) długość każdej linii (`plen`) liczona od nowa przy każdym pytaniu o rodzaj linii – pamięć `_PLC`
  (WeakMap po tablicy punktów); (2) układ linii równoległych liczony w głównym wątku przy każdym rysowaniu – teraz `layCore` w wątku roboczym (tworzonym z `layCore.toString()` – funkcja musi być samowystarczalna),
  wynik w `LAY.m` wg treści i powiększenia, zlecany już na początku przybliżania (`layAhead`) i dla sąsiednich powiększeń w wolnej chwili; mały projekt (`est<5000`) – od razu, bez wątku; (3) tysiące obiektów Leafleta na przystanki –
  teraz jedna warstwa `FigL`; linie – `WLine` (rysowana tylko część w kadrze, upraszczanie `pxSimp` – bez niego malowanie było dwa razy droższe); symbole i nazwy z pamięci obrazków `SPRT` (`{i,w,h}`); (4) Leaflet rysował płótno po
  każdym kroku kółka i każdym przesunięciu – `NMCanvas` + `ZG`: w trakcie gestu obraz jest tylko skalowany, jedno rysowanie na końcu, a po małym przesunięciu żadnego; (5) lista linii i wyniki wyszukiwania przebudowywane w całości –
  teraz porównywane z poprzednią (`CARDS`), wyniki przystanków porcjami. Start 9 s → 0,4 s; przybliżenie (procesor 6× wolniejszy) z kilkudziesięciu sekund do ~0,3 s na najdłuższe przycięcie.
  Testy (serwer :8765, NODE_PATH, projekt z `python3 t/nm/projekt.py`): t/nm/plyn.js (płynność; O=wzorzec, CPU=6), dzial.js (podpowiedzi, okienka, rysunek zgodny z mapą, lista), edycja.js (nowa linia, przesuwanie, cofanie), zrzuty.js
  (porównanie wyglądu ze starą wersją: HTML=plik). PUŁAPKA: po zdjęciu ekranu logowania w teście mapa ma rozmiar 0×0 – wysłać `resize` (t/nm/wsp.js), inaczej pomiary nic nie znaczą. Menu „⋯” karty przy dole listy otwiera się w górę.
- **Przeładowanie strony bez pustego ekranu – migawka widoku (25.12.2026)**: `snapTake()` (na końcu strony, `<script id="snapS">`) przy opuszczaniu strony zapisuje płaski obraz ekranu (ramki, napisy, ikony z wyliczonym stylem – bez klas
  i id, więc nie miesza się ze skryptami strony) do sessionStorage `zi.snap`, a skrypt w `<head>` wstawia go jako `#snapH` od pierwszej klatki; znika w `bootEnd()` → `snapOff()` (przewinięcie i dotknięcie z czasu startu są przenoszone).
  Pierwsze otwarcie: `zi.snap0` w localStorage (lista linii w całości, inne widoki – tylko paski). Zarządzanie i okna konta – tylko paski (dane osób). PUŁAPKI: `all:initial` na elementach SVG zeruje kształt ścieżek (`d`); na starcie jasny motyw
  nie ma jeszcze `data-theme`; `#snapH *` musi mieć `pointer-events:none`. Test: t/przelad.js (różnica obrazu w każdej klatce przeładowania < 1 %; Y=700 – przewinięta strona).
- **Aktualizacja strony bez okienka** (`appVerCheck` + `updWhenIdle`): najnowsza wersja pobierana w tle; przeładowanie od razu, gdy strony nikt nie dotknął, po 15 s spokoju tylko w widokach, które po przeładowaniu są takie same, inaczej po 3 min
  schowania; nigdy przy otwartym narzędziu lub oknie. PUŁAPKA: okna `#accDlg/#persDlg/#alertDlg/#depDlg` są w dokumencie zawsze (atrybut `hidden`) – pytać o `!e.hidden`. Kafelki mapy (`zi-tiles-v1`) zostają – wcześniej aktualizacja je kasowała.
  sw.js: strona najpierw z sieci, ale najdłużej 1,5 s, potem kopia. Gest w Rozkładach: dane pobierane pod kółkiem, kółko się chowa, dopiero potem przeładowanie. Test: t/aktual.js (własny serwer z opóźnieniem), t/ptrupd.js.
- **Czcionki w repozytorium (`fonts/`)**: arkusz z fonts.googleapis.com wstrzymywał pierwszy obraz strony, a czcionki dochodziły po chwili (przeskok kroju przy każdym odświeżeniu). Pliki zmienne Roboto / Roboto Condensed, `font-display:fallback`,
  preload; w sw.js z pamięci urządzenia bez pytania serwera. Kroje bez zmian (0 różnic szerokości napisów).
- **Komunikaty wczytywania (`.loading`, `.ldSm`) pokazują się dopiero po 0,35 s** (`ldLate`) – przy szybkim wczytaniu nic nie miga.
- **PRZEGLĄD PŁYNNOŚCI CAŁEJ STRONY (25.12.2026) – przyczyny przycięć** (narzędzia: t/audyt/plynnosc.js – długie zadania w krokach, `VP=`, `O=`; t/audyt/profil.js – profil JS jednego kroku; t/audyt/slad.js – ślad przeglądarki):
  - `localeCompare` z opcjami w sortowaniu – zawsze wspólny `NUM_COL.compare` (deklarowany na początku głównego skryptu).
  - Wspólne przystanki par linii (kolory, grupy podobnych linii) liczone przez porównywanie zbiorów każdej pary – teraz przez spis „przystanek → linie” (`bigGroups`, `autoColors`; GZM 660 → 16 ms). Test zgodności ze starą wersją przy zmianie: te same grupy i kolory we wszystkich obszarach.
  - Własny podkład (kilka MB) wczytywany mimo działających kafelków – teraz `baseLazy` tylko przy tOSM albo braku kafelków.
  - Mapa: punkty wszystkich niewidocznych linii w DOM, nazwy i symbole liczone przy każdym otwarciu – punkty wpisuje dopiero `applyHL` zaznaczonej linii (`ptsStr`), nazwy i symbole w pamięci (`LBLC`), przygotowanie w wolnej chwili (`mapWarm`).
    Kto potrzebuje punktów niezaznaczonej linii, bierze je z `MAP.data`, nie z atrybutu `points`.
  - Rozkłady linii miasta (`packsPrefetch`) i dane mapy pobierane w tle po starcie i po zmianie miasta – bez „Trwa wczytywanie…” przy otwieraniu linii (nie przy oszczędzaniu danych, 2G, małej pamięci).
  - `topFit` mierzył pasek górny przy każdej zmianie sekcji i co 2,5 s – wynik pamiętany po podpisie (`fitSig`). Nowy element paska zmieniający szerokość musi wejść do `fitSig`. Test: t/audyt/pasek.js.
  - Sieć połączeń (`jpNet`) i lista odjazdów dużego przystanku – w kawałkach z oddaniem sterowania (`brk`, `yieldUI`).
  - Eksport (`buildSheet`): pomiar i zmiana wysokości wierszy na przemian = układ strony liczony dla każdego wiersza; teraz najpierw wszystkie pomiary, potem zmiany; mniejszy symbol linii bez szukania dokładnego kroju, gdy 11 px się nie mieści. Arkusze identyczne.
  - Tablica Kierunkowa: zgaszone diody (kilka tysięcy kółek) rysowane raz na rozmiar (`DBD_BG`).
- **NetworkMaker – kółko myszy** (`SW`): Leaflet robił osobną animację na każdy krok kółka, a w przerwach między nimi mapa rysowała się od nowa (na słabszym komputerze 4–5 razy w jednym obrocie). Teraz widok dogania cel w każdej klatce (`map._move` jak przy geście dwoma palcami),
  punkt pod kursorem stoi w miejscu, jedno rysowanie po zatrzymaniu; `map._stop` kończy przybliżanie (setView, przeciągnięcie). Test: P=projekt.json node t/nm/kolko.js. Zaznaczenie i ukrycie linii z listy – najpierw lista, mapa w następnej klatce (`laterDraw`; na mapie ZI `hlSoon`).
- **Mapa – nazwy krańców jedna na drugiej przy wielu zaznaczonych liniach** (cała kategoria): nazwa krańca była rysowana zawsze, także bez wolnego miejsca. Powyżej 6 linii – tylko, gdy jest miejsce (reszta po przybliżeniu); znaki linii krańca w kilku rzędach (do ~268 px). Panel wariantów ukryty powyżej 12 linii. Test: t/audyt/zazn.js.
- **Telefon – zakres tygodnia ucięty („2”, „27.1”)**: przyciski nad rozkładem miały stałą szerokość, a zwężały się daty. Teraz odwrotnie; w rozkładzie brygad tydzień i dzień w drugim rzędzie. Każdy nowy przycisk w `.lhead .tools` sprawdzić po zalogowaniu (gwiazdka) na 360 px.
- **Okna ucięte u dołu (Dodaj konto na tablecie 1000×600; 25.12.2026)**: każde okno liczyło wysokość samo (`100dvh − 40px`, `90vh`, `max-height:none`), niezależnie od miejsca, w którym się zaczyna (pod paskiem górnym). Teraz jedna reguła dla
  wszystkich: tło `.depDlg` zajmuje dokładnie widoczne miejsce (bez pasków i klawiatury ekranowej – `--kb` z visualViewport, bo klawiatura nie zmniejsza `100dvh`), a okno ma `max-height/max-width:100%` tego miejsca. `html.shW` (< 480 px wysokości) –
  okno na całą wysokość nad paskami; `#depDlg` jest w warstwie pod paskami, więc mieści się między nimi. Nowe okno: `.depDlg>.depBox` BEZ własnej wysokości w vh/dvh; część przewijana z `min-height`, przyciski poza nią. Dzieci `.depBody` w kolumnie
  flex ściskały się do 2 px (`flex-shrink:0`). Wybór miasta (`#cityMenu`) leży pod bocznym paskiem – na 768 px pasek zasłaniał lewą część okna. NetworkMaker: `.mbox{max-height:100%}` tła `.mback`.
  Test: t/oknaciete.js (38 okien i menu × 15 rozmiarów, `bad 0`; KB=300 – z klawiaturą, LANG_=de), t/nm/okna.js.
- **Dane logowania**: „Sposób logowania” przy lewej krawędzi (jak „Login”), wybór w tym samym wierszu po prawej – także na telefonie.
- **Hasła (Zarządzanie kontami → „Hasła”, `admPwDlg`; 25.12.2026)**: zasady w `cfg:mk.pw` {auth, on, min, mix, dig, spec} – wspólne dla wszystkich administratorów; `pwPol` jest w DWÓCH miejscach (index.html i proxy/worker.js – zmieniać oba),
  sprawdza strona (`pwRules`) i serwer (`pwOk`, błąd `weak` z aktualnymi zasadami). Nowe konta: `auth:'code'` = stały kod dostępu, `'pw'` = kod jednorazowy. Zmiana hasła: `accPwChange` (lista wymagań, „Wygeneruj hasło” – `pwGen`). Serwer bez nowego
  worker.js oddaje ustawienia bez `pw` → komunikat w oknie. Test: t/hasla.js (strona z prawdziwym workerem i atrapą KV; OLD=1 – stary serwer). PUŁAPKA testów: KV przyjmuje jeden zapis klucza na sekundę – między utworzeniem konta a logowaniem odczekać.
- **Przyciski okna poza widoczną częścią na niskim ekranie**: stopka okna (`.accRow.pwB`, ostatni `.accRow` z `.accBtn.pri` w `.admDlg`) jest przyklejona do dołu. PUŁAPKA: element `sticky` zatrzymuje się NAD dolnym `padding` przewijanego okna i zasłania
  treść – dolny odstęp musi być w samym wierszu przycisków, a `.depBody` ma `padding-bottom:0`. t/oknaciete.js sprawdza teraz także przewijanie w bok, ucięte napisy przycisków, równą krawędź tytułu i treści oraz widoczność przycisków stopki.
- **Tabela kont na tablecie (768–1100 px) bez statusu**: suma stałych szerokości kolumn większa niż tabela (`table-layout:fixed`) → kolumna bez szerokości dostaje 0 px. Do 1240 px konto i rola są pod imieniem i nazwiskiem. Nowa kolumna = przeliczyć sumę dla 768 i 1000 px.
- **Linie równoległe – nowy układ (25.12.2026; `parCore`, `parSync`, `updatePar`, `parAsk`, `parDraw`, `parNear`)** – linie jednej ulicy przylegają dokładnie (miejsce = kreska = `PAR_W` 5 px). Przyczyny nachodzenia
  w dawnym sposobie: (1) każda linia przesuwana i wygładzana osobno (inny narożnik i inne przejście na skrzyżowaniu niż u sąsiadki); (2) środek wiązki przeskakiwał przy każdym dołączeniu/odejściu linii; (3) punkty w jednostkach mapy
  (SVG liczy w float32) i zaokrąglane; (4) po geście zostawała geometria dla skali o 4 % innej; (5) odnogi w `#mapHL` 6 px na miejscu 5 px; (6) sąsiednie równoległe wiązki (dwie jezdnie, bliskie ulice) nic o sobie nie wiedziały;
  (7) kolejność w wiązce z `Array.sort` z porównaniem, które bywa cykliczne – inny wynik przy tych samych danych. Teraz: wspólny szkielet ulic → odcinki o stałym zestawie linii → kolejność (liczba wygranych porównań, `ordOf`) →
  przesuwana jest CAŁA wiązka, gładko i z odstępem od sąsiednich → dokładne równoległe ze wspólnymi narożnikami. Zasady:
  - Punkty w pikselach względem środka okna, `#mapLines`/`#mapLinesU` mają `transform` ze skalą; w trakcie gestu skalują się razem z kreskami (przyleganie w każdej klatce), po zatrzymaniu geometria dokładnie dla skali. NIE wracać do
    `vector-effect` i punktów w jednostkach mapy dla wiązki.
  - Duże zestawy (> `PAR_BIG` punktów – już od pierwszego rysowania; do wyniku zostają poprzednie linie i nazwy) i układ nowego poziomu powiększenia (`KL` w parCore) liczy wątek roboczy tworzony z `parCore.toString()` – funkcja musi być samowystarczalna. Test po geście musi poczekać na dokładną geometrię (`MAP.par.G.k` = unitsPerPx()).
  - Linie tego samego koloru w tym samym miejscu rysowane RAZ i tylko w oknie 2,2× widoku (`parStr`) – bez tego rastrowanie było 2,7× droższe niż dawniej. Dlatego element `<path data-id>` nie istnieje dla każdej linii – zaznaczone
    linie brać z `MAP.hl`/`MAP.par.C`, położenie narysowanej linii z `parNear`. Jedna zaznaczona linia – jak dotąd `#mapHL`.
  - Gdy tylko część kursów linii skręca, o jej miejscu decyduje dalszy wspólny przebieg (`side`) – inaczej linie przeplatały się wzdłuż całej ulicy (Krynica, kmZ6/kmZ3 173 px jedna na drugiej).
  - **Gęste węzły (20–30 linii: Rondo Kaponiera, centrum Krynicy) – przyczyny nachodzenia, które zostało:** ulice leżące bliżej siebie niż szerokość wiązki i skrzyżowania mniejsze niż wiązka nie mają jak się zmieścić, a kolejność linii liczona osobno
    dla każdego odcinka kazała im się krzyżować w każdym węźle. Teraz `simp` w parLayout składa na danym powiększeniu takie ulice w jedną (pętelka → punkt, krótki odcinek → węzeł, ulica równoległa → wspólna), a kolejność rozchodzi się od najgęstszego odcinka
    na sąsiednie. PUŁAPKI przy zmianach w `simp`: (1) składanie robi pozorne zawrotki, ale prawdziwe też istnieją (linia 11 na Źródlaną) – ciąć tylko, gdy prawdziwa trasa nie dochodzi do końca zawrotki (`real`), nigdy „wszystkie krótkie”; (2) przesunięcia
    kolejnych kroków się sumują i linia odjeżdża od swojej ulicy (Poznań 18 – ząb 80 px w bok przy rondzie) – granica `LM` liczona od PIERWOTNYCH położeń (`BX`), z bliska ścisła, z daleka luźniejsza; (3) kroki potrafią się zapętlić – limit kroków i punktów.
    Sama liczba nachodzących pikseli tych błędów nie pokazuje: patrzeć też na „brak” w t/rown.js i na zrzut telefonu (390 px) obu miejsc.
  - **Krótkie styki w środku skrzyżowania (Rondo Kaponiera) – przyczyny:** (1) końce kawałków linii pełnych wypadały kilka px obok skrzyżowania i dzieliły ulicę na odcinki po 3–9 px, na których linie nie mają gdzie zmienić miejsca – teraz końce bliżej niż
    8 miejsc dociągane do skrzyżowania (dotąd tylko odnogi wariantów), jeszcze raz po ostatnim złożeniu (`fin`); (2) odcinek dużo krótszy niż szerokość spotykających się na nim wiązek nie był składany przez granicę `LM` – dla takich (`ti`, `l<.4*th`) granica 1,6×;
    (3) zmiana miejsca łagodną krzywą = linie mijały się pod kilkoma stopniami i kilkanaście px leżały na sobie – teraz stały kąt 25°, początek przesunięty zależnie od miejsca linii (`LC`, `lane`); (4) linie, które muszą się przeciąć, przecinały się raz na jednym, raz
    na drugim końcu odcinka – teraz wszystkie na tym samym (`ordOf`, `pr`), a przy dużym węźle (> 30 par) tam, gdzie ulice odchodzą prostopadle; (5) kawałek linii kończący się na wprost dalszego ciągu tej samej linii zna go (`tk`) i trzyma to samo miejsce.
    Sprawdzone i odrzucone: węzły złożone z kilku skrzyżowań, rozsuwanie linii po narysowaniu (~450 ms na układ), kąt przecięcia jako reguła dla wszystkich węzłów (Gdańsk Brama Wyżynna 0 → 50 px). PUŁAPKA: czysty środek ronda potrafi oznaczać, że przecięcia
    przeniosły się na sąsiednie skrzyżowanie – patrzeć na „krzyzowanie” i na zrzut szerszy niż samo rondo.
  Wynik (10 zestawów × 4 przybliżenia): nachodzenie > 0,5 px 3,74 % → 1,2 % długości równoległej, przybliżanie z 33 liniami przy 4× wolniejszym procesorze 7,4 → 2,4 s pracy, długie zadania 52 → 2.
  Po składaniu węzłów: razem 1,4 % → 0,3 %; Krynica 982 → 130 px, Rondo Kaponiera 1300 → ok. 320 px (4 przybliżenia razem); zaznaczenie ronda przy 4× wolniejszym procesorze – najdłuższe przycięcie 530 → ok. 70 ms.
  Po poprawce krótkich styków: razem 0,32 % → 0,16 % (701 → 361 px), Rondo Kaponiera z bliska 85 → 10 px, płytkie przecięcia 1679 → 1137 px, „brak” 0, czas liczenia bez zmian.
  Test: t/rown.js (nachodzenie, szczeliny i „brak” – zgubione kawałki trasy, musi być 0; ONLY=, DPR=), t/zoom/zsel.js (zaznaczanie dużych zestawów, bez pustej klatki, bez wątku), t/linie.js (przystanek, klik linii, kurs, objazdy, kolej, motyw), t/zoom/zpar.js (klatki gestu, CPU=4), t/zoom/zflick.js (LN=2,6,11 – mignięcia z liniami), t/audyt/zazn.js, t/smoke.js.
- **Zmienna `W` ustawiona w powłoce** psuje testy, które biorą z niej szerokość okna (zcover, miasto_build) – nie eksportować.
- **PRZEGLĄD WIARYGODNOŚCI ROZKŁADÓW (25.12.2026) – zabezpieczenia, żeby błędne dane nie trafiały na stronę:**
  - `kontrola.py` – NIEZALEŻNE porównanie gotowych plików linii z plikami przewoźników (każda linia, data, przystanek i minuta; własny odczyt GTFS, nie funkcje z build.py), wołane w build.py przed zapisem („kontrola przed zapisem”).
    Miasto z > 2 % niezgodnych kursów w najbliższych 7 dniach zostaje z poprzednimi danymi, o ile są wyraźnie lepsze. Ręcznie: `python3 -I kontrola.py data KATALOG_GTFS gda=ztm: zkm=zkm:y byd=byd:b krk=krkA:KA,krkT:KT kolej=rail:kq`.
    PUŁAPKA: ten sam numer mogą mieć dwie linie (praski prom P2 i pociąg P2 koło Pilzna) – kursy bez żadnego wspólnego słupka to osobna linia, nie brak.
  - `zapas.py` – linie miasta, którego nie udało się ułożyć (wyjątek w bloku, brak pliku, odrzucone przez kontrolę: `padl(kto, warunek, e)`), przenoszone w całości z poprzedniego budowania. Każdy nowy blok miasta: `except Exception as e: padl(...)`,
    nigdy sam `print`. Bez pliku budowanie wstrzymują tylko ztm, zkm, rail, byd, ztrips.
  - `data/kontrola.json` + „Uwagi kontroli” w podsumowaniu przebiegu na GitHubie: różnice, miasta z poprzednich danych, linie, które zniknęły, zmiany na stronach przewoźników przepisywanych ręcznie (`zrodla_reczne.py`; po poprawieniu
    reczne/*.json: `python3 zrodla_reczne.py --zapisz`), koniec listy SCH_OFF i jej rozjazd między build.py a index.html.
  - `czy_budowac.py` – cogodzinna bramka: budowanie, gdy dane nie są z dzisiaj (po 5:00), brakowało źródła (co 3 h), jest nowy plik kolejowy albo MPK Nowy Sącz uruchomiło inny rozkład. Test: t/bramka.py.
  - Testy: `t/budowa.py ŹRÓDŁA KATALOG [--dzis=RRRRMMDDGGMM] [--miasta=…] [--bez=…] [--stare] [--zepsuj=…]` – całe budowanie bez sieci w kopii repozytorium (udawana data, brakujące/uszkodzone/przyszłe pliki, celowo zepsute miasto),
    t/tablica.js (tablica Odjazdów = pliki linii, wszystkie miasta), t/dst.js (dni zmiany czasu), t/wiaryg.js (ekrany, dymny). PUŁAPKA: nieznany kod miasta w `?miasto=` otwiera Gdańsk – test musi sprawdzić `city` (Haga to `haa`, Poznań `poz`).
- **Znalezione wtedy przyczyny (nie powtarzać)**:
  - MPK Nowy Sącz: opisy kursów w API („kursuje w piątki”, „od 1.09 do 30.06”, „nie kursuje 24.12”) były pomijane – linia 3 o 23:50 codziennie, 48 do Majdanu zimą. Teraz `ns_dni.py` na konkretnych datach; nierozpoznany opis = uwaga.
  - RAFATEX: 31.12 jak sobota, 4–5.01.2027 bez kursów szkolnych (reczne/km_dni.json).
  - Godzina na tablicach liczona od prawdziwej północy (`setHours(0,0,0,0)`) – w dniu zmiany czasu wszystko o 60 minut obok. Zawsze `mid0()`; dni dodawać `dAdd`, nie `+86400000`.
  - Budowanie po północy gubiło kursy poprzedniego dnia rozkładowego po 24:00 (nocne do ~5:00) – `zapas.wczoraj`; dzień budowania liczony w UTC – w update.yml `TZ: Europe/Warsaw`.
  - Linia okrężna wracająca na ten sam przystanek (122, 181, 21, 31, 111 w Krakowie…; 58 linii): `break` po pierwszym przejeździe – drugi odjazd nie istniał. Wspólna funkcja `depVisits` (tablice, strona przystanku) – nie pisać nowej pętli.
  - Przystanek „tylko dla wysiadających” (`pickup_type=1`) pokazywany jako odjazd (Flensburg RE7, 191–194, Brno N89, 64): `prof[pi][2]` = miejsca bez wsiadania; każde nowe miejsce liczące odjazdy musi je pominąć (także Połączenia: `nob`).
  - Połączenia tuż przed północą bez kursów zapisanych jako 0:xx następnego dnia – `jpNet` bierze też `[next,1440]`.
  - Wybór daty sięgał poza dane przewoźnika („nic nie jeździ”) – `IDX.dtEnd` i `winDays()`.
  - Brygady układane z osobno pobranych, innych plików niż rozkłady (Poznań 1 dzień, Warszawa do 1.01, numer „6/6/014”) – `brygady.py --gtfs` bierze pliki przygotowane przez build.py; gdy źródło zawiedzie, zostają poprzednie.
  - Nowy plik obowiązujący dopiero od przyszłej daty uzupełniany tylko dla trzech miast – `merge_prev` działa dla każdego źródła.
  - Pusta godzina w stop_times, archiwum uszkodzone w środku, strona błędu zamiast pliku – zatrzymywały całe budowanie; teraz `godziny()` i sprawdzenie archiwum w `fetch_src` (źródło zapasowe albo zachowana kopia).
- **NetworkMaker – schematy sieci, algorytm napisany od nowa (25.12.2026; `schCore` w networkmaker/index.html)**. Przyczyny dawnych błędów: każda linia rysowana z własnego przebiegu i dopiero potem dosuwana do sąsiednich, więc linie
  jednej ulicy rozjeżdżały się; „wyprostowanie” dotyczyło pojedynczych punktów (95 % długości linii tramwajowych Gdańska poza kierunkami co 45°, zygzaki w Śródmieściu); przystanki i nazwy bez związku z gotowym rysunkiem. Teraz kolejno:
  A – jedna sieć ulic z przebiegów wszystkich linii (wspólna ulica = jeden odcinek, linia = ciąg odcinków); B – korytarze między węzłami na siatce, tylko kierunki co 45°, poprawianie małymi przesunięciami; C – kolejność linii w korytarzu
  (najmniej przecięć, stały odstęp); D – pasy, łuki, przystanki jako belki na przecięciu z narysowanymi liniami, nazwy bez nakładania; E – numery linii. Styl „Mapa” pomija B (przebieg prawdziwy, węzły bliższe niż szerokość wiązki sklejone).
  Nie wracać do dosuwania linii po narysowaniu – odległości wynikają z korytarza. Rdzeń liczy w Workerze z `schCore.toString()` – musi być samowystarczalny (jak `layCore`), bez `//` w wierszach z dalszym kodem; wyniki w pamięci `SCHC`.
  PUŁAPKI: (1) przebieg linii zaczynający się za pierwszymi przystankami – kilka przystanków trafiało w jeden punkt i sklejało się w „A / B”; dojazd dorysowywany prosto, gdy przystanek > 90 m od przebiegu; (2) wszystkie przystanki w jednym
  punkcie – brak korytarzy (`return null`); (3) limit czasu układu (`D.budget`) obcięty za wcześnie zostawia nałożenia (158 linii: po 11 s – 62, po dojściu do końca, ok. 17 s, – 13); (4) `nearP` licząc odległość do całej linii zajmował połowę czasu –
  tylko odcinki przy przystanku; (5) szybkie przełączanie stylów – pokazywany tylko ostatnio zamówiony schemat (`SQ`); (6) podświetlenie linii – wnętrze belki ma klasę `.si`.
  Testy (serwer :8765, NODE_PATH, LIBS): `t/nm/sieci.py` (projekty z prawdziwych sieci), t/nm/schmiar.js (poprawność: `skos`, `brak`, `obce`, `wstecz` = 0; `obok` – pary linii tej samej ulicy rozdzielone pustym miejscem, pojedyncze to zwykle
  dwie jezdnie; HTML=stara wersja do porównania, MC=1), t/nm/schbrzeg.js (przypadki brzegowe, bez przeglądarki), t/nm/schokno.js (okno: postęp, style, przełączniki, zaznaczanie, pobieranie), t/nm/schemat.js + t/nm/schwyc.js (zrzuty).
  t/nm/projekt.py nadaje się tylko do pomiaru szybkości – kolejność przystanków jest tam złożona z kilku wariantów.
- **MPK Nowy Sącz – zapowiedziane zmiany, których serwis przewoźnika jeszcze nie ma** (`reczne/ns_zmiany.json`, `ns_dni.zmiany`; decyzja użytkownika 25.12.2026): od 1.01.2027 linie 19, 33, 39, 49 zlikwidowane (bez kursów),
  24, 34, 42, 46 ze starym rozkładem w ramce „Rozkład przewidywany – opublikowano do…” (`LINE_END`). Wpis działa tylko, dopóki w pobranym rozkładzie jest którakolwiek ze zlikwidowanych linii – po uruchomieniu nowego rozkładu wyłącza się sam,
  a uwagi kontroli przypominają, żeby go usunąć. Numery linii w komunikatach (`lines_in`): „linie komunikacyjne nr 19, 33…” i „l**inia 42**” (pogrubienie w środku wyrazu) były pomijane – komunikat nie trafiał do 4 z 8 linii. Test: t/nszm.js.
- **Kursy zajezdniowe – Gdańsk i Gdynia inaczej** (nie „ujednolicać” bez pytania użytkownika): Gdańsk – tramwaje z/do zajezdni mają numer zwykłej linii i są w pliku (pokazywane, przełącznik ukrywania), przejazdy autobusów z/do bazy ZTM oznacza
  `NON_PASSENGER` i nie ma ich w GTFS. Gdynia – kursy autobusów i trolejbusów do zajezdni jako osobne linie 700, 710, 740, 760, 770 („... – Grabówek SKM”), z normalnym wsiadaniem.
- **Gdynia – linie 700–770 pomijane od początku (25.12.2026)**: build.py odrzucał linie o nazwie „...” z dopiskiem „depot runs”, choć można do nich wsiąść (205 kursów w dzień roboczy); porównania sprawdzały tylko linie obecne na stronie.
  Teraz zwykłe linie (`ZKM_ZJ`; kategoria i widok trasy – „linie zbiorcze” niżej; jeden kierunek – wspólny kraniec, kilkanaście początków, więc bez `fix_dirs`). ZASADA: linię z pliku pomijać tylko, gdy nie można do niej wsiąść; po budowaniu
  przejrzeć `pominiete_linie` w data/kontrola.json. Test: t/l700.js.
- **Beliansky Expres (Muszyna – Poprad-Tatry, 25.12.2026)**: linia M7 w pliku Kolei Małopolskich (`KML_M7` w KR_LINES, id `kBE`, tylko obszar `km`) – pociąg był w pliku, ale pomijany, bo `KR_LINES` to lista wpisana ręcznie; nowa linia Krynicy/Nowego Sącza
  = wpis w `KR_LINES` + `kml_line` + stacje spoza `NS_BOX` w `kr_allowed`. Sezonowy (soboty i niedziele): poza sezonem nie ma go w pliku i znika ze strony – to prawidłowe. Przebieg: `is_coarse` (mediana odcinka > 120 m) uznaje za szkic także prawdziwe przebiegi
  kolei poza miastem; gdy `kolej_tory.snap` nie policzy torów, zostawały proste między stacjami – teraz zostaje przebieg przewoźnika (`krok` w `_rail`). Nazwa słowna kolei (> 5 znaków) = klasa `wide` (`.chip.rail.wide`, `badge`) – małe znaki kolei mają stałą
  szerokość i nazwa była ucięta. Test: t/beliansky.js (`ucięte` = 0), t/budowa.py + t/tablica.js A=km.
- **Praga i Łódź – linie pomijane przez regułę „po numerze” (25.12.2026)**: Praga odrzucała wszystkie linie podmiejskie (300–730, 951–963) i pociągi R/T, także zatrzymujące się w mieście. Teraz `prg_linie`: każda linia PID, która staje w Pradze
  (`zone_region_type` = 1) – autobusy w sekcji „Linie regionalne”, 95x/96x w nocnych, pociągi w kolei; bez linii regionu, które do Pragi nie wjeżdżają (ok. 400: Benešov, Kolín, Klatovy…). Przystanki poza miastem mają obszar `prgx` (jak `krkx`) –
  mapa miasta ma dawny zasięg; każde miejsce porównujące obszar przystanku z `city` ma brać `gdCityAreas`/`dtAreasOut`. Dwie różne linie S2, S9, S10 (np. Praga – Kolín i Tábor – Č. Budějovice) były zlane w jedną – druga ma własne id (`PRG_DUP`).
  Łódź: `R…` (R11, R16, R22, R24, R26) to zwykłe kursy z wsiadaniem i kierunkiem – pokazywane w „Linie zastępcze i specjalne”; pomijane tylko kursy z kierunkiem „PRZEWÓZ PRACOWNIKÓW” (P1, P2, P4, P7, oP6). ZASADA: o pominięciu decyduje treść
  pliku (kierunek, wsiadanie), nie wzór numeru. Test: t/podmiejskie.js, `W=1 python3 t/miasto_build.py prg|ldz plik.zip`.
- **„Opcje łączeń” (`#combo`, wymaganie 26.12.2026)**: przycisk w TYM SAMYM wierszu co nagłówek „Łączenia linii”, przy PRAWEJ krawędzi sekcji (wcześniejsze „lewa” było pomyłką użytkownika) – na telefonie na wysokości nagłówka,
  na komputerze w prawym górnym rogu sekcji, łączenia obok od góry. NIE przenosić do osobnego wiersza. Szara ramka selektorem z id (`html.flat` zeruje ramki `.btn`). Na 360 px dłuższy napis (de, nl) łamie się w przycisku
  (kolumna `minmax(0,1fr)`, miękki dywiz w i18n_src.py). Test: t/cobtn.js (4 szerokości, motywy, pl/de/nl/no, przycisk wyłączony w komponentach).
- **Mapa – kropki przystanków przeskakiwały w kwadraty (25.12.2026, przyczyna)**: kropki i symbole to były dwa osobne rysunki zamieniane jednym progiem (`SYM_K1`) dopiero w renderLabels, czyli po zatrzymaniu gestu (w drugą stronę kwadraty zostawały
  pełnej wielkości do końca oddalania). Teraz wygląd zależy wprost od skali w każdej klatce (`farT`, od `SYM_K0` do `SYM_K1`): kropka rośnie, rogi się wyostrzają, wchodzi ikona, znaki kilku
  rodzajów rozchodzą się z jednego punktu. Rysuje `scDraw` (niżej).
  Test: t/zoom/zkw.js [mobile] (C=miasto, ROT=kąt; PNGJS=ścieżka) – `skok_px` < 1, `puste` 0, różnica przy zamianie ≈ 0, dotknięcie kwadratu w połowie przejścia.
- **Mapa klatkowała przy przybliżaniu i oddalaniu (25.12.2026) – przyczyny** (telefon, procesor 4× wolniejszy: 75–145 → 17–20 ms na klatkę, najdłuższa klatka 250–550 → 50–100 ms):
  - Reguły CSS z `:has()` na przodkach mapy (`html:has(#mapModal.run)`, `#mapModal:has(#mapPop)`): KAŻDY dodany albo usunięty element mapy (kafelek, symbol, linia) przeliczał styl całej strony (765 elementów). Teraz klasy ustawiane w JS: `html.mapRun`
    (`mapRunCls`), `#mapModal.popOn`. NIE pisać `:has()` na `html`, `body`, `#mapModal`, `.mapArea`. Test: t/zoom/zhas.js (każda zmiana w mapie ≤ 40 elementów).
  - Każdy przystanek i nazwa jako elementy SVG (tworzenie setek elementów i obrazków PNG po geście, rastrowanie w trakcie) i kropki jako `<marker>` (malowanie ~60 ms na klatkę w Warszawie). Teraz jedno płótno `#mapStops` między kafelkami a SVG
    (`SC`, `scDraw`): symbol każdego rodzaju to jeden obrazek kopiowany w miejsca przystanków, nazwa – obrazek z pamięci; rysowane w każdej klatce, także w spoczynku – nic nie jest podmieniane, więc nic nie miga. Kliknięcie i kursor: `scHit`;
    testy i inne miejsca pytające „co widać”: `scList()` (elementów `.mss`, `.symL` już nie ma). Przy zaznaczonych liniach przystanki i nazwy dalej w `#mapLabels`, płótno puste. Zakaz rysowania na płótnie co klatkę dotyczy podkładu i kafelków.
  - Bez karty graficznej całe płótno jest kopiowane do kompozytora co klatkę („Commit” 20–36 ms przy gęstości 3): gdy klatki gestu są wolniejsze niż 24 ms (`SC.slow`), w trakcie ruchu płótno ma gęstość 1,5 (`SC.q`), po zatrzymaniu pełną.
  - Nazwy rysowane drugi raz w środku gestu przez kontrolę z applyVB (`MAP.lvt`) – kasowana w previewVB; bez zaznaczonych linii pełne rysowanie przy zmianie skali > 4× niepotrzebne.
  Test: t/zoom/zfps.js (CPU=4, S=nic,przystanek,linia,tramwaje,pojazdy, V=tel|kom, C=miasto; mierzyć OSOBNO, nie obok innych testów – wyniki potrafią się podwoić), t/zoom/zstops.js (działanie), zkw, zflick, zalign.
- **Mapa z pojazdami klatkowała, a symbole pojazdów przeskakiwały (25.12.2026) – przyczyny** (telefon, 258 pojazdów, procesor 4× wolniejszy: najdłuższa klatka 133–167 → 50–67 ms, praca na klatkę 37 → 26–30 ms):
  - Każdy pojazd był grupą kilkunastu elementów SVG z tekstem składanym i skalowanym w każdej klatce (układ + styl + malowanie). Teraz moduł `VH`: pojazdy rysowane na płótnie przystanków (`scDraw` → `vhPaint`); własne płótno `#mapVehC` tylko
    przy zaznaczonych liniach (`VH.in1` = false) – drugie płótno to drugie kopiowanie całego ekranu w każdej klatce („Commit” 12 → 18 ms). Elementów `#mapVehs`, `VEH.dom`, `#mapVehKeep` nie ma; „co widać” i klik – `vhList()`, `vehHits`.
  - Skalowanie gotowych obrazków (`drawImage` w innym rozmiarze) jest przy rysowaniu bez karty graficznej wielokrotnie droższe niż kopiowanie w całe piksele (260 pojazdów: 44 a 17 ms na klatkę). Obrazki wspólne dla koloru i rodzaju (strzałki co 5°) zawsze
    w całych pikselach; w ruchu rysowane od nowa dopiero, gdy symbol urośnie o ponad pół piksela (`VH.GS`).
  - Skoki wyglądu na dwóch progach (kropka → symbol, przy .03 numer nagle mniejszy i odsunięty): wszystkie wymiary z jednej ciągłej funkcji skali `vhGeo` (`VK0…VKC`). Nowy element symbolu – tylko przez `vhGeo`, bez progów. Stany końcowe jak dotąd.
  Test: t/zoom/zpoj.js (V=tel|kom: ciągłość wymiarów i obrazu, położenie, obrót, klik, skupisko, kurs, zaznaczona linia, opóźnienia, wygaszanie), t/zoom/ztick.js (włączenie i odświeżanie co 10 s), zfps (S=pojazdy; starą i nową wersję mierzyć na przemian),
  zflick z VE=1. PUŁAPKA testu: nagranie ekranu oddaje czasem klatki w złej kolejności – pozorne mignięcia A→B→A; układać po czasie.
- **Źródła danych na mapie pod jednym szarym przyciskiem (wymaganie 26.12.2026)**: `#mapSrcB` w prawym dolnym rogu mapy (telefon: nad paskiem „Linie”, w widoku kursu nad panelem trasy – `--rpB` z `sheet`), okienko `#mapSrc`: skąd są położenia pojazdów
  (`#vehEst`, tylko gdy są szacowane) i czyj jest podkład (`#mapAttr`). Zastępuje niebieski pasek nad mapą i podpis na mapie – nie przywracać; przycisk ma pozostać szary, mały, na wpół przezroczysty. Przycisku nie usuwać ani nie ukrywać: OpenStreetMap
  i CARTO wymagają podania autorów, a wytyczne OSM dopuszczają zwinięcie podpisu właśnie pod „(i)” w rogu mapy. Przyczyna przy okazji: w widoku kursu na komputerze trzy kropki nachodziły na
  pole wyszukiwania – `.themebar{margin-left:0}` liczy na widoki mapy obok, a te są wtedy ukryte (`html.mapRun` → `auto`). Test: t/zrodla.js (V=tel|kom, C=, TH=dark, LANG_=de SZ=360).
- **To samo „i” na każdej mapie (26.12.2026)**: jeden przycisk `.srcB` z okienkiem `.srcP` tuż za nim (`srcBtn`, `srcShow`, `srcTx`/`srcPut` – treść podpisu tylko tam): Mapa, Połączenia (`#jpSrcB`), mKomputer (`.mkMap`), okienko kursu w Zarządzaniu (`.admMap`);
  NetworkMaker – pole podpisu Leafleta przeniesione do okienka (`.srcW`), schemat w stylu „Mapa” – `#siw`, narzędzie przystanków Krynicy. Napis zostaje tylko na pobranym SVG i wydruku schematu (`.attr`) – tam nie ma czego rozwinąć, a licencja wymaga podania autorów.
  Przyczyny przy okazji: Połączenia przy ortofotomapie i tOSM podpisywały podkład jako CARTO (stały tekst); `${…}` wstawione w zwykły napis `'…'` wewnątrz szablonu nie jest wykonywane, a `node --check` tego nie widzi. Test: t/zrodla2.js (VP=, TH=, LANG_=), t/nm/zrodla.js.
- **Wydruk rozkładu – „NaN” zamiast minut** (drugi z dwóch słupków pod rząd, np. N1, N6, 124 – Grudziądzka): przystanek bez odjazdów w wybranym tygodniu dostawał trasę podstawową, na której go nie ma. Teraz `lineSheet` bierze pierwszy przebieg z tym przystankiem.
- **Przebudowa 25.12.2026 policzyła dane dobrze, ale nic nie opublikowała**: `reczne/dopasowanie_cache.json` (przebiegi dopasowane do ulic) przekroczył 100 MB – GitHub odrzuca wtedy cały zapis, także rozkłady. Plik rósł od dawna
  (99 MB przed liniami podmiejskimi Pragi). Teraz przebiegi zapisane różnicowo (`pack`/`unpack` w dopasuj.py, bez strat, 99 → 24 MB, jeden wpis w wierszu), powyżej `CACHE_MAX` zostają tylko używane, a w update.yml plik > 95 MB
  zostaje w poprzedniej wersji i nie blokuje reszty. Po przebudowie sprawdzać wynik całego przebiegu (krok „Zapisz zmiany”), nie tylko log budowania. Test: t/dopas.py.
- **Dwie przebudowy z tych samych plików dawały różne dane (25.12.2026)**: kolejność zbiorów (`set`) w Pythonie jest losowa przy każdym uruchomieniu – przy remisie zmieniał się peron stacji (11 linii kolejowych), kolejność przebiegów i częstotliwość (`pk`, `fh`, `avg`)
  ok. 300 linii. Teraz `PYTHONHASHSEED: '0'` w update.yml i jawny remis w wyborze peronu. Test: dwa razy `PYTHONHASHSEED=0 t/budowa.py` na osobnych kopiach – pliki data/ identyczne.
- **Pociągi z numerem peronu innego pociągu (25.12.2026)**: rozkład linii ma jeden wiersz na stację, a jego słupek to NAJCZĘSTSZY peron linii w tym kierunku – tablice i strona przystanku pokazywały go przy każdym pociągu (2233 z 71 921 postojów
  źle, Poznań Główny 347 z 465). `kontrola.py` porównywała same stacje, więc tego nie widziała. Teraz `prof[pi][3]` = {miejsce w kursie: numer peronu}, gdy pociąg staje na innym peronie niż w wierszu; strona: `pidAt(d,pi,j)` (słupek tego
  kursu), `tids`/`sidT` (kurs z peronami do wyświetlania), `railNum` („peron 4 / 6” na trasie linii – wszystkie perony z wybranego tygodnia). NIE brać peronu z `d.stops[ps[j]]` ani zakładać, że `prof` ma 3 pola; sam inny peron to nie inny
  rozkład (`planId` go pomija – inaczej powstawałyby dodatkowe kolumny dni). Kontrola porównuje także perony. Test: t/peron.py (dane = plik, „inny peron” 0), t/perony.js (strona).
- **Linia wspólna dwóch przewoźników (171: ZTM Gdańsk + ZKM Gdynia, 25.12.2026)**: każdy podaje w swoim pliku tylko SWOJE kursy, a build.py pomijał linię w pliku ZKM, bo „jest już u ZTM” – brakowało 27 z 77 kursów w dzień roboczy. Teraz `wspolne.py`
  dopisuje kursy drugiego przewoźnika do pliku pierwszego (te same słupki po nazwie i numerze, kierunek z kolejności przystanków, tylko dni z pliku pierwszego). ZASADA: linii obecnej w dwóch plikach nie pomijać bez porównania kursów; `pominiete_linie`
  w data/kontrola.json pokazuje 171 przy ZKM nadal (kontrola liczy ją przy ZTM). Test: `python3 -I t/wspolne.py ztm.zip zkm.zip data` („bad 0”).
- **Gdynia 700–770: linie zbiorcze – trasa osobno z każdego początku (25.12.2026)**: kursy z 2–21 krańców do jednego celu złożone w jedną listę dawały do 104 wierszy z wcięciami i litery a–s bez znaczenia. Teraz `isFan`/`fanSplit`/`fanOf`: widok linii = lista
  początków rozwijana do samej trasy (`fanList`), rozkład przystanku = kolumna „Trasa” z wyborem początku (`fanAt`, wybór w `FAN`), mapa = lista początków zamiast liter (`fanMap`, warianty 'fa' i 'f<n>' w `varOfLine`), wydruk – trasa z wybranego początku.
  Godziny i dane bez zmian (rozkład przystanku dalej ma wszystkie odjazdy). Linie 7xx NIGDY kolorowe (wymaganie użytkownika 26.12.2026; kursy z wielu początków dawały razem częstotliwość ≤ 15 min i kolor 710 i 770) – `f=False` w build.py i w nightTrams na stronie; test: t/kolor7xx.js. Dwa słupki początku pod rząd to ta sama trasa; ten sam początek, inna droga = „(przez …)”. Kategoria (Autobusy / Trolejbusy) z `route_type` pliku ZKM: trolejbusowe 710 i 723, reszta autobusy. Test: t/zbiorcze.js (także LANG_=de), t/mapboth.js (musi mieć `n` > 0).
- **Ostrawa – gorszy rozkład ze źródła zapasowego (25.12.2026, 22:37)**: serwer DPO chwilowo nie odpowiadał, a `fetch_src` brał plik zapasowy (CIS JŘ) przed zachowaną kopią pliku DPO – na stronę trafił rozkład bez dni świątecznych 28–31.12
  i z podwójnymi kursami (linia 107: 148 zamiast 75). Teraz `KOPIA_NAJPIERW`: kopia pliku przewoźnika (do 14 dni) przed zapasem. Kontrola pokazywała „0 z 0”, bo w zapasie linia 1 ma numer 915001 (`numer` w kontrola.py) – zgodność z plikiem
  zapasowym NIE znaczy, że plik jest dobry: nowe źródło zapasowe porównać z plikiem przewoźnika dzień po dniu. 
  Druga część (22:23): przy kolejnym budowaniu w pamięci była już tylko kopia zapasu, a sam brak znacznika „.zapas” uznawał starą kopię za dobrą. Teraz kopia z pliku przewoźnika ma znacznik `.wlasny`, a gdy takiej nie ma, zostają
  linie już opublikowane, jeśli pochodzą z pliku przewoźnika i obejmują tydzień (`opublikowane_dobre`); zapas tylko w ostateczności. Przyczyna błędu głównego źródła jest wypisywana w dzienniku także wtedy, gdy zadziała zapas.
  Test: t/kopia_zrodla.py, t/budowa.py z `--miasta=ost --bez=ost` i dowolnym ost_alt.zip (linie Ostrawy bez zmian).
- **Tygodnie i kolumny (25.12.2026, wymagania użytkownika)**: (1) każde wejście w linię = bieżący tydzień (`route.wk` w route0) – `WEEK` było wspólne dla wszystkich linii i zostawało z poprzedniej; zostaje tylko przy zmianie przystanku i kierunku tej samej linii;
  (2) tydzień, którego przewoźnik nie opublikował w całości, nie jest pokazywany (`est` w wkSpan; Gdańsk 4–10.01: plik do piątku) – dni przewidywane widać tylko w bieżącym tygodniu i na liniach 24, 34, 42, 46 MPK Nowy Sącz (decyzja użytkownika);
  (3) kolumny (dni szczególne) z rozkładu całej trasy POKAZYWANEGO kierunku, nie obu: K7 z Krynicy miała żółtą kolumnę 25–26.12 z tymi samymi godzinami, bo w przeciwną stronę nie jechał jeden pociąg (30657 Tarnów – Muszyna).
  Test: t/tydzien.js, t/slupki4.js (napisany od nowa – wołał usuniętą funkcję), t/tygdt.js (oba kierunki razem i osobno, „przewidywany” po bieżącym tygodniu = błąd).
- **Zamknięcie kursu na mapie bez animacji (26.12.2026)**: `runExit` ustawiał dawny widok od razu (`MAP.vb=b.vb`) i usuwał panel, choć otwarcie było animowane (`mapFly`, `.rpIn`). Teraz odwrotność otwarcia dla każdej drogi zamknięcia (puste miejsce, strzałka,
  cofanie): `runPanelOut` (panel bez id zsuwa się, `.rpOut`), `mapKeepView` + `mapFly` do dawnego widoku, tablica przystanku po dojechaniu; pojazdy od razu z listy zapamiętanej w `VEH.back.list` (wcześniej mapa była pusta do pobrania położeń).
  Panel ściągnięty palcem – `runExit(false,true)`, mapa zostaje w miejscu. PUŁAPKA: tuż po zmianie układu `mapSvgWH` pamięta dawny rozmiar mapy i applyVB dopasowuje widok do niego (skok skali 7 %) – `mapKeepView` unieważnia pamięć (`_whG++`).
  Test: t/runzam.js (VP=, S=) – `zmiana1` [1,0], `powrot` 0, `powrot_sk` 1, `zostal` 0.
- **Odjazdy – za długie kierunki przewijały się każdy w innym momencie (26.12.2026)**: każdy miał własny czas animacji (z długości), a odświeżenie tablicy zaczynało ruch od początku. Teraz `depSlide` (na końcu depLayout), wymaganie użytkownika:
  jedno tempo (px/s) dla wszystkich, przesunięcie = min(przesunięcie najdłuższego, własny koniec) – krótszy czeka na końcu, aż najdłuższy cofnie się do tego samego miejsca, dalej wracają razem. NIE wspólny czas z różnym tempem (pierwsza wersja –
  odrzucona). Miejsce ruchu zachowane w `DEP.mq` przy odświeżeniu, zmianie odjazdów i rozmiaru; od nowa tylko przy innym przystanku. Test: t/kierunki.js (`odchył`, `tempo`, `skok` ≈ 0; V=1 – położenia w px).
- **Ruch na stronie – jedne zasady (26.12.2026)** (blok CSS „RUCH – jedne zasady dla całej strony”, funkcje przed `route()`; zastępuje wcześniejsze uwagi o `pgIn`, `fdIn` i czasach przejść): wejście 0,16–0,28 s, wyjście 0,11–0,13 s, tylko `opacity`/`translate`/
  `transform`; element znikający nie przyjmuje dotknięć (`pointer-events:none`). Nowe elementy tylko tymi drogami: zmiana sekcji albo strony – `vtRun(fn,{ok,cap})` (poprzedni obraz stoi, aż nowy widok jest gotowy; z innej sekcji do Rozkładów – `ttGo`), widok mapy –
  `mapGo` (nigdy `MAP.vb=…;applyVB()` po dotknięciu), element usuwany – `moLeave`, okno dodane do `<body>` – samo schodzi przez `#moOut`, element z `hidden` – `transition:display … allow-discrete`, treść podmieniona w miejscu – `moSwap`.
  Przyczyny usterek, które z tego wynikły: (1) biały ekran ~180 ms przy powrocie do Rozkładów (`ovl` zdejmowane z opóźnieniem) i zgubione przewinięcie listy – `ttShow`, `TT_SC`, `PG_SC`; (2) dwa przenikania naraz (sekcja + strona); (3) okna i menu znikały bez animacji;
  (4) w trakcie przejścia przeglądarka kieruje dotknięcia w `<html>` – drugi szybko dotknięty przycisk paska nie działał (nasłuch `click` przy `vtRun`); (5) menu ⋮ z `translate` przy zamykaniu zmieniało układ odniesienia panelu ustawień (`fixed` w środku) i panel się kurczył;
  (6) po wyprostowaniu obróconej mapy zapamiętany rozmiar był jeszcze dawny – „cały widok” o 24 % za szeroki (`_whG++` w setMapRot); (7) śledzony pojazd – mapa co 5 s przeskakiwała, teraz sunie z nim.
  `fitSig` (pasek górny) nie może zależeć od klas ruchu (`vtNav`, `toMap`, `navGo`, `ovl`). NetworkMaker: te same czasy, `nmOut` (kopia zamykanego okna `.nmGone`; dla kodu okno znika od razu).
  Test: t/klatki.js + t/klatki.py (klatki ~30 przejść na arkuszach – OBEJRZEĆ), t/ruch.js (VP=, RM=1 – ograniczenie ruchu), t/nm/ruch.js, t/audyt/plynnosc.js (osobno).
- **Zmiana miasta = strona od początku (wymaganie 26.12.2026)**: wybór w menu miast (`cityPick`) zamyka okna i sekcje, otwiera Rozkłady i zwija całą historię (`navReset`; strzałka przy logo nieaktywna). Wyjątek – „Tak” w komunikacie Odjazdów o innym mieście: zostają Odjazdy, historia też wyzerowana
  (`setCity`; tak samo ustawienia Odjazdów i automatyczne dopasowanie). To samo miasto wybrane jeszcze raz – tylko zamknięcie okna. PUŁAPKI: okno wyboru miasta ma własny krok historii – cofnięty osobno wracał do adresu linii poprzedniego miasta (`OVL.quiet`, jedno wspólne zwinięcie);
  `NAV_UNW_H` pomija tylko zmianę adresu z tego zwijania (jako zwykły znacznik połykał pierwsze przejście do linii); `railGo('tt')` nie dopisuje kroku dla adresu sekcji. Test: t/miastohist.js (S=, VP=) – `bad 0`.
- **Lista przystanków śledzonego pojazdu (wymaganie 26.12.2026)**: najwyżej JEDEN miniony przystanek, lista zaczyna się od niego, a rozwinięcie panelu odsłania kolejne. Wcześniejsze wiersze są w liście ukryte (`hidden`) – nie usuwać, od nich zależy miejsce przystanków objazdu (`dtRun`). Przewinięta lista: po minięciu
  przystanku ten sam wiersz zostaje w tym samym miejscu – położenia liczyć względem listy (`offsetTop` względem `ul`), bo uchwyt panelu (`.shGrab`) wraca do panelu dopiero po chwili. Kurs po czasie = ostatni przystanek, nie cała trasa od początku. Dotknięty przystanek – przelot i koniec śledzenia. Test: t/trasa.js (VP=).
- **Rozkłady – bez nagłówka „Rozkłady jazdy w …”** (wymaganie 26.12.2026): lista linii zaczyna się od pierwszej sekcji (`#board:first-child>.section.first` bez górnego odstępu), nazwa miasta tylko przy logo; dla czytników ekranu `aria-label` na `#board`
  (z niego korzysta też t/miastohist.js). Nie przywracać tytułu. Test: t/cobtn.js, t/miastohist.js.
- **Strzałka kierunku przy położeniu działała wolno (26.12.2026, przyczyny)**: (1) `transition:transform .15s` zaczynana od nowa przy każdym odczycie kompasu (60/s) – strzałka stale ~170 ms za telefonem; (2) zmiany < 2° pomijane – ruch skokami;
  (3) dwa wzory na kierunek z granicą 60° pochylenia – skok o ponad 20°, gdy telefon był też przechylony w bok. Teraz `meTurn` (klatki, wygładzanie zależne od wielkości ruchu: 25–160 ms) i jeden wzór w `meOri` z płynnym przejściem płasko → pionowo.
  ZASADA: wartości przychodzącej z czujnika nie animować przez `transition` w CSS. Test: t/kompas.js (`opozn_ms` ≲ 40, `ustal_ms` < 100, `drzenie` < 1, `przechyl` < 2; CPU=4), t/heading.js.
- **NetworkMaker – trasy po zamkniętych odcinkach (26.12.2026) – przyczyny** (czekanie po kliknięciu, trasa omijająca zamkniętą drogę): (1) sieć dróg pobierana dopiero po włączeniu, a graf budowany w głównym wątku (1,6 s zacięcia przy pierwszym
  odcinku); (2) zamknięta droga kosztowała ×1,6, więc wygrywał objazd, a punkt trafiał w najbliższy WĘZEŁ (co 45 m), często na innej drodze; (3) kliknięcia w trakcie liczenia przepadały; (4) nic nie pokazywało wyniku przed kliknięciem;
  (5) przy wyłączonym przyciąganiu przełącznik nic nie robił. Teraz `roadCore` (wątek, z `toString()` – samowystarczalna, bez `//` w kodzie): punkt dokładnie NA drodze, trasa w kilka ms, podgląd pod kursorem (`rpAsk`, `rpGo`) = to, co doda kliknięcie,
  także przy przeciąganiu punktu; kliknięcia w kolejce (`DQ`). Overpass (`closedRoute`) tylko poza miastem albo bez pliku data/nm/roads_*.json; bez obu – OSRM z uwagą. PUŁAPKA: `mousemove` mapy Leafleta gubi nad płótnem ostatni ruch
  (podgląd krok za kursorem) – słuchać `mousemove` kontenera mapy. Mapa leży też POD panelem bocznym – punkty testu liczyć od lewej krawędzi `#side`. Test: t/nm/zamkn.js (CPU=4, VP=, BEZ=1 – bez pliku sieci).
- **NetworkMaker – kształt pętli ulicznych na schematach (26.12.2026; `LOOP`, `loopE` w `schCore`)**: Brzeźno wychodziło jako wąski pasek, Nowy Port rozciągnięty. Przyczyna: układ (etap B) oceniał tylko długości odcinków i liczbę załamań, a kształtu pętli
  nikt nie sprawdzał. Teraz pętle to najmniejsze pola sieci ulic, a w koszcie jest różnica między pętlą na mapie i na rysunku (po dopasowaniu położenia i wielkości, 0 = ten sam kształt). Tylko schematy, nie styl „Mapa”. PUŁAPKI:
  (1) sam kształt nie zależy od wielkości – pętla rosła nawet do 2,4 potrzebnego obwodu kosztem sąsiednich odcinków, stąd granica 1,6; (2) waga pętli bez droższego odstępu (`LENW`) ściska przystanki obok; (3) w bardzo gęstej sieci (`GST` → 0,
  158 linii) obie te reguły wymuszają nałożenia, więc tam słabną, a po układzie są rundy naprawy z osłabioną wagą pętli przy nałożeniu; (4) `dropB` przy łączeniu kawałków musi przenieść ciągłość linii (`cont`) – bez tego dziwny zygzak linii 7 przy Węźle Kliniczna;
  (5) droższe załamania z powrotem spłaszczają pętle, a koszt ścisku rosnący z jego wielkością daje 27 nałożeń zamiast 10 (158 linii) – sprawdzone i odrzucone.
  Znane ograniczenie: przy 80 liniach naraz przystanki Okopowa – Żabi Kruk – Chmielna są bardzo blisko siebie (`wstecz` 3 w schmiar.js).
  Średnia odchyłka kształtu w 9 sieciach .28 → .11 (tramwaje Gdańska .35 → .08), nałożeń i czasu nie przybyło. Test: t/nm/petle.js, potem schmiar.js i schbrzeg.js (progi – punkt niżej).
- **NetworkMaker – schematy możliwie proste (26.12.2026; wymaganie użytkownika: „możliwie prosty, ale przejrzysty”, pętla może być przekrzywionym kwadratem albo prostokątem)**. Pętla ma mieć tyle rogów co na mapie (3–4, `LOOP[k].n`), bez wklęsłych;
  figura może być obrócona względem mapy do pół radiana bez kosztu (`ROT`). Przyczyny dawnych zygzaków i wielokątów: (1) kształt pętli porównywany bez obrotu, a rogi nic nie kosztowały – ukośna ulica wychodziła schodkami; (2) poprawianie po jednym
  węźle utyka: żeby pętla stała się prostokątem, trzeba przesunąć kilka węzłów naraz; (3) kolejność linii poprawiana tylko zamianą sąsiadów – zostawały uskoki tam, gdzie linia odchodziła ze środka wiązki. Teraz: najpierw kształt przy tanich
  załamaniach, potem prostota (`CWT`, `BEND`, `cornE`); po tym próby większych zmian (`rects` – pętla jako prostokąt, przesunięcie części sieci, `ruin` – kilka węzłów ułożonych od nowa), zostają tylko układy tańsze; kolejność linii – `lanePass`
  (linia przekładana naraz na całej trasie). PUŁAPKI: drogie załamania od początku dają gorszy układ (stąd dwa etapy); koszt samych rogów ponad cztery zmieniał Brzeźno w trójkąt (stąd koszt brakującego rogu); pętla przecięta ulicą (Nowy Port)
  potrzebuje oceny zewnętrznego obrysu, same pola w środku go nie prostują; w trakcie prób nie wolno łączyć odcinków (`KEEP`), bo układu nie dałoby się cofnąć; sieć bez węzłów pośrednich ma pustą listę miejsc do prób (`li`).
  Zakrętów na linię o 10–40 % mniej (tramwaje Gdańska 10,0 → 5,9), rogów na pętlę ok. 6 → 4,0–4,5, nałożeń nie przybyło. Koszt: dłuższe liczenie (tramwaje miasta 1,5 → ok. 7 s, 80 linii ok. 20 s, 158 linii 22 → 29 s); próby mają limit czasu `TM`,
  więc na wolnym komputerze duży schemat może wyjść mniej prosty. Test: t/nm/petle.js (`z obrotem` ≤ ~.11, `rogi/pętlę` ≤ ~4,5, `nałoż.` 0 poza projektem 158 linii; HTML=stara wersja do porównania), schmiar.js, schbrzeg.js („uwagi 0”) i obejrzeć rysunek (schemat.js).
- **NetworkMaker – przystanek obok skrzyżowania i pofalowane linie na schematach (26.12.2026; zgłoszenie: Galeria Bałtycka, linia przez Wrzeszcz)**. Przyczyny: (1) ulice, które się tylko przecinają (bez wspólnego odcinka), nie miały węzła w miejscu przecięcia –
  przystanek stał przy jednym ze słupków, a linie krzyżowały się obok. Teraz `crossF`: linie przystanku przecinające się do ~220 m od niego dostają węzeł na skrzyżowaniu; każdy odcinek zaczyna i kończy się dokładnie w węźle (po łączeniu słupków zaczynał się
  przy innym słupku), a przecięcie tuż za wspólnym węzłem jest do niego wciągane (poza stylem „Mapa”); (2) koszt układu liczył tylko zakręty, więc skręt w prawo i zaraz w lewo kosztował tyle co zwykły zakręt. Teraz `waves()` (dwa przeciwne skręty po sobie,
  tym drożej, im bliżej; waga `WW`) i `straight()` (cały pofalowany odcinek linii kładziony naraz w jednym kierunku razem z ulicami bocznymi, limit `TS`); (3) (ZASTĄPIONE 27.12.2026 – „znaki przystanków złożone z kilku prostokątów”) węzeł z kilkoma belkami dostaje JEDNĄ, w miejscu, gdzie przecina wszystkie linie na najkrótszym odcinku.
  PUŁAPKI tej belki: linia stająca dwa razy (pętla) potrzebuje dwóch belek; szukać tylko na fragmencie linii przy samym przystanku licząc WZDŁUŻ linii (`segsOf`) – w Gdyni (3 Maja – Hala) belka trafiła na powrót linii inną ulicą i końce zostały w powietrzu;
  koniec linii musi trafić w belkę także tuż za zakrętem, inaczej zostaje poprzedni znak (`zle`). Sprawdzone i odrzucone: droższe zakręty (nie zmniejszają falowania), kilka układów od nowa i wybór najlepszego (zysk w granicach przypadku).
  Średnio w 9 sieciach: przecięcia obok wspólnego przystanku 4,2 → 0,4, fale na linię 4,6 → 3,6, skręt 13,0 → 10,9; nałożeń nie przybyło, liczenie dłuższe o ok. 2–4 s. Znane ograniczenie: przy ok. 20 liniach w jednym węźle znak bywa trójramienny.
  Test: t/nm/fale.js (`obok` ≤ 1 w zwykłej sieci, `końce` 0; HTML=stara wersja), potem petle.js, schmiar.js (gdy `wstecz` > 0 – porównać ze starą wersją i obejrzeć miejsce: V=1), schbrzeg.js.
- **Linia tylko na dni robocze otwarta w weekend (wymaganie 26.12.2026)**: komunikat „Linia nie kursuje w dniach…” i POD NIM tabela z kolumną „Dni robocze” (`nwMsg`; sam komunikat ani sama tabela nie wystarcza). Łączenie linii: „Linie nie kursują…” tylko, gdy KAŻDA z połączonych linii spełnia to kryterium. W tygodniu zostają tylko dni od dziś, a minione nie są już w danych, więc kolumna pochodzi z najbliższego
  zwykłego dnia roboczego (`wkNext` w wkCols, znacznik `nw`; klucz ma datę spoza wybranego tygodnia). Sam komunikat (bez tabeli), gdy linia jeździ też w zwykłe soboty albo niedziele (166, 113 – nie jeżdżą tylko 26–27.12) albo w najbliższy dzień roboczy
  nie kursuje (zawieszona). Test: t/robocze.js, t/tygdt.js w sobotę (T=2026-12-26T14:20, wypis `robocze`, `bad` 0).
- **Takty i Łączenie linii – brak jednego kierunku albo za krótki wspólny odcinek (6 + 11, 2 + 6 w Gdańsku; 26.12.2026)**: `patW` w `buildCombo` liczył kursy przebiegów, biorąc drugą liczbę wpisu w planie (`[czas, numer]`) za numer przebiegu,
  a to numer PROFILU – przebieg to `d.prof[numer][0]`. Kursy trafiały do złych przebiegów i główna trasa 6 z Jelitkowa odpadała jako „rzadka” (< 20 %). Skutek uboczny poprawki: znikają wspólne odcinki, którymi jedna z linii jeździ tylko
  kilka razy dziennie (zjazdy; sprawdzone – najwyżej 15 % kursów). Jeden kierunek bywa prawidłowy (5 + 10 w Nowym Porcie, 1 z 7 i 8 – pętle uliczne). Test: t/lacz.js (A=miasto, HTML=stara wersja – udział kursów na utraconych odcinkach), t/takty.js (ekran).
- **NetworkMaker – położenie miejsc i nazwy na schematach (26.12.2026; zgłoszenie: Brzeźno poniżej Nowego Portu, każda nazwa przy Przymorzu SKM ułożona inaczej)**. Zasada użytkownika: schemat możliwie zwarty, ale NIE kosztem przejrzystości – gdzie brakuje
  miejsca, trzeba je dać. Przyczyny: (1) odchylenie ulicy od kierunku na mapie było darmowe do 72°, a wzajemnego położenia miejsc nikt nie sprawdzał – teraz łagodna kara od ok. 27° (`devOf`) i kierunki między ważnymi węzłami jak na mapie (`refC`, `RLN`);
  (2) długość odcinka liczona samą liczbą przystanków – na poziomym nazwy obok siebie potrzebują więcej (`pairW`, `capH`, `elen`), a przystanki rozstawiane są według szerokości nazw (`fit` w drawAll); (3) każda nazwa ustawiana osobno – teraz przystanki
  jednego prostego odcinka to grupa z tym samym ułożeniem (`GR`, `layG`; wyjątek kosztuje `ODD`, a po tej samej stronie linii `OD1`); (4) gdy jedna nazwa się nie mieściła, powiększany był cały rysunek (`K`, nawet 1,8×) – teraz rozsuwane jest tylko to miejsce:
  najpierw odcinki za krótkie na swoje nazwy (`c.lack`, `SPR.longer`), potem okolice złych nazw (`SPR.opt`, limit `D.sprT` 6 s), zostaje tylko zmiana poprawiająca ocenę nazw (`R.q`); (5) znaczki z numerem linii powtarzane co odcinek – teraz nie bliżej niż 340 j.
  PUŁAPKI: `pull` nie może zmieniać kierunków przy węzłach (kolejność linii w wiązce liczona jest wcześniej); `label` musi być szybkie (ok. 50 ms) – koszt miejsca względem linii i znaków liczony raz (`prep`, `v0`); w bardzo gęstej sieci (`DEN` → 0, 158 linii) wymagania
  miejsca na nazwy i kierunków wymuszały nałożenia (10 → 20–40) i podwajały czas – tam są wyłączone. Jedna belka przystanku na skrzyżowaniu przeskakiwała za sąsiedni przystanek (Poznań, Wyłom za Alejami Solidarności, styl klasyczny) – `segsOf` szuka teraz
  najdalej do połowy drogi do sąsiada. Sprawdzone i odrzucone: układanie okolicy od nowa z wyższą ceną braku miejsca, wydłużanie na samych zakrętach (bez zysku). (Ciasne miejsce Przymorze SKM – Krynicka: poprawione w następnym punkcie.) Nazw ułożonych niespójnie 13–35 % → 0–10 %, zasłoniętych i zmniejszonych o ponad połowę mniej, par miejsc odwróconych względem mapy (> 70°) prawie nie ma; rysunek większy średnio o ok. 12 %, liczenie dłuższe o 0–6 s.
  Test: t/nm/napisy.js (`niespójne` ≤ ok. 10 %, `>70°` ≈ 0, `powiększenie` 1; HTML=stara wersja, V=1 – lista miejsc), potem schmiar.js, fale.js, petle.js, schbrzeg.js i obejrzeć rysunek. schmiar.js dla 158 linii trwa kilka minut (także na starej wersji) – `TMO=280000`;
  schokno.js tylko na szerokim ekranie (na telefonie mapa jest zasłonięta listą i test nie rusza).
- **NetworkMaker – linie nachodzące na siebie w dużych sieciach i nazwa „Przymorze SKM” na ukos (26.12.2026)**. Przyczyny: (1) siatka układu nie zna szerokości wiązek – oczko jest stałe, a 15 linii obok siebie potrzebuje na zakręt kilku oczek, więc łuki
  sąsiednich ulic i zjazdy leżały jedne na drugich; (2) wszystkie ulice wychodziły z jednego punktu węzła, choć zjazd z szerokiej wiązki musi być wcześniej, a wjazd później; (3) duży łuk współśrodkowy dla całej wiązki przecinał pod bardzo małym kątem linie
  jadące dalej prosto; (4) między przystankami w węzłach, których znak leży na sąsiednim odcinku (Krynicka – Kołobrzeska), nikt nie sprawdzał miejsca na nazwy, a nazwa przesunięta w bok przy poziomej linii dotykała linii, więc przegrywała z nazwą na ukos.
  Teraz po układzie na siatce jest etap „B2. rozstaw” (`room` w `schCore`, 4 kroki; nie w stylu „Mapa”): siatka daje tylko kierunki, a wszystkie długości i położenia liczone są naraz (`qpSolve` – najmniejsza suma kwadratów z warunkami „co najmniej tyle”;
  `reduce` – niewiadomymi są położenia prostych). Każdy koniec ulicy ma w węźle własne położenie (port). Do tego łuki współśrodkowe tylko w grupie pasów leżących obok siebie (`radOf`), ścięty narożnik zamiast wielkiego łuku tam, gdzie część wiązki jedzie
  dalej inaczej (`chOf`, `bend`), i nazwy przesunięte w bok w tym samym rzędzie co pozostałe (`HZ` w cands). PUŁAPKI: rozdzielanie węzła na kilka mniejszych nie działa (sprawdzone); krok bez dokładnej długości (szukanie wzdłuż kierunku) zapętla się i daje
  gorszy wynik niż bez etapu; za słabe trzymanie portów razem (`SPW` < 1) = znaki przystanków na 250 jednostek; rozstawu nie sprawdzają testy mierzące sam układ (petle.js i fale.js czytają go przed tym etapem – kierunki się nie zmieniają).
  Nachodzenie (długość w jednostkach rysunku, stara → nowa): 158 linii 10956 → 2528, 80 linii 2692 → 692, 30 linii 436 → 244, Gdynia 784 → 356, tramwaje Gdańska 168 → 48; złych nazw mniej w każdej z tych sieci, rysunek 80 i 158 linii mniejszy o 16–21 %,
  liczenie dłuższe tylko przy 80 i 158 liniach (o ok. 7 i 18 s). Znane ograniczenie: zostają krótkie styki w największych węzłach (Galeria Bałtycka przy 158 liniach naraz) – wynikają z samego przebiegu linii.
  Test: t/nm/nalozenia.js (V=8 – miejsca, HTML=stara wersja; do ok. 60 w sieci 10 linii, ok. 250 przy 30), potem napisy.js (`niespójne` ≤ ok. 14 %), schmiar.js, schbrzeg.js i obejrzeć rysunek. edycja.js i dzial.js wymagają dużego projektu (t/nm/projekt.py) – na małym zgłaszają błędy także
  w starej wersji.
- **Mapa – „Schemat” jako czwarty podkład (wymaganie użytkownika 27.12.2026: przycisku schematu w pasku NIE ma i nie przywracać; moduł `SM`/`sm…` w index.html, schematy.mjs)**: Ustawienia → Podkład, `[data-mbase=schema]`. W miejscu podkładu
  rysowany jest schemat sieci, pojazdy znikają, a przycisk „Pojazdy” jest nieaktywny; wracają same dopiero po wyborze innego podkładu i tylko, gdy były włączone. Mapa zostaje na ekranie do wczytania schematu, a gdy pliku nie ma – zostaje razem z pojazdami i jest komunikat.
  - Stan: wybór to `ztm.mapView` (`smSel()`), `zi.mapBase`/`MAP.bgK` = ostatni ZWYKŁY podkład (widok kursu, Połączenia), czekające pojazdy w `zi.mapVehS`. Wejście tylko przez `smSet`, wyjście tylko przez `smLeave` (`mapSetBase`). Samo `setMapView('osm')` to chwilowe
    pokazanie mapy (kurs) i NIE zmienia wyboru – potem `smSync` wraca do schematu. Dawniej `setMapView` zapisywał też wybór, więc kurs otwarty ze schematu kasował pamięć o pojazdach. „Pokaż na mapie” i wyszukiwarka przy schemacie pokazują linię i przystanek na schemacie
    (`smReady`), a gdy ich tam nie ma – `smLeave`. Kolejne wybory w trakcie wczytywania: liczy się ostatni (`MAP.vn`, `MAP.vp`).
  - Wciśnięty przycisk w panelu ustawień był pod kursorem i po dotknięciu na telefonie jasny jak pozostałe (reguła `.moreMenu button:hover` z `!important`) – wciśnięty stan musi mieć własną regułę `:hover`.
  - Dane: `node schematy.mjs data [miasto|miasto_zestaw,…] [--limit=s] [--watki=n] [--wszystko]` liczy układ rdzeniem `schCore` wyciętym z NetworkMakera (jeden algorytm dla obu miejsc – poprawka w `schCore` przelicza schematy sama) → data/schemat/<miasto>_<zestaw>.json
    i spis.json. Zestawy: `szyny` · `dzienne` albo `czeste` (ponad 2100 nazw przystanków: Warszawa, Berlin, Praga, Hamburg, GZM) · `nocne`. Woła go build.py na końcu, po ostatecznych nazwach przystanków; liczone tylko schematy, w których zmieniła się sieć (odcisk.json),
    najwyżej 10 min, reszta przy następnym budowaniu. Dawne schematy (LOOM, schematic.py, schemat2.py, data/schema_*.json) usunięte 26.12.2026. Pełne liczenie: 141 plików (81 schematów, z tego 60 także w układzie „osobno” `-o`), ok. 37 min na 4 wątkach.
  - PUŁAPKI: (1) dalekie stacje kolei ściskały miasto do plamki – kolej i linie regionalne kończą się za obrysem linii miejskich strzałką z nazwą krańca (`dal`), a odległości od środka są ściskane; (2) szerokość wiązki: przy włączonym „Scalaj kierunki” rzadkie autobusy i linie nocne to jeden wspólny pas
    (wyłączone – każda linia osobno, wpis 27.12.2026 niżej); pas = kolor linii na stronie (wpis 28.12.2026 niżej); (3) rysowany na `#mapBase` w jednostkach schematu – `MAP.vb`/`MAP.base` należą wtedy do schematu, więc wszystko, co liczy położenie geograficzne
    (pojazdy, przystanki, „moje położenie”), musi sprawdzić `MAP.view`; położenia obu widoków w `MAP.vbs`; (4) każdy kawałek linii jako osobna podścieżka (`moveTo`) miał własne zaokrąglone końce – rysowanie 2× wolniejsze; (5) `MAP.vb=null` do wczytania pliku = wyjątki w gestach.
  - Okienko przystanku na telefonie pokazywało jeden odjazd, gdy dane były już w pamięci (`mpFit` mierzył wiersze w trakcie wsuwania się panelu) – położenia liczyć względem panelu, nie ekranu. Dotyczyło też zwykłej mapy.
  Test: t/schematmapa.js (V=kom|tel, C=, TH=dark, LANG_=, SZ=360; „niezaliczone: 0”), t/zoom/zschem.js (płynność i zgodność klatek, CPU=4, SL=1, RM=1), po zmianie schCore także obejrzeć kilka miast.
- **Schemat na mapie – „duchy” w ruchu jak na ekranie e-ink (26.12.2026)**. Przyczyny: (1) w trakcie gestu przesuwany i skalowany był gotowy obraz, podmieniany co ~120 ms na nowy, z inaczej ułożonymi nazwami; (2) o tym, które nazwy widać z daleka, decydował kadr, więc przy
  przesuwaniu nazwy znikały i wracały; (3) `transform` płótna zdejmowany przed narysowaniem nowego obrazu – jedna klatka w złym miejscu. Teraz `smDraw` rysuje cały schemat wprost z danych w KAŻDEJ klatce (płótno wielkości ekranu, nigdy nieprzesuwane; `previewVB` ma własną gałąź),
  a obraz jest funkcją samego widoku: widoczność nazw zależy tylko od skali (`smRanges` – dla każdej nazwy najdalsza skala, przy której jeszcze się mieści; nazwa zwykłego przystanku nie może leżeć na linii – `smBusy`), wielkości przystanków i obwódek zmieniają się płynnie.
  ZASADA: nowy element schematu – bez progów i bez zależności od kadru. Urządzenie za wolne (`SC.slow`): linie w ruchu z warstwy (`smLayer`) skalowanej dokładnie jak rysunek, następna powstaje po kawałku w 8 klatkach (cała naraz = przycięcie 150 ms). Łamane zamiast łuków były wolniejsze.
  Wynik: przy przesuwaniu 0 % pikseli innych niż w spoczynku (dawniej 11–32 %), przy przybliżaniu tylko przenikanie nazw (ok. 90 ms), bez niego też 0 %. Zakaz rysowania płótna w każdej klatce nadal dotyczy podkładu i kafelków. Test: t/zoom/zschem.js (HTML=stara wersja).
  - **Bez przycisków zestawów w rogu mapy** (wymaganie użytkownika 26.12.2026): zestaw wybiera zaznaczenie w okienku „Linie” – najprostszy, w którym są zaznaczone linie (`smWant`, `smSetFor`), bez zaznaczenia pierwszy zestaw miasta; przystanek z wyszukiwarki zostawia swój (`SM.keep`).
  - Nazwy krańców tej samej wielkości co pozostałe, pogrubione, zwykłymi literami, znaki linii 20 zamiast 26 (opcje `low`, `fst`, `bh` rdzenia `schCore`, ustawiane tylko w schematy.mjs; w NetworkMakerze bez zmian). `ZN` w schematy.mjs = `SM.BH` w index.html – zmieniać razem.
- **Polska kolej zatrzymana na danych z 26.12.2026 0:13, a z Kolonii zniknęła linia 18 (jedna przyczyna)**: gtfs.de ma dla linii 16 i 18 po dwa wpisy (tramwaj – prawie wszystkie kursy, i metro – kilkadziesiąt), a o rodzaju decydowała kolejność wpisów; `kl18` zapisana jako kolej wpadała
  w kontroli do grupy „Kolej” (reguła: id od litery „k”), jej kursów nie ma w polskim pliku kolejowym, więc kontrola odrzucała całą kolej, a linię 18 usuwała. Teraz Stadtbahn Kolonii zawsze „tram” (`city_kind`), a grupa „Kolej” pomija linie miast (`_kolej_pl`; to samo w kontrola.py).
  Po każdej przebudowie czytać „uwagi” w data/kontrola.json – przebieg był „success”, a wpis „zostają poprzednie dane” wracał przez cztery budowania. Test: t/miasto_build.py kol (72 linie, `bad: 0`; plik: `de_miasta.cut(nv_free, katalog, 'kol_de')`).
- **TLK „Karpaty” ukryty w P30 (26.12.2026)**: `KR_LINES` wpisywał każdy pociąg TLK do P30. Numer linii PKP Intercity jest w nazwie pociągu („Wit Stwosz (P30)”, `trip_short_name`), a „Karpaty” go nie mają – osobna linia `kTLK` „TLK”
  (tylko `km` i `ns`, decyzja użytkownika: bez Krakowa), wybór w `kr_line`. Nie zakładać numeru linii z samej kategorii pociągu. Test: t/tlk.js (C=km|ns), t/budowa.py + t/tablica.js A=km,ns,krk.
- **Schematy – przystanki wystające z linii jak zęby grzebienia (Kolonia 7, Marsdorf; 27.12.2026, wymaganie: we wszystkich miastach)**. Trzy niezależne przyczyny:
  - *Schemat* rysował wiernie każdy zjazd do przystanku i powrót tą samą drogą. Teraz w `schCore` (blok `BOK`, nie w stylu „Mapa”): rozwidlenie bez przystanku sklejane z przystankiem (do 450 m, a gdy istnieje tylko z powodu tego zjazdu – do 1350 m),
    a przy rozwidleniu z przystankiem zjazd przeniesiony na odcinek trasy tuż przed nim albo za nim – ten sam dla wszystkich linii. Zostają tylko zjazdy prawdziwe: koniec ślepej ulicy, kraniec innych linii, linia stająca na rozwidleniu w obie strony (A – B – A).
    PUŁAPKA: gdy odcinek przed i za przystankiem to TEN SAM odcinek (koniec dłuższej odnogi), przystanki zamieniałyby się miejscami w kółko.
  - *Przebiegi tramwajów* w miastach bez przebiegów w pliku szły ulicami obok torów (Ostrawa 65 % długości, Kolonia 6 %, Frankfurt 3 %; teraz 0–0,7 %): ulice prawie tak tanie jak tory, a tory kolejowe (`rail`) w ogóle pomijane (`TOR`). Do tego w drogi.py: tor albo droga
    urywały się przy narożniku kafelka (ucięty koniec jest tam w dwóch kafelkach i wyglądał na punkt pośredni – `koniec`); gdy oba przystanki leżą na jednym długim odcinku, a obok jest drugi tor, trasa szła do końca odcinka i wracała (`same`); szukane były tylko
    najbliższe odcinki, więc tory 50 m od przystanku przegrywały z ulicą (`r0`). Zjazd do przystanku stojącego ≤ 60 m od trasy (tramwaj 90 m) obcina `bez_zjazdu` – każdy odcinek między przystankami liczony jest osobno, stąd „do przystanku i z powrotem”.
    Klucz pamięci `r3|`: tramwaje i podejrzanie długie odcinki ulic liczone na nowo; gdy serwer mapy nie odpowie, zostaje dawny przebieg (wcześniej całe miasto dostawało proste kreski).
  - *Położenia przystanków*: plik Ostrawy ma Horní Lhota i Dolní Lhota 75 km dalej (inne wsie o tej nazwie) – `popraw_polozenia` wykrywa przystanek, do którego trzeba by jechać > 130 km/h, i bierze miejsce z reczne/polozenia.json (z OSM), a bez wpisu – między sąsiednimi przystankami
    (uwaga kontroli „Położenia przystanków” – dopisać do pliku). Warszawa: `merge_waw` łączył słupki obu plików po samej nazwie, a „Wspólna 01”, „Marysin 01”, „Solec 01” są w dwóch miejscowościach – linie 115, 173, L28 od 2.01 jechały przez przystanki 11–27 km dalej;
    teraz słupek najbliższy (do 1 km). ZASADA: nazwa i numer słupka nie identyfikują przystanku – zawsze porównać także położenie.
  Test: t/zjazdy.mjs („do poprawy: 0”), t/tory.py miasto (kafelki mapy: tiles.openfreemap.org; tramwaje poza torami, zjazdy przed i po), t/polozenia.py [zjazdy|mapa] (po przebudowie „poprawionych przystanków 0”), potem testy schematów NetworkMakera (schbrzeg, schmiar, petle, fale, napisy, nalozenia).
- **GZM – zamiast numeru taborowego cały identyfikator („Pojazd 125_12500700_trip_7_7289366”, 27.12.2026)**: ZTM GZM nie podaje `label`, a `vehicle.id` to `<przewoźnik>_<przewoźnik>00<numer taborowy>_trip_<kurs>` (`108_108001233_…` = 1233; numer NIE ma
  stałej liczby cyfr). Numer wyjmuje `gzVehNum` w gdVehicles; identyfikator (`v.id`) bez zmian – jest kluczem pojazdu. Nowe miasto z GTFS-RT: obejrzeć `label` i `id` kilku pojazdów, autobusów i tramwajów. Test: t/gzmnr.js (numery = zbiorkom.live).
- **Schemat – linie tego samego koloru scalone mimo wyłączonego „Scalaj kierunki” (27.12.2026, wymaganie: wtedy każda linia osobno)**: przełącznik (`ztm.mapMgDir`, domyślnie wyłączony) działał tylko na zwykłej mapie, a schemat miał jeden układ, w którym szare autobusy,
  linie nocne i linie jednego koloru przewoźnika dostawały wspólny pas (`PAS` w `wejscie`). Samo rozsunięcie linii przy rysowaniu nie wystarcza – szersza wiązka potrzebuje miejsca na zakręty, przystanki i nazwy – więc są dwa policzone układy: `<miasto>_<zestaw>.json` (scalone)
  i `<miasto>_<zestaw>-o.json` (osobno; tylko tam, gdzie jest co rozdzielać). Wybiera `smKey`; w pliku „-o” pas linii w `smStrokes` to `'l'+id` (`D.o`), nie `smLane`. PUŁAPKI: (1) przełącznik zmieniony w trakcie wczytywania pliku – po wczytaniu `smShow` sprawdza `smKey` jeszcze raz;
  (2) nazwa pliku ma przyrostek – zestaw brać z `SM.D.z`, nie z klucza; (3) w bardzo szerokich wiązkach linie są w układzie „osobno” cieńsze (`WS` w `schCore`). (4) numer wersji strony tylko przez `python3 stamp.py` (`version.json` i `APP_BUILD` naraz).
  Test: t/pasy.mjs (dane, „źle: 0”), t/pasy.js (V=kom|tel, C=, TH=dark; „niezaliczone: 0”), t/zoom/zschem.js (MG=1 – scalone).
- **Schemat – linie wjeżdżające w „ślepą uliczkę” bez przystanku i wracające po sobie (Wrocław, Krucza: 124, 125, 127, 134, 144, A) i numery linii w pustym miejscu (27.12.2026)**: sieć i układ na siatce były dobre – psuł je etap „B2. rozstaw” (`room` w `schCore`). Każdy koniec ulicy ma
  w węźle własne położenie (port), trzymane razem tylko słabą wagą, więc w ciasnym miejscu porty jednego przystanku rozjeżdżały się o 4–8 oczek, a linia jechała od jednego do drugiego i z powrotem. Teraz gdy porty odjadą za daleko (`PORTM`) albo zakręt wypada za końcem odcinka,
  węzeł trzymany jest mocniej (`TW`, najwyżej ×100) i krok liczony jeszcze raz; reszta układów bez zmian. Numer linii tylko tam, gdzie linia naprawdę biegnie (`onL`) – oś korytarza bywa dłuższa niż narysowana linia. Test: t/zawrotki.mjs.
- **PRZEGLĄD CAŁEJ APLIKACJI (27.12.2026) – przyczyny znalezione i poprawione** (testy w t/audyt; porównanie ze starą stroną: `PG=stara.html`):
  - **Wolne łącze – na ekranie nie ta strona, którą otwarto**: rozkład, którego dane przyszły po przejściu gdzie indziej, rysował się na wierzchu. ZASADA: funkcja rysująca stronę Rozkładów bierze na początku `onPg=routeCur()` i sprawdza go po KAŻDYM `await`;
    kurs na mapie – `RUN.d===d` / `RUN.n` (closeRun podnosi numer), miasto – `c0===city`. Zamknięty kurs potrafił otworzyć się z powrotem, a położenia pojazdów poprzedniego miasta trafiały na nową mapę. Test: t/audyt/wyscigi.js (LAT=800, 19 scenariuszy; stara strona – 7 błędów).
  - **Godziny na żywo mrugały co 20–30 s** (Odjazdy, strona przystanku, tablica na mapie): przy odświeżeniu najpierw rysowany był sam rozkład, dopiero potem dane na żywo. Teraz poprzednie dane na żywo zostają do nadejścia nowych (`live0`, `DEP.lk`). Test: t/audyt/mruganie.js.
  - **Schowana karta dalej pobierała dane**, a jeden zegar (`MAP.popT`) wspólny dla dwóch widoków był zatrzymywany przez spóźnioną odpowiedź zamkniętego. Każde nowe odświeżanie: `setInterval(visTick(f),…)` i własna zmienna zegara widoku.
    Zapytania na żywo z limitem czasu `tmO(ms,opcje)` – bez niego serwer, który nie odpowiada, wstrzymywał odświeżanie do przeładowania. Test: t/audyt/bezczynnosc.js (≤ ~5 ms pracy na sekundę, schowana karta – sieć `{}`; długi – dzielić przez H=).
  - **Brak sieci kasował zapisane dane**: błąd wczytania rozkładu czyścił pamięć podręczną także wtedy, gdy po prostu nie było połączenia. Teraz tylko przy błędzie danych (`!netErr(e)`), a po powrocie sieci strona otwiera się sama (`online`).
  - **Pamięć podręczna rosła bez końca** (sw.js): każde budowanie zmienia adres `?g=…`, a poprzednie kopie tego samego pliku zostawały. Teraz `store()` usuwa starsze kopie, `tidy()` porządkuje przy starcie; version.json nie jest zapisywany. Test: t/audyt/swpamiec.js.
  - **Wyciek pamięci**: `document.addEventListener` zakładany przy każdym rysowaniu widoku (lista kierunków `msel`) trzymał każdą otwartą stronę przystanku (~2300 elementów); zegar 60 s trzymał zamknięte okno eksportu. ZASADA: nasłuch na `document` tylko na czas otwarcia listy albo okna.
    Test: t/audyt/pamiec.js (przyrost na rundę 0).
  - **Kolory linii (`autoColors`)**: po każdym połączeniu grup wszystkie odległości liczone od nowa; teraz zmienia się tylko wiersz połączonej grupy (Warszawa 72 → 12 ms, kolory identyczne w 20 obszarach). Okno eksportu pokazuje się od razu z kółkiem, arkusz liczony potem.
    Sprawdzone i odrzucone: pominięcie drugiego układania arkusza w `buildSheet` – bez zysku.
  - **Wąskie ekrany**: rozkład brygad na tablecie (nazwy krańców ściśnięte do zera przy 761–940 px – przyciski w drugim wierszu), „Gdańsk” na mapie przy ≤ 374 px („G…”), „FlipDot” w Tablicy Kierunkowej przy ≤ 380 px.
  - **NetworkMaker**: menu „⋯” linii przy dole listy otwierało się poza jej widoczną częścią (mierzone względem `#lines`, a przewija się `#p1`). Test: t/nm/menu.js. Małymi ekranami w NetworkMakerze się nie zajmować – jest na nich niedostępny (wymaganie użytkownika 27.12.2026).
  - **Serwer kont (proxy/worker.js – działa dopiero po wgraniu, wyżej „Worker na Cloudflare”)**: usunięcie administratora razem z kontami zostawiało ich loginy zajęte na zawsze, a po wczytaniu eksportu logowanie hasłem nie działało (brak klucza loginu). Konto usuwać tylko przez `accDel`. Test: t/worker.mjs.
- **Ikony paska (27.12.2026; po dwóch wersjach ikony schematu – przycisk usunięty)**: za cienka i za lekka ikona obok autobusu wyglądała na błąd.
  Zasady dla każdej ikony paska: siatka 20×20 = piksele ikony, kreska 2 na całych współrzędnych (ostra w 1×), kółka z przerw w liniach (bez malowania tła – przycisk bywa wciśnięty i ciemny); oceniać w prawdziwej wielkości obok sąsiednich ikon (1× i 3×, wciśnięta,
  oba motywy), nie w powiększeniu. Odrzucone kształty: linie krzyżujące się w jednym kółku (nożyczki), belka z odchodzącymi liniami (wtyczka z kablem), trzy kółka w trójkąt (graf).
- **Schematy – znaki przystanków złożone z kilku prostokątów i Jelitkowo w złym miejscu (27.12.2026; wymaganie użytkownika: gdzie wystarczy jeden prostokąt, ma być JEDEN prostokąt)**. Zastępuje opis „jednej belki” z 26.12.2026.
  - *Znaki*: przystanek w węźle dostawał po jednej belce na każdej ulicy i łączniki między nimi, a jedna wspólna belka była przyjmowana tylko, gdy wychodziła co najmniej o 20 % krótsza, sprawdzano tylko jedno jej położenie i pomijano linie stające dwa razy; łączniki powstawały
    nawet między belkami, które się przecinają. Teraz (`schCore`, `szuk`/`wez`/`segsOf`): sprawdzane są wszystkie położenia prostokąta w pobliżu węzła, najpierw co 45°, potem kąty pośrednie (22,5°, nie w stylu „Mapa”), a gdy pojedynczy byłby wyraźnie dłuższy od złożonego –
    jak najmniej części dotykających się wprost (najwyżej cztery). PUŁAPKI: znak nie może przejść za sąsiedni przystanek (granica: połowa drogi albo 30 jednostek przed sąsiadem), ale odcinek przy samym przystanku musi zostać zawsze, inaczej dwa znaki w jednym miejscu blokują się nawzajem; kraniec linii
    trzeba dociągnąć dokładnie do belki (`końce` 0 w fale.js). Mocniejsze trzymanie końców ulic w węźle przy długim znaku (`room`) sprawdzone i odrzucone – bez zysku.
  - *Jelitkowo*: pętla tramwajowa i przystanek autobusu 180 m dalej były dwoma osobnymi miejscami schematu o tej samej nazwie, więc autobus omijał pętlę, a pętla obracała się względem mapy (Ergo Arena 79–93° obok). Teraz słupki jednego przystanku do 300 m, gdy po drodze
    nie ma innego przystanku, to jedno miejsce. Mocniejsza kara za kierunek na krańcach sprawdzona i odrzucona (różnica w granicach przypadku).
  - *Ergo Arena na zachód od torów (linia po złej stronie innej)*: kolejność ulic wokół węzła (`ordN`) liczona była z kierunku do sąsiedniego węzła, a dwie ulice do TEGO SAMEGO sąsiada (tory i linia 31 między Wejherowską a Sopotem) mają ten kierunek identyczny – kolejność
    wychodziła przypadkowa, skrzyżowanie stawało się dotknięciem i cała dalsza część linii lądowała po drugiej stronie. Rozstrzyga pole między przebiegami (`blg`); węzeł, w którym dwie trasy naprawdę się krzyżują, ma droższą złą kolejność (`ORX`).
  - *Linie przechodzące tory albo ulicę tam i z powrotem* (1, 4, 11 przy Bramie Oliwskiej, 10 i 12 za Urzędem Miejskim, 13 i 28 przy Kijowskiej w Warszawie, okolice Albertova w Pradze, Bratysławska w Krakowie) – pięć osobnych przyczyn:
    (a) skręt w węźle, przez który przechodzi inna trasa, musi być przed nią – także gdy ta trasa sama skręca albo ulica biegnie na jej przedłużeniu (warunek w `room`); (b) węzeł przystanku stał przy peronie tuż za torami (Kijowska, 20 m) i linie, które
    torów nie przecinają, szły na drugą stronę i wracały – o stronie decyduje prawdziwy przebieg linii (blok „przystanek po złej stronie”, przed rozplątywaniem ulic jednego węzła – w odwrotnej kolejności powstają pętle, Bydgoszcz 53 i 55);
    (c) ulice, które na siatce tylko stykają się załamaniami, były brane za skrzyżowanie (`styk`); (d) rozstawianie potrafiło przerzucić odcinek przez sąsiedni – kontrola po każdym kroku i powtórzenie z mocniejszym warunkiem; (e) za krótkie liczenie: próby
    ulepszeń przerywa zegar, więc przy 4 wątkach naraz układ był gorszy niż przy jednym – schematy liczone z góry mają `tm: 4` (4× dłuższe limity; 2, 4 i 6 dają ten sam wynik w granicach przypadku), NetworkMaker 1. O tym, czy dwa odcinki się krzyżują, decyduje układ na siatce (`X0`), nie poprzedni krok.
    Test: t/krzyz.mjs (`V=1` – lista par; „zbędne przecięcia” poniżej ok. 1 % par, w sieciach szynowych Trójmiasta 0; „zła strona” obejmuje też pary jadące tą samą ulicą bez wspólnego przystanku – porównywać z poprzednią wersją).
  - *Linia urwana przed przedostatnim przystankiem* (Bydgoszcz 51, 58; dawniej też Monachium, Poznań, Warszawa): linia mija swój kraniec, dojeżdża do następnego przystanku i wraca – pierwszy przejazd był brany za koniec linii, a reszta obcinana. Miejsce krańca to zawsze
    koniec linii (`kon` w `segsOf`). Podobnie Dwernickiego (188, 523): linia dojeżdżająca do ulicy dalej niż 70 jednostek od belek była po cichu pomijana – teraz wyznacza też obszar szukania (`al_`, `DAL`). Test: „poza linią” w t/znaki.mjs – 0.
  - *Plik układu „osobno” kasowany zaraz po policzeniu* (krk_szyny-o, waw_czeste-o): porządkowanie w `spisz` patrzyło na gotowe pliki, a „-o” bywa policzony przed swoją parą. Teraz patrzy na zestawy miasta. Po przeliczeniu porównać liczbę plików z liczbą w logu.
  - *Zły przystanek po dotknięciu*: `zapis` w schematy.mjs szukał przystanku po nazwie i liniach, więc „3 Maja” w Gdyni miała identyfikator słupka z Sopotu (linia jeździ przez oba). Rdzeń podaje teraz numer zespołu (`u`) – nie szukać po nazwie.
  - *Falująca oś kolei* (S1 w sieci dziennej Trójmiasta: 24 załamania, na mapie 3): dla układu kolej była ulicą jak każda inna, więc w gęstej sieci ustępowała autobusom. Teraz `AXC` – im prostsza na mapie jest linia korytarza (załamania na węzeł), tym droższe jej załamania
    i fale na schemacie (do 3×, względem reszty sieci – bez tego w Pradze i Nowym Sączu, gdzie prosta jest większość linii, drożało wszystko naraz i było gorzej); do osi dopasowują się boczne ulice. Liczone z przebiegu, nie z rodzaju linii. Większa waga (6×), dłuższe prostowanie (7 s) i kolejność według liczby linii sprawdzone i odrzucone – gorzej albo bez zysku.
  - *Po zamknięciu kursu otwartego z okienka przystanku schemat pokazywał inny zestaw i złe miejsce* (błąd starszy niż ta zmiana): zaznaczone zostają linie przystanku, więc `smWant` wybierał zestaw, w którym jest ich najwięcej, a zapamiętane położenie było w jednostkach poprzedniego
    zestawu. Teraz `runExit` wraca do zestawu sprzed kursu (`SM.ret`). ZASADA: położenie na schemacie zapisywać zawsze razem z zestawem. Test: t/schematmapa.js (V=tel).
  Wynik we wszystkich miastach (141 schematów, przed → po): znaki złożone 3,6 → 0,3 %, jeden przystanek narysowany dwa razy 884 → 226, zbędne przecięcia 404 → 188 (1,0 % par), zakrętów na linię 5,2 → 4,8, znaki nie dochodzące do linii 12 → 0; przeliczenie wszystkiego ok. 37 min na 4 wątkach (dotąd ok. 20). Test: t/znaki.mjs (V=1 – lista miejsc; `złożone` ≤ ok. 1 %, `obcy id` 0) i t/krzyz.mjs, potem fale.js, petle.js, napisy.js, nalozenia.js, schmiar.js, schbrzeg.js i obejrzeć kilka miast.
- **NetworkMaker – „Motyw mapy” (27.12.2026; Widok → Podkład mapy)**: Automatyczny (= motyw ZbiorkomInfo, jak cały NetworkMaker), Ciemny, Jasny; dotyczy tylko mapy, okna i panele zawsze idą za ZbiorkomInfo. Zapis `UI.mt`, wynik `mapDk()` i klasa
  `body.mapDk` – przy rysowaniu mapy pytać o `isDk()`, nie o `UI.dark` ani `body.dark`. Pozycja menu z okienkiem obok (jak podmenu w Windows): `.subB` + `.tfly.subM` – najechanie albo kliknięcie; kolejne takie okienka tak samo.
  Przyczyny znalezione przy okazji: (1) przy ciemnym motywie i podkładzie, którego nikt jeszcze nie wybrał (`UI.base` puste), ciemne kafelki CARTO były odwracane na szare – filtr liczyć z `curBase` po `setBase`; test sprawdzający sam adres kafelka tego nie widział;
  (2) okienko zamykane przy zdarzeniu `scroll` znikało zaraz po kliknięciu na niskim ekranie – ma iść za wierszem (`place`). Teksty NetworkMakera: nm_i18n_src.py + nm_i18n_nlno.py, potem `python3 build_nm_i18n.py`. Test: t/nm/motyw.js (VP=, LANG_=de).
- **NetworkMaker – schemat w stylu „Mapa” – linie obok ulic (27.12.2026)**: podkład był w dobrym miejscu, przesuwały się linie (17–40 % ich długości leżało obok swojej ulicy, linia 57 za Sikorskiego o 36 jednostek). Przyczyny w `schCore`: (1) główna – „przesunięcie osi”:
  żeby linie nie zmieniały miejsca na skrzyżowaniu, przesuwany był cały dalszy korytarz, także gdy dalej jechała już tylko jedna linia; na schemacie to dobre, na mapie nie; (2) ulice równoległe sklejane do 170 m, perony jednej nazwy łączone do 300 m, a skrzyżowania wciągane do przystanków –
  progi były w metrach albo stałe, niezależnie od skali rysunku; (3) za mocne upraszczanie przebiegu i zakręty o promieniu jak na schemacie. ZASADY w stylu „Mapa” (`MP_`/`MAPM`): każda wiązka leży środkiem na swojej ulicy (bez przesunięcia osi), linia przechodzi na nowe miejsce łagodnie tuż za węzłem
  (`mapLk`, `ofs`), każdy próg w jednostkach rysunku (`…/MSC`), a węzły i ulice sklejane tylko, gdy wiązki naprawdę nie mieszczą się obok siebie (do 50 jednostek). PUŁAPKI: mniejsze sklejanie plącze linie w centrum Gdyni, większe odciąga ulice boczne; liczyć trzeba tylko ulice poprzeczne – szerokość wiązki
  jadącej na wprost cofała linie 10, 12, 130 do Bramy Wyżynnej; dwa jednakowe punkty pod rząd w `pathOf` = NaN w całym rysunku; perony na swoich ulicach dają kilka znaków tej samej nazwy – nazwa tylko raz (`s.nl`). Wynik: 0,4–3,5 % długości obok ulicy (zostają ciasne węzły przy kilkunastu liniach
  i linie bez trasy po ulicach, rysowane prosto), rysunek większy, liczenie dłuższe o ok. 30–60 %. Kafelki CARTO są w testach zablokowane – tłem są ulice z data/nm/roads_*.json w tym samym rzucie. Test: t/nm/mapa.js (`poza` ≤ ok. 4 %, „niezaliczone: 0”; HTML=stara wersja), potem schmiar.js z STYL=map, schbrzeg.js i obejrzeć rysunek.
  - Zmiana `schCore`, która nie dotyczy schematów ZbiorkomInfo, i tak zmienia odcisk rdzenia, więc budowanie liczyłoby od nowa wszystkie 141 plików. Najpierw `node t/nm/zgodne.js stara.html networkmaker/index.html km_dzienne,gda_szyny,…` („identyczne”), dopiero potem `node schematy.mjs data --przepisz=<dawny odcisk>` (pole `r` w odcisk.json).
- **Schematy – kierunki ulic niezgodne z mapą (27.12.2026; zgłoszenie: tramwaj w Grunwaldzkiej i al. Zwycięstwa biegnie naprawdę równolegle do torów i Jana z Kolna, a na schemacie był równoległy do Kartuskiej)**. Wymaganie użytkownika: linie na schemacie możliwie wiernie względem siebie jak w rzeczywistości. Przyczyny w `schCore`: (1) odchylenie ulicy o 45°
  kosztowało tyle co ułamek oczka siatki, więc wygrywało z byle skróceniem; (2) kierunek liczony z pojedynczych krótkich odcinków, a nie z całej ulicy; (3) wszystko układane naraz – główna ulica dopasowywała się do bocznych. Teraz: kierunek docelowy z całej osi (kilka odcinków jednej ulicy razem; od 28.12.2026 z podziału linii na proste kawałki, `SGM` – wpis niżej),
  odchylenie droższe tym bardziej, im więcej linii i im dłuższa ulica (`dvG`, `dvW`, `DK`); najpierw układany jest szkielet z głównych ulic (`SKE`), dopiero potem reszta; na koniec `pchnij` przesuwa naraz całą część sieci po jednej stronie źle skierowanej ulicy (najtańszy przekrój sieci – `przekroj`), prostując
  od razu do 9 kolejnych odcinków. Dla głównych ulic (od ok. 4 linii) kosztowny jest już sam wybór niewłaściwego z dwóch sąsiednich kierunków (`dvG`, drugi parametr) – bez tego w dużych sieciach wynik zależał od przypadku: ten sam kod dawał Grunwaldzką raz na skos, raz poziomo.
  Zmianę wag sprawdzać na co najmniej czterech punktach startu (`D.seed`), nie na jednym wyniku. PUŁAPKI: przesunięta część trafia na węzły stojące w drodze – trzeba je zabrać ze sobą; po przesunięciu odcinki muszą dostać nowy przebieg (`move`), inaczej zostaje dawny łamany. Test: t/schkier.mjs (`osie >40°` ≤ ok. 1 %; `V=20` – lista, `GL=1` – najpierw główne ulice, `OS="A|B"` – wybrana ulica).
- **Schematy – Nowy Port (27.12.2026): przerwa w linii 10, ukośna 148, Terminal Promowy pod Nowym Portem – przyczyny dotyczyły wszystkich miast**:
  - *Przerwa na krańcu* (10 i 7: Zajezdnia → Władysława IV): w danych linia dojeżdża do jednego przystanku, a w przeciwną stronę odjeżdża z innego, więc odcinka między nimi nie ma w żadnym kierunku. Rdzeń dopisuje dojazd do przystanku odjazdu (do 700 m, najchętniej ulicą innych linii). W stylu „Mapa” tylko prawdziwą ulicą.
    Test: t/krance.mjs („urwane: 0”). PUŁAPKA: `D` w `schCore` nie zastępować nowym obiektem – testy dopisują do niego swoje pola.
  - *Boczna ulica na ukos do przystanku* (148): skrzyżowanie bliżej niż 170 m od przystanku było z nim sklejane zawsze; teraz nie, gdy z przystanku widać tę ulicę w innym kierunku niż ze skrzyżowania (`bok`, od ok. 22°).
  - *Miejsce po złej stronie wody*: położenie pilnowały tylko ulice, a drugi brzeg nie jest z nimi połączony w pobliżu. Teraz trzy najbliższe takie miejsca trzymane są po właściwej stronie (`RLN`, `RZ`), a przystanki na odcinku stoją obok przystanków, przy których są naprawdę (`SAS`; Gdańsk Brętowo przy Brętowo PKM),
    i w odstępach częściowo zależnych od odległości (nie w stylu „Klasyczny” – tam równe). Test: t/brzegi.mjs (`>60°` ≤ ok. 4 % par).
- **NetworkMaker, okno „Schemat” (27.12.2026)**: okienko postępu przy zmianie stylu istniało, ale pod oknem schematu (`.nmBusy` z-index 3000, `.mback` 5000) – teraz 5600; każda zmiana (styl, łączenie kolorów, „Generuj ponownie”) idzie przez jedno `redo()`, liczy się ostatni wybór, a postęp znika dopiero po wczytaniu rysunku.
  Okno prawie na cały ekran (`schBox`). Style: tylko Klasyczny i Mapa (decyzja użytkownika 28.12.2026: „Aktualny” usunięty, nie przywracać). Układ `cur` zostaje w `schCore`, bo z niego powstają schematy na mapie ZbiorkomInfo; w testach t/nm nadal jako STYL=cur. Test: t/nm/schokno.js.
- **Mapa – wybór całego rodzaju linii przenosił widok do Gdyni (27.12.2026)**: na schemacie po zmianie zestawu sprawdzana była tylko OSTATNIA linia z zaznaczonych (w Trójmieście gdyńska), a na zwykłej mapie rodzaj spoza widoku nie był pokazywany wcale. Teraz `mapFitIfOut` dostaje wszystkie właśnie zaznaczone linie
  (`MAP.hlNew`) i rusza mapą tylko, gdy żadnej z nich nie widać (`segIn` – także linia przechodząca przez widok bez punktu w środku). Test: t/kamera.js (C=, V=tel; „niezaliczone: 0”).
- **Schematy – pętelki i ślepe końcówki linii w miejscach bez przystanku (27.12.2026; 212 w Krakowie, 126 we Wrocławiu, N5A w Łodzi)**: węzeł przystanku leżał tuż obok skrzyżowania, więc linia mijała skrzyżowanie, zawracała i przecinała własny ślad; druga przyczyna – ostateczny znak przystanku stoi czasem bliżej skrzyżowania niż belki,
  od których zaczyna się rysowanie, i kawałek linii za znakiem zostawał. Teraz `bezOczek` skraca takie miejsca (do 360 jednostek, nigdy tam, gdzie linia ma przystanek) – przy budowie linii i jeszcze raz po ustawieniu znaków. PUŁAPKA: przystanek na zaokrąglonym zakręcie leży kilkadziesiąt jednostek obok łamanej – uchodził za „brak przystanku” i linia traciła pętlę razem z nim (Rosenfelder Str. w Berlinie); stąd zapas przy zakrętach (`od`) i kontrola na końcu (`dal`). Test: t/zawrotki.mjs (wszystkie miasta: do ok. 15 miejsc, każde z jedną linią – prawdziwe pętle uliczne i ciasne węzły; kilka linii w jednym miejscu = błąd).
- **Przeliczanie schematów**: ok. 60 min dla wszystkich miast (4 wątki, bez innych obciążających zadań obok – próby ulepszeń przerywa zegar); układ, w którym odcinki ulic leżą na sobie (`ovl` > 2), liczony jest jeszcze raz z innego punktu startu (do trzech powtórek) i zostaje najlepszy (`--powtorz=próg`); w dzienniku „na sobie n” i „(powtórki: n)”. Po przeliczeniu przejrzeć wiersze „na sobie” – więcej niż ok. 5 obejrzeć. Potem t/znaki.mjs (`poza linią` 0), t/zawrotki.mjs, t/krzyz.mjs, t/schkier.mjs, t/brzegi.mjs, t/krance.mjs, t/nasobie.mjs (linie różnych kolorów jedna na drugiej, ≤ ok. 0,7 ‰).
- **Schematy – znaczki kierunku `<<<<<` na odcinkach jednokierunkowych (wymaganie użytkownika 28.12.2026; mapa i NetworkMaker)**: pięć strzałek wewnątrz linii, białe albo czarne zależnie od jasności jej koloru, w równych odstępach. Liczy je JEDEN kod dla obu miejsc: blok między `/*ZNACZKI*/` i `/*ZNACZKI_END*/` w networkmaker/index.html
  (`schGeo`, `schTw` – którymi odcinkami linia jeździ też z powrotem, `schOne` – miejsca, `schZn` – rysunek), a schematy.mjs wycina go stamtąd (`dodaj`) i zapisuje w plikach mapy: `J` – znaczki, `C` – kolory z chwili liczenia, `s.o1` – przystanki jednokierunkowe, przy których trasa powrotna nie jest narysowana.
  Blok jest poza rdzeniem `schCore`, więc jego zmiana NIE przelicza układów: `node schematy.mjs data --limit=1` tylko dopisuje znaczki do gotowych plików (ok. 30 s). ZASADY: o jednokierunkowości decydują trasy z danych (także rzadsze, nienarysowane), nie sam rysunek; bez znaczka na przystanku i na numerze;
  przy scalonych liniach znaczek znika, gdy inna widoczna linia tego pasa jedzie tamtędy w drugą stronę. PUŁAPKI: (1) odcinek obok krańca bywa rysowany jako „tam i z powrotem” w obrębie jednej trasy (km 15, 18) – porównywać także z własną trasą; (2) odstęp grup w jednostkach rysunku, nie tylko w szerokościach linii
  (w sieci z cienkimi liniami grupy zlewały się w jeden wzór).
  Przy okazji – symbole przystanków: rdzeń zna tylko narysowane trasy, więc przystanek za końcem trasy narysowanej w jedną stronę dostawał strzałkę „jednokierunkowy”, choć dłuższe kursy jeżdżą tam i z powrotem (Konin, Kacze Buki; ok. 15 % strzałek). `dwukier` dopisuje `s.o0`, a strona (`smPrep`) takiej strzałki nie rysuje.
  Test: t/znaczki.mjs (wszystkie pliki, liczy niezależnie; po kilka miast naraz w osobnych procesach – ok. 15 s; „niezaliczone: 0”), t/nm/znaczki.js. PUŁAPKA testu: porównanie „ta sama ulica” miało złą skalę i dawało zawsze 0 błędów – test, który niczego nie znajduje, musi mieć kontrolę, że umie znaleźć (pierwszy wiersz wyniku).
- **Scalanie linii tego samego koloru nie działało na schemacie mapy (28.12.2026; Gdynia: szare trolejbusy 21, 23, 24, 29, 33 każdy osobno)** – przyczyna: wspólny pas dostawały tylko rzadkie autobusy, linie nocne i kolor z pliku przewoźnika; trolejbusy, tramwaje i linie z kolorem nadanym przez stronę (`autoColors`)
  zawsze miały własny pas, choć były w tym samym kolorze (59 schematów, we Wrocławiu i w Łodzi prawie cała sieć). Teraz pas = kolor, który widać: `kolory()` w schematy.mjs wycina funkcje kolorów z index.html i liczy je tak samo jak strona. ZASADA: nie pisać drugiej reguły kolorów ani pasów – brać `kolory()` (tak samo testy).
  Kolory `autoColors` nie mogą zależeć od tego, które miasta są wczytane (`SN_POS` liczone osobno dla obszaru), a schemat scalony ma je zapisane w pliku (`C`), żeby po zmianie danych pas nie rozpadł się na dwa kolory przed przeliczeniem. Nowy kolor linii = przeliczenie jej schematów scalonych.
  NetworkMaker łączył dobrze; klucz to teraz sam kolor (bez rodzaju kreski). Test: t/kolory.mjs (kolory z budowania = kolory na stronie), t/scalanie.mjs (udział długości, na której linie jednego koloru jadą tą samą ulicą osobno, ≤ 8 %), t/nm/scal.js.
- **Schematy – prostowane prawdziwe zakręty (28.12.2026; zgłoszenie: za Odrzańską Chałubińskiego i Sikorskiego mają być pionowo, Cieszyńskiego i Cebertowicza poziomo, od Przemyskiej na Ujeścisko poziomo, na Łostowice i Lawendowe Wzgórze pionowo)**.
  Przyczyny w `schCore`, dotyczyły wszystkich miast: (1) kierunek ulicy liczony był ze średniej kilku przystanków, więc dwa odcinki pod kątem prostym dawały jeden wspólny skos; (2) zakręt kosztował tyle samo, niezależnie od tego, czy jest na mapie, więc każdy był
  prostowany; (3) węzeł w miejscu zakrętu był potem usuwany jako zbędny (`dropB`); (4) `fit()` rozstawiał przystanki równo przez zakręt i lądowały na sąsiednim odcinku. Teraz: `SGM` dzieli przebieg każdej linii na proste kawałki o jednym z ośmiu kierunków
  (zmiana kierunku najchętniej na przystanku), zakręty wspólne dla linii korytarza (`c.fx`) dostają stały węzeł (`rz`), zakręt obecny na mapie kosztuje ułamek ceny (`GAM`, `bC`, `realT`), dwa prawdziwe zakręty po sobie nie są falą, a przystanki rozstawiane są osobno
  w każdym prostym kawałku; przystanek na zakręcie stoi na rogu (`c.cs`).
  - `POL` – swoboda wyboru kierunku: .55 kroku dla zwykłych ulic, .69 tylko dla prostej odnogi zakończonej krańcem, która biegnie prawie dokładnie między dwoma kierunkami (Przemyska – Łostowice, 63°). Większa swoboda dla wszystkich obracała długie ulice
    (w Gdańsku dziennym 3 % osi o ponad 40°). Wybór dalszego z dwóch sąsiednich kierunków od razu kosztuje wyraźnie (`dvG`) – bez tego linia 31 jechała od 3 Maja na północny wschód zamiast na wschód.
  - Koszt położenia bezwzględnego (`dspC`) wyłączony w fazie prób (`DSA=0`): trzymał w miejscu całe części sieci, więc nie dało się zrobić między nimi miejsca (Ergo Arena między Sopotem a Jelitkowem). O wzajemnym położeniu decydują `refC` i `relC`.
  - **Zbędne przecięcia powstające dopiero przy rozstawianiu (Warszawa: M2 dwa razy przez linię średnicową)** – starsza przyczyna: `room` sprawdzało, co się krzyżuje, już po przesunięciu osi wiązek w bok; szeroka wiązka najeżdżała wtedy na sąsiednią ulicę
    i takie najechanie było utrwalane jako skrzyżowanie. Teraz decyduje sam układ na siatce, sprzed przesunięć (`X0`).
  - **Linia urwana przed swoim przystankiem albo wystająca za jego znak (18 we Frankfurcie, 43 w Ostrawie, 24 i 33 przy Traugutta)** – starsza przyczyna w `bezOczek`: po skróceniu ślepego dojazdu na czubku zostawały dwa jednakowe punkty z zaokrągleniem i linia cofała się aż do skrzyżowania,
    a zabezpieczenie „nie oddalać od przystanku” cofało wszystkie skrócenia linii naraz i liczyło punkty innej linii tego samego pasa. Teraz czubek jest ostry, kończy się na belce, a cofany jest tylko niedozwolony krok. Test: t/czubki.mjs (0 w każdym mieście) i „poza linią” w t/znaki.mjs (0).
  - Strzałka „przystanek jednokierunkowy” na odcinku, na który linia wjeżdża i wraca tą samą ulicą w jednym kursie (nocna N65 do Dębogórza, od przebudowy 28.12.2026): `schOd` patrzył tylko na przeciwny kierunek linii – teraz `dodaj` w schematy.mjs pyta też `dwukier`. Test: t/znaczki.mjs (`mylące`).
  Test: t/zakrety.mjs (`zły kierunek >40°` ≤ ok. 7 % długości, `>65°` ≤ ok. 1 %, `zgubione` zakręty ≤ ok. 10 %; V=n – lista miejsc), potem t/schkier.mjs, t/krzyz.mjs, t/brzegi.mjs i testy NetworkMakera. Zmianę wag sprawdzać na kilku punktach startu (`D.seed`) i w dużych sieciach
  (gda_dzienne, waw_szyny, ber_szyny), nie tylko w zgłoszonym miejscu: pierwsza wersja poprawiała Chełm, a psuła Osowę.
- **S2 – trasa podstawowa Gdynia – Osowa, a Osowa – Wrzeszcz jako wariant (POWRACAŁO, przyczyna 28.12.2026)**: w pliku przewoźnika prawie każdy pociąg S2 kończy bieg w Gdańsku Osowej (przesiadka na drugi pociąg tej samej linii), a trasą podstawową
  zostawał najczęstszy przebieg – odcinek gdyński ma więcej kursów, więc przy każdym nowym pliku wygrywał. Dawniej ratował to podział linii na dwie części, wycofany na życzenie użytkownika. Teraz linia z przesiadką w środku trasy (`change` w `add_rail`,
  dziś tylko S2) ma w build_routes trasę podstawową złożoną z najczęstszych przebiegów obu części (`cz` w danych kierunku = numery tych przebiegów), także gdy całą trasą nie jedzie żaden pociąg. Gdy główny przebieg znów mija Osową w środku, działa zwykły wybór.
  Pociąg kończący w Osowej nie dostaje uwagi „Kurs do…”, a Osowa nie jest krańcem wariantu na mapie. Kursy, perony i godziny bez zmian (tablice pokazują prawdziwy cel pociągu). Minuty na liście przystanków i wydruku składa `mainOff`: przejazd +
  najczęstsze czekanie na przesiadkę + dalszy przejazd; licząc od samej Osowej – bez czekania. PUŁAPKI: przebieg `pats[0]` może nie mieć ani jednego kursu – nie brać z niego minut wprost (`mainOffsets(d,si)`, `mainOff`), a `perMain` pomija takie kierunki;
  nowe pary stacji potrzebują przebiegu po torach w reczne/kolej_tory.json (bez sieci wychodzą proste odcinki).
  Przy okazji: na schemacie opis zaznaczonej linii kolejowej podawał krańce ucięte na granicy miasta („Gdańsk Wrzeszcz – Gdynia Stadion”), bo `applyHL` wołał `mapCropSync` tylko na zwykłej mapie.
  Test: `python3 -I t/s2trasa.py KATALOG_DATA [DATA_SPRZED_ZMIANY]` („niezaliczone: 0”), t/s2ekran.js (P=, VP=390x844).
- **Sekcja „Hub” nazywa się „Home” (wymaganie użytkownika 29.12.2026)** – wszędzie, gdzie widać nazwę, także w tłumaczeniach i w adresie (`#home`; dawny `#hub` zamienia pierwszy skrypt strony). W kodzie, danych konta i ustawieniach komponentów zostaje
  klucz `hub` (nie zmieniać – od niego zależą zapisane układy). Widżety niezwiązane z transportem (kalendarz, zegary, pogoda, notatki, przypomnienia) są wyłączone, ale zostają w kodzie: `HUB_NT=false`, lista do pokazania zawsze przez `hubOk(t)`. Zapisanych na kontach
  notatek, przypomnień i układu NIE usuwać (`hubUI()` nie może filtrować `u.widgets` po `hubOk`). PUŁAPKA: styl „Kolumna” miał całą lewą kolumnę z tych widżetów – pusta kolumna chowana (`hubNoS`), ale w edycji musi zostać, bo jest w niej „Dodaj widżet”
  (edycja przełącza tylko klasę `hubEdit`, bez rysowania od nowa). Test: t/home.js („niezaliczone: 0”).
- **Trasy piesze w Połączeniach (29.12.2026; strona i aplikacja; blok `PIESZO` w index.html = `core/Pieszo.kt`, walknet.py V=3)** – przyczyny złych tras: (1) punkt i przystanek łączone z najbliższym WĘZŁEM sieci, a połowa długości dróg to odcinki > 60 m; (2) setki
  przystanków trafiały w kawałek sieci odcięty od reszty (Warszawa 415, Praga 546, Krynica 372); (3) czas z linii prostej, a nie z drogi; (4) ślepe końce chodników doklejane do 28 m, także przez tory; (5) przejście doklejone na początku albo końcu podróży nie liczyło się do
  godziny wyjścia. Teraz: punkt na drodze (kilka możliwych dojść, przekroczenie ulicy i torów kosztuje), sieć z rodzajem drogi (`k`) i przeszkodami (`b`: tory, rzeki, autostrady), koszt zależny od rodzaju (`PIE_W`), czas z prawdziwej długości, a przesiadki z przejściem
  liczone drugi raz z prawdziwym czasem. Zmiana reguły = oba miejsca. Sieć przelicza się sama na serwerze po zmianie `V`; gdy obszar się nie uda, zostaje poprzednia i jest uwaga kontroli „Sieć piesza”.
  Test: t/pieszo.js (A=miasta, VP=), t/walknet.py, zgodność z aplikacją: t/android/polaczenia.js + `PorownajPolaczenia`.
- **Pojazdy na mapie – koła w kolorze linii z numerem (29.12.2026, wymaganie; strona i aplikacja)**, strzałka kierunku na zewnątrz, linie z kwadratowym znakiem też jako koła. „Numer brygady przy numerze linii” w ustawieniach mapy tylko przy „Dla nerdów” (`ztm.vehBrig`, `vehBr`). „Pokazuj opóźnienie” w ustawieniach mapy (31.12.2026; strona `ztm.vehDm`, `vehDm`, `vehObok`; aplikacja `opoznieniaMin`, `obokNumeru`; domyślnie wyłączone): „+3” w tym samym polu co brygada („3 · +4”), pełne minuty, tylko przy opóźnieniu ≥ 1 min; test t/opozn.js, `*ZnakiMapy*`. Wymiary dalej
  tylko z `vhGeo`. Test: t/zoom/zpoj.js, t/brygset.js, aplikacja – `*ZnakiMapy*`.
- **S2, Gdańsk Osowa – w rozkładzie przyjazdy i odjazdy (wymaganie użytkownika 29.12.2026)**: tabela pokazywała tylko odjazdy, bo `departures()` pomija ostatni przystanek kursu, a pociągi z Gdańska kończą w Osowej bieg (dalej jedzie inny skład) – ich godzin nie było
  wcale. Teraz na stacji przesiadki linii z `cz` (`chgAt`, `depsChg`; oba kierunki) `depsTw` oddaje też przyjazdy (`x.ar`): niebieskie tło = przyjazd, zielone = odjazd, opis w uwagach (`CHG_TX`), pociąg jadący przez Osową dalej ma literę („Pociąg bezpośredni, bez
  przesiadki”). ZASADA: kto bierze godziny z `depsTw`, musi pominąć przyjazdy, gdy chodzi o odjazd (najbliższy kurs, ulubione w aplikacji); wydruk bez uwag nie ma kolorów, więc ma same odjazdy. Tablice, strona przystanku, łączenia i Takty biorą `departures()` – bez zmian.
  To samo w aplikacji (`core/Rozklad.kt`). Godzina przyjazdu = godzina z pliku przewoźnika (na ostatniej stacji przyjazd i odjazd są w nim równe). Test: t/s2osowa.js (VP=390x844, TH=dark, LANG_=de), `TZ=Europe/Warsaw node t/android/wzorzec.js` + PorownajRozklady.
  Zrzuty z aplikacji z polską nazwą w parametrze (`-Pnazwa="Gdańsk Osowa"`) tylko z `LC_ALL=C.UTF-8` – inaczej „ń” ginie i zrzut pokazuje inny przystanek. Gdy Maven Central odmawia pliku (429, „retry-after” na wiele godzin), ten sam plik jest w lustrze
  maven-central.storage-download.googleapis.com/maven2 – podmieniać adres skryptem `-I` poza repozytorium i porównać sumę SHA-1; ustawień projektu nie zmieniać.
  PUŁAPKA: wzorzec.js uruchomiony bez `TZ=Europe/Warsaw` liczy godzinę w UTC i wychodzą setki pozornych różnic w zaznaczeniu najbliższego kursu. t/tydzien.js ma wpisane daty z 26–27.12.2026 – po nich zgłasza 4 błędy także na starej wersji.
- **Kurs trwający po północy – „za 1440 min” i brak pojazdu (30.12.2026; strona)**: kurs z poprzedniego dnia rozkładowego (godziny ≥ 24:00) otwarty po północy porównywany był z godziną bieżącą bez odjęcia doby. Teraz `runDay()` przesuwa taki kurs o −1440. Test: t/polnoc.js.
- **„Widok domyślny” (wymaganie użytkownika 29.12.2026; strona i aplikacja)**: Home, Rozkłady, Tablica (= Odjazdy), Mapa. Strona: `ztm.start` (`startSeg`, w panelu ustawień każdej sekcji i w ustawieniach tablicy; wspólne dla konta), sekcja otwierana przez `START_V` ustalane w skrypcie migawki
  (musi być tam, bo migawka pierwszego otwarcia pyta, co się otworzy). Działa tylko przy otwarciu strony bez adresu sekcji lub linii – odświeżenie zostawia otwartą sekcję; bez wyboru jak dotąd (telefon z kontem – Home, inaczej ostatnia sekcja z 12 godzin). Kierowca zaczyna od mKomputera, więc ustawienia nie ma.
  W aplikacji osobne ustawienie telefonu (domyślnie Home), niezależne od strony. Test: t/start.js.
- **Komunikaty przy przyciskach na stronie (30.12.2026; `btnSt`, `msgErr`, `errAt`, `okTick`)** – ok. 25 miejsc miało własny `<span class="accMsg">` obok przycisku; zasada w „Wymagania użytkownika”. `put(zmiana, element, bez ✓)` w Zarządzaniu sam pokazuje wynik przy elemencie (`put.e` = treść błędu).
  PUŁAPKI: `order:-1` tylko w wierszu przycisków (`.accRow>.accMsg`) – w tabelach i kolumnach flex błąd lądował na samej górze; ramka błędu musi wygrać z ramką zaznaczonego pola (`:not(#_)`); widok rysowany od nowa po zapisie gubi stan przycisku – `btnSt` wołać na NOWYM przycisku;
  logowanie rysowało okno od nowa i kasowało wpisany login – `accRender` przenosi wpisane wartości, a po zalogowaniu czyści okno (hasło nie zostaje w dokumencie). Test: t/stany.js (VP=390x844 TH=dark LG=de).
- **Zaokrąglenia na stronie i w NetworkMakerze (30.12.2026)** – blok „ZAOKRĄGLENIA” na końcu `<style id="fx2612">` i na końcu arkusza NetworkMakera. Pułapki:
  - `overflow:clip` na elemencie, który się przewija, wyłącza przewijanie (tabela w „Dodaj konto” – wykrył to dopiero t/oknaciete.js). `overflow:auto` też przycina do zaokrąglenia, więc `clip` tylko tam, gdzie nic się nie przewija; `hidden` tworzy kontener przewijania i psuje przyklejone nagłówki.
  - Kolorowa kreska z lewej (komunikaty) jako `border-left` przy zaokrągleniu wygina się w łuk – jest tłem (`background-image` z `--kr`, `background-origin:border-box`). W regułach tych elementów pisać `background-color`, nie `background` – skrót kasuje kreskę.
  - Przycisk doklejony do pola albo panel leżący na mapie zasłania zaokrąglony róg – zaokrąglać oba. Rząd stykających się przycisków: tylko końce rzędu.
  - Migawka przeładowania (`snapTake`) kopiuje elementy bez rodziców – przycięcie do zaokrąglonego przodka przez `clip-path` (`rgs`, `c.k`); bez tego przy odświeżaniu wracały ostre rogi. Test: t/przelad.js.
  - Schematy: numery linii w `schCore` bez zmian, zaokrąglany jest tylko rysunek (odcisk rdzenia ten sam – nic się nie przelicza).
  - Przy okazji: „i” na mapce mKomputera było widoczne nad otwartym panelem (Menu, Komunikaty) – `.mkMap{isolation:isolate}`.
  Test: t/rogi.js (VP=, TH=dark, ADM=1, F=stany – „ostre: 0”; działa kilka minut, dzielić przez VP i F) i t/nm/rogi.js.
- **Nazwy przystanków zmieniane w innych językach (30.12.2026; strona)** – ok. 60 nazw w każdym języku („Zamek” → „Castle”, „Głosków” → „Voiceków”, „Kobylnica/Stacja” → „…/Station”). Dwie przyczyny: jednowyrazowe fragmenty w `PHRASES` (podmieniane wewnątrz każdego tekstu) i nazwy równe słowu interfejsu z `ROWS`.
  Teraz `build_i18n.py` zatrzymuje się na jednowyrazowym wpisie w `PHRASES`, a tekst równy nazwie przystanku wczytanych miast zostaje bez zmian (`trStop`, `trEl`); wyjątkiem są miejsca z listy `TR_UI` (wybór miasta, liczby, miejscowości) – nowe miejsce interfejsu ze słowem, które bywa nazwą przystanku,
  dopisać tam albo tłumaczyć wprost przez `trS`. Test: t/nazwyjez.js („zmienionych 0” dla 35 tys. nazw w 6 językach).
- **Schematy – węzły przesiadkowe, zawijasy i przystanki po złej stronie skrzyżowania (30.12.2026; strona, aplikacja i NetworkMaker)**. Wymagania użytkownika: stacja i przystanki przy niej (Gdańsk Brętowo i Brętowo PKM, Gdańsk Śródmieście i Śródmieście SKM) to na schemacie
  jeden węzeł; ulice jednokierunkowe, przy których przystanek obsługiwany jest w obu kierunkach (Rynek w Tyliczu), to jedna prosta trasa; przystanki przed i za skrzyżowaniem oraz naprzeciw siebie tak jak w rzeczywistości (Urząd Miejski – linie 10 i 12 – Nowe Ogrody; Dworzec PKS i Dworzec Główny na jednej wysokości).
  - *Węzły* (`wezly`, `nazwaW` w schematy.mjs): łączy nazwa po odjęciu miasta i słów „stacja, PKP, SKM, Dworzec, Bahnhof…” oraz odległość (do 350 m); przystanki, na których staje ta sama linia, zawsze osobno. W pliku pole `w` (po jednym słupku każdego przystanku), a `n` = „nazwa na schemacie / pozostałe nazwy”
    – szukanie po nazwie zawsze po częściach (`split(' / ')`). Strona: `smNode`, `openStopPop(…,uz)`; aplikacja: `Schemat.znak`, `odpowiednik`, `Miasto.wezel`, `PanelPrzystanku(w)`. Odjazdy każdego przystanku węzła łączyć z danymi na żywo OSOBNO (`join`) – inaczej odjazdy na żywo tramwajów wypierały pociągi, które są tylko w rozkładzie.
    Okienko węzła (wymaganie użytkownika 30.12.2026; strona `openStopPop(…,uz,sel)`, `mpNode`, `mpShort`, aplikacja `PanelPrzystanku`, `WyborZWezla`, `Schemat.krotko`): pod nazwą przełącznik „Wszystkie” | ikony pojazdów każdego przystanku; napis obok ikony tylko, gdy dwa przystanki mają
    te same ikony (samo to, czym różni się nazwa: „Morska”). Za wyborem idą odjazdy, nazwa z przejściem do przystanku (przy „Wszystkie” go nie ma) i zaznaczone linie; wybór trwa do zamknięcia okienka, także przez kurs i stronę przystanku (`MAP.popAt.sel`, `StanMapy.zWezla`).
    PUŁAPKI: kolejność list odjazdów musi być kolejnością przełącznika (w zespole mapy stacja bywa pierwsza – ikona pociągu pokazywała tramwaje); klasa `.mpW` jest zajęta (ramka i zaokrąglenie).
    W NetworkMakerze stacje nie łączą się same (użytkownik nazywa przystanki sam). Test: t/wezly.mjs (V=1 – lista), t/wezel.js (okienko; V=tel, C=, N=, SCH=katalog), `*TestSchematu*`.
  - *Przyczyny zawijasów w `schCore`*: (1) węzeł drobny ulicy trafiał na przebieg torów biegnących 40 m obok (Urząd Miejski) – linie mają teraz `tr` (0 ulica, 1 kolej, 2 metro, 3 prom) i tory nigdy nie są tą samą ulicą co jezdnia; (2) dwie ulice jednokierunkowe między tymi samymi miejscami rysowane jako oczko – teraz jedna trasa, gdy oba kierunki
    stają przy tych samych przystankach; (3) węzeł przesiadkowy był na siatce jednym punktem, więc tory i ulica biegnące obok siebie schodziły się w nim i rozchodziły – `prosto()` (po ułożeniu siatki) daje im osobne miejsca do 2 oczek od siebie, o ile liczba skrzyżowań z każdą ulicą się nie zmienia; długi znak obejmuje oba.
  - PUŁAPKI osobnych miejsc: (a) `room` pomijał pary ulic ze wspólnym węzłem – przy osobnych miejscach trzeba je pilnować jak zwykłe ulice (`osob`, `wsp`), inaczej linia 31 w Sopocie była po złej stronie torów; (b) ulica, która naprawdę przecina tory w węźle, przecina je dalej przy znaku, a następny przystanek stoi dopiero za torami
    (`uk`, `ux`; Karwiny: Nałkowskiej wypadało na torach); (c) dwa sąsiednie węzły trzeba przesuwać naraz (`okno`) – poprawiony jeden dawał zygzak do drugiego; (d) po rozsunięciu sieci miejsca wyznaczane są od nowa z zapamiętanych (`WIN`), nie szukane jeszcze raz.
  - *Kolejność przystanek – skrzyżowanie*: położenie skrzyżowania na ulicy liczone było z udziału długości odcinków (błąd do 100 m) – teraz dokładne miejsce z mapy (`c.xs[i].g`), a przystanek nigdy nie stoi tuż przy skrzyżowaniu (nazwa leżała na linii poprzecznej). *Naprzeciw*: przystanek po drodze staje na wysokości najbliższego przystanku
    równoległej ulicy; miejsce znaku w węźle znane jest dopiero po narysowaniu, więc rysunek ostateczny powstaje dwa razy (`KFP`, `rys`), a sąsiednie przystanki się rozsuwają – bez tego przesunięcie było cofane. Test: t/kolejnosc.mjs (`po złej stronie` ≤ ok. 0,5 %).
  - Styl „Mapa” NetworkMakera ma zostać identyczny: `t/nm/zgodne.js stara.html nowa.html wejscie.json` z `style:'map'` bez `w` i `tr`.
  - *Naprzeciw siebie* – według słupków, nie środka zespołu (`units[].p` ze schematy.mjs, `ZS` w `schCore`): z przystankami autobusowymi środek Dworca Głównego leży 150 m dalej i Dworzec PKS przestawał być „naprzeciw” (układ dzienny Gdańska). Wyrównany przystanek może zbliżyć sąsiednie do tego, co zajmują nazwy (`wys`), nie do stałych 46 jednostek.
    Przystanku stojącego na prawdziwym zakręcie nie da się przesunąć – wtedy inny punkt startu. Zmiana nie dotyczy NetworkMakera (identyczne). 30.12.2026 policzony nią tylko gda_dzienne, reszta oznaczona `--przepisz`
    (sprawdzone na 10 układach innych miast: różnice przypadkowe), więc przeliczy się sama przy zmianie sieci.
  - *Powtarzanie układu* (`licz` w schematy.mjs): ocena to ulice leżące na sobie + 3 × linia cofająca się po własnym śladzie poza przystankiem (`czubki`, ta sama funkcja co w t/czubki.mjs; w dzienniku „cofki”; 4 linie przy Baseler Platz we Frankfurcie) – powyżej 2 układ liczony jest jeszcze raz.
    Zły układ jednego miasta: `node schematy.mjs data miasto_zestaw --start=4 --wszystko --wyjscie=KATALOG` (inny punkt startu), porównać i skopiować gotowy plik do data/schemat – bez zmiany rdzenia.
  - *Podgląd bez przeglądania strony*: `node t/schpodglad.mjs plik.json wynik.png ["Przystanek"|all] [zasięg] [szerokość]`. PUŁAPKA: linia bazowa nazwy to `y + fs*.92` (jak w `smDraw`) – podgląd bez tego pokazywał nazwy na liniach, choć na stronie były dobrze.
  - **Muszyna, linia 3 przekraczała Poprad dwa razy (przyczyna)**: przystanek Majdan (`km38`) miał zgadnięte położenie na drugim brzegu, a po przeniesieniu przystanku stare `legs` zostają i prowadzą w dawne miejsce. Autobus jedzie do Majdanu i wraca tym samym mostem. Po każdej zmianie położenia przeliczyć wszystkie `legs` tego przystanku.
    Test: t/kmlegi.py (początek i koniec każdego odcinka przy swoim przystanku). Do sprawdzenia: położenia przystanków w Miliku (km0, km26–km31) i Andrzejówce wyglądają na niedokładne.
- **Znaki linii przy krańcach i linia urwana przed znakiem przystanku (30.12.2026; schemat, zwykła mapa, aplikacja, NetworkMaker; wymagania użytkownika)**:
  - *Kolejność numerów* jak w sekcji Rozkłady: rodzaje po kolei, S… przed innymi pociągami, numery rosnąco (dawniej według identyfikatora jako tekstu: „10” przed „2”, R11 przed S2). Jedno źródło – `sections()`: `lineOrd` (index.html), `kolejnosc` (schematy.mjs, pole `o` linii w `schCore`), `Sections.kolejnosc` (aplikacja);
    w Krynicy i Nowym Sączu autobusy razem, po numerach (sekcje są tam według przewoźników, czego przy krańcu nie widać). W NetworkMakerze ranga liczona w `DL`.
  - *Odwrócony znak* (biały, ramka i numer w kolorze linii) – przystanek, na którym kończy część kursów linii (12 – Strzyża PKM). Na schemacie tylko przy co najmniej 18 % i 5 kursach dziennie w jednym kierunku (`SKR`, `skrocone`; raz pokazany znika dopiero poniżej 13 %, żeby wahania o jeden kurs nie przeliczały schematu),
    bez zjazdów do zajezdni i bez stacji przesiadki w środku trasy (S2, Osowa – nie ma jej w `ve`). W pliku schematu OSOBNE pole `gs`, nie `g`: starsza wersja aplikacji pokazałaby kraniec, którego nie ma. Na zwykłej mapie jak dotąd każdy kraniec wariantu.
  - *Linia 12 urwana przed Strzyżą PKM* – obok kończyła się jedna linia i zaczynała druga, więc 12 zmieniała miejsce w wiązce tuż przed znakiem, skosem zasłoniętym przez tory. Teraz zmiana miejsca wypada pod samym znakiem (blok tuż przed `return{ST,PA,…}` w `schCore`), jeśli znak zakrywa oba miejsca.
    Jeden znak nie zostaje sam w drugim rzędzie, a rząd znaków dotykający linii jest od niej odsuwany (`od_`).
  Test: t/znakikr.js (A=miasta, V=tel, TH=dark, P=, L=, SCH=katalog; „niezaliczone: 0”), `*TestSchematu*`, kolejność aplikacji ze stroną – `kol` w t/android/polaczenia.js + `PorownajPolaczenia`.
- **Gdańsk 4 narysowana ze Strzyży PKM zamiast z Jelitkowa (30.12.2026)**: trasę podstawową wyznaczały wszystkie kursy, także wyjazdy z zajezdni. W rozkładzie świątecznym jest ich więcej (44) niż zwykłych kursów z Jelitkowa (33). Teraz liczą się zwykłe kursy, chyba że stanowią mniej niż 25 %
  (linia 11 – prawie wszystkie oznaczone „z zajezdni”, bo kończy przy niej). Dotyczyło też pg17, hh2, gz273, ldN4B. Kursy i godziny bez zmian. Test: `ZTRIPS=trips.json python3 t/miasto_build.py gda plik.zip` starą i nową wersją – w Gdańsku różni się tylko trasa podstawowa linii 4.
- **„Scalaj kierunki” w aplikacji (30.12.2026, wymaganie; Ustawienia → Mapa, `Stan.scalaj`, domyślnie wyłączone, tylko w telefonie – jak `ztm.mapMgDir` na stronie)**: na schemacie plik układu bez „-o” (`SpisSchematow.klucz(…, scal)`), na mapie przy jednej zaznaczonej linii w obu kierunkach `core/Scalanie.kt` = `mergeDirs` ze strony (457 linii, 0 różnic).
  Linie tego samego koloru na zwykłej mapie mają wspólną kreskę zawsze, na stronie i w aplikacji (`g` w `parCourses` i `ParLine`) – przełącznik tego nie zmienia. Zmiana `mergeDirs` = zmiana w `Scalanie.kt`. Test: `node t/android/scalanie.mjs wynik.json` + `PorownajScalanie`, `*TestSchematu*` (scalone), `SCAL=1` w RysujWiazki.
  PUŁAPKA testów: po pobraniu nowych danych `s.miasto` to nowy obiekt – nie trzymać `m` z początku testu.
