# UT61D+ Connect

<img src="docs/icon.webp" width="128" alt="Ikona UT61D+ Connect" />

Natywna aplikacja na Androida do komunikacji z multimetrem cyfrowym **UNI-T UT61D+** przez USB OTG. Umożliwia odczyt pomiarów na żywo, wizualizację przebiegów, rejestrowanie serii oraz analizę i eksport danych bez komputera.

**Technologie:** Kotlin · Jetpack Compose · Material 3 · Android USB Host API · Coroutines · StateFlow

Plan kolejnych wydań i lista TODO: **[Roadmapa](ROADMAP.md)**.

## Funkcje

| Funkcja | Opis |
| --- | --- |
| Pomiar na żywo | Odczyt wartości, jednostki, AC/DC oraz flag AUTO, HOLD, MIN/MAX, REL i baterii. |
| Tryby miernika | Napięcie AC/DC, prąd, rezystancja, częstotliwość, wypełnienie, pojemność, temperatura, dioda, ciągłość i NCV. Dostępne tryby zależą od miernika. |
| Wykres | Do 3600 odczytów, okna czasowe, zoom, przesuwanie, kursory A/B, średnia krocząca i statystyki. |
| Alarmy progowe | Progi, histereza, opóźnienie, sygnalizacja, dziennik zdarzeń i wyzwalanie rejestracji. |
| Rejestrator automatyczny | Rejestracja na czas 10 s–4 h, interwał 1–60 s, automatyczny zapis do archiwum. |
| Statystyki | MIN i MAX bieżącej jednorodnej serii, średnia ostatnich 100 ramek i licznik odebranych pomiarów. |
| Inteligentne jednostki | Kompatybilne zakresy (np. Ω/kΩ/MΩ, V/mV, Hz/kHz) są przeliczane dla wykresu, statystyk i alarmów bez utraty historii. |
| Pauza pomiarów | Wstrzymanie odpytywania miernika i rejestracji bez odłączania USB. |
| Snapshot | Zapis pojedynczego odczytu z datą, godziną, jednostką i flagami. |
| Projekty i sesje (zaawansowane) | Nazwy, notatki, wyszukiwanie, znaczniki na zapisanym wykresie, eksport JSON. |
| Zapis serii | Bufor do 20 000 ramek; trwałe archiwum i ponowne otwieranie zapisanych przebiegów. |
| Eksport | CSV z kompletnymi danymi zapisanej serii oraz PNG wybranego segmentu wykresu. |
| Ciągłość | Kolorowa kontrolka odpowiadająca odebranej rezystancji w trybie ciągłości. |
| Diagnostyka | Konsola USB RAW z raportami HID, ramkami UART i wynikami wysyłania. |
| Samouczek | Ekran powitalny z instrukcją krok po kroku, możliwość ukrycia i ponownego otwarcia. |
| Ustawienia | Tryb podstawowy lub zaawansowany, motyw, wielkość tekstu i samouczek. |
| Duży odczyt | Dotknij wyświetlacza, aby otworzyć pełnoekranową wartość z pauzą i snapshotem. |
| Aktualizacje | Automatyczne sprawdzanie wydań w GitHub; pobieranie i weryfikacja APK, instalacja za zgodą użytkownika. |

## Zgodność sprzętowa

- Multimetr: **UNI-T UT61D+** (rodzina UT61+, protokół binarny; nie mylić ze starszym UT61D).
- Kabel USB HID z układem WCH CH9329: **VID 0x1A86, PID 0xE429** (`WCH UART TO KB-MS_V1.8`), UART 9600 8N1.
- Telefon lub tablet z Androidem 8.0 (API 26) lub nowszym i obsługą USB Host/OTG.
- Adapter OTG umożliwiający transmisję danych, jeśli wymagany przez urządzenie.

Działanie odczytu napięcia DC na baterii zostało potwierdzone na rzeczywistym mierniku z kablem CH9329. Pozostałe tryby i nowsze funkcje wymagają dalszych prób na sprzęcie. Przewody z prawdziwym portem szeregowym mogą korzystać z biblioteki USB Serial; nie zaimplementowano oddzielnych transportów HID CP2110 ani CH9325.

## Pobierz aplikację (APK)

**[Najnowsze wydanie APK](https://github.com/Wojtekadamski/UT61D__connect/releases/latest)**
Po poprawnym zakończeniu automatycznej kompilacji na GitHub Actions wydanie zawiera instalowalny `UT61D-Connect.apk` oraz plik sumy kontrolnej SHA-256. Pobierz APK na telefon lub tablet z Androidem i otwórz go w systemowym instalatorze; może być potrzebne zezwolenie na instalację aplikacji z wybranego źródła.

Od wydania 1.4 APK jest podpisywany stałym kluczem wydawniczym. Starsze wydania GitHub i kompilacje debug z Android Studio mogą mieć inny certyfikat, dlatego pierwsze przejście na wydanie 1.4 może wymagać odinstalowania aplikacji. Najpierw **wyeksportuj ważne zapisane pomiary do CSV**, ponieważ odinstalowanie usuwa prywatne archiwum. Kolejne wydania podpisane tym samym kluczem powinny aktualizować się bez usuwania danych.

### Aktualizacje w aplikacji

Po uruchomieniu aplikacja sprawdza metadane `update.json` najnowszego wydania przez HTTPS; ręczne sprawdzenie jest również dostępne w **Ustawienia → Sprawdź aktualizacje**. Jeśli istnieje nowsza zgodna wersja, wybierz **Pobierz**, a następnie **Zainstaluj**. Aplikacja porównuje rozmiar, SHA-256, kod wersji, identyfikator pakietu i certyfikat APK. Android wymaga potwierdzenia instalacji; jeśli poprosi o zezwolenie z tego źródła, włącz je i wróć do okna aktualizacji. Zapisz bieżącą serię przed instalacją, ponieważ proces aplikacji zostanie zamknięty.

### Podpisywanie wydań (jednorazowa konfiguracja dla właściciela repozytorium)

Wygeneruj dedykowany klucz PKCS12 poza repozytorium, z aliasem `ut61d`, np. używając `keytool` z JDK 21:

```powershell
& "$env:ProgramFiles\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v -keystore "$env:USERPROFILE\ut61d-release.p12" -storetype PKCS12 -alias ut61d -keyalg RSA -keysize 3072 -validity 10000
```

W [GitHub Actions Secrets](https://github.com/Wojtekadamski/UT61D__connect/settings/secrets/actions) dodaj dwa sekrety repozytorium:
- `ANDROID_RELEASE_KEYSTORE`: zawartość pliku PKCS12 w Base64 (PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\ut61d-release.p12")) | Set-Clipboard`).
- `ANDROID_RELEASE_PASSWORD`: ustawione hasło klucza i magazynu.

Nie zapisuj klucza ani hasła w Git; zabezpiecz kopię zapasową klucza. GitHub Actions nie publikuje APK, jeśli sekretów brakuje, certyfikat zmienił się względem poprzedniego oficjalnego wydania lub kod wersji nie wzrósł. Przy każdym nowym wydaniu zwiększ `versionCode` i `versionName` w `app/build.gradle.kts`; workflow tworzy tag `v<versionName>` i weryfikuje sumę oraz podpis.

Stan kompilacji: [GitHub Actions](https://github.com/Wojtekadamski/UT61D__connect/actions/workflows/android-apk.yml).

## Uruchomienie

### Wymagania deweloperskie

- Android Studio z obsługą konfiguracji Gradle projektu.
- Android SDK Platform 37 (`compileSdk = 37`, `targetSdk = 36`, `minSdk = 24`; CH9329 wymaga API 26).
- Gradle Wrapper dostarczony w repozytorium.

### Instalacja z kodu źródłowego

```bash
git clone https://github.com/Wojtekadamski/UT61D__connect.git
cd UT61D__connect
```

Otwórz folder w Android Studio, wykonaj **Sync Project with Gradle Files** i uruchom konfigurację **app** na urządzeniu.

Jeśli masz już lokalną kopię na gałęzi rozwojowej, najpierw zachowaj ewentualne własne zmiany, następnie:

```bash
git fetch origin
git switch master
git pull --ff-only
```

### Debugowanie bezprzewodowe

Na Androidzie 11 lub nowszym można używać ADB przez Wi-Fi, pozostawiając port USB wolny dla miernika:

1. Połącz komputer i urządzenie z tą samą siecią Wi-Fi.
2. Włącz **Opcje programisty → Debugowanie bezprzewodowe**.
3. W Android Studio wybierz **Pair Devices Using Wi-Fi** i sparuj urządzenie kodem lub QR, jeśli nie jest już sparowane.
4. Wybierz urządzenie i kliknij **Run ▶** (Shift+F10).

### Połączenie z miernikiem

1. Podłącz moduł komunikacyjny do UT61D+, a kabel USB do telefonu/tabletu przez OTG.
2. Włącz miernik. Jeśli na LCD nie ma symbolu transmisji **S**, przytrzymaj przycisk **Hz%/USB**.
3. W aplikacji kliknij **Skanuj**, wybierz urządzenie `1A86:E429`, a następnie **Połącz**.
4. Przyznaj aplikacji dostęp do USB. Dla kabla CH9329 prędkość 9600 8N1 zostanie ustawiona automatycznie.
5. Pierwszą próbę wykonaj na baterii AA w trybie DC V i porównaj odczyt z LCD miernika.

## Korzystanie z aplikacji

### Ekran powitalny i ustawienia

Przy uruchomieniu aplikacja wyświetla samouczek: połączenie USB, uruchomienie pomiarów, wykresy i eksport danych. Można go zamknąć przyciskiem **Rozpocznij pomiary**, a opcja **Nie pokazuj przy następnym uruchomieniu** wyłącza automatyczne wyświetlanie.

W prawym górnym rogu znajduje się przycisk **Ustawienia**. Pozwala wybrać:
- **Tryb zaawansowany** (domyślnie wyłączony). Tryb podstawowy pokazuje główny odczyt, prosty wykres, historię i zapisy. Włączenie trybu zaawansowanego udostępnia alarmy, rejestrator, interaktywną analizę oraz USB RAW i parametry sterownika. Aktywne alarmy/rejestracja i nieudany zapis pozostają dostępne do zatrzymania/ponowienia również po wyłączeniu trybu. Dotknij pola głównego odczytu, aby powiększyć go na pełny ekran. Lista USB automatycznie znika po nawiązaniu połączenia i wraca po rozłączeniu; w trybie zaawansowanym można ją rozwinąć ręcznie.
- motyw systemowy, jasny lub ciemny,
- wielkość tekstu 85%, 100%, 115% lub 130% względem rozmiaru systemowego,
- pokazywanie samouczka przy uruchomieniu lub otwarcie go natychmiast.

Ustawienia są zapisywane lokalnie i mają skutek od razu. Przywracanie domyślnych ustawień nie usuwa pomiarów.

### Pomiar i wykres

- Zakładka **Historia** pokazuje ostatnie 100 odczytów i aktualne statystyki.
- W trybie zaawansowanym **Wykres** przechowuje do 3600 ostatnich ramek zgodnego rodzaju pomiaru (historia tekstowa nadal 100); przyciski **Pełny ekran** i **Wstrzymaj widok** ułatwiają analizę.
- Wybierz okno 1/5/15/60 min lub całość. Uszczypnij wykres, przesuwaj go poziomo albo użyj przycisków −/+ i strzałek. **Śledź** powraca do najnowszych danych.
- **Kursory**: dotknij kolejno pozycji A i B, by wybrać najbliższe rzeczywiste próbki i obliczyć Δt, Δ wartości oraz zmianę w czasie; statystyki A–B dotyczą wybranego przedziału. **ŚR 10** pokazuje średnią kroczącą z maks. 10 ostatnich próbek, z zachowaniem przerw. Pod wykresem wyświetlane są statystyki widocznego okna (MIN, MAX, średnia, odchylenie standardowe populacji).
- Na mniejszych ekranach zakładki znajdują się nad treścią. **Pomiary** zawierają przewijane kontrolki i historię, a **Wykres** korzysta z całej dostępnej powierzchni. Przy małej wysokości można przewinąć wykres zamiast zmniejszać obszar rysowania.
- Oś X przedstawia czas, oś Y wartość w jednostce miernika. Zmiana kompatybilnego zakresu nie resetuje statystyk ani wykresu: wartości są przeliczane do jednostki najnowszego odczytu. Zmiana rzeczywistej funkcji, AC/DC lub REL rozpoczyna nową jednorodną serię.
- OL oraz dłuższe przerwy w danych pozostawiają przerwę w linii.
- **Pauza / Wznów** zatrzymuje lub wznawia rzeczywiste odpytywanie miernika. Pauza widoku wykresu nie przerywa rejestracji.

### Alarmy i automatyczny rejestrator

- **Alarm progowy**: po połączeniu miernika wybierz dolny lub górny próg (albo oba), w bieżącej jednostce i trybie AC/DC. Możesz włączyć dźwięk i wibrację. Przycisk **Test dźwięku i wibracji** pozwala je sprawdzić bez przekraczania progu; dźwięk korzysta z osobnej systemowej głośności alarmów (nie powiadomień). Przekroczenie jest oznaczane kolorem i sygnalizowane raz przy wejściu w daną strefę; powrót do zakresu umożliwia kolejny alarm. Kompatybilne jednostki są przeliczane na jednostkę konfiguracji progu. Zmiana rzeczywistej funkcji, brak świeżego odczytu i HOLD wstrzymują ocenę. Jest to alarm pomocniczy, nie zabezpieczenie elektryczne.
- **Histereza** określa, o ile odczyt musi cofnąć się od progu, zanim alarm się skasuje. **Opóźnienie wyzwolenia** 0–300 s wymaga kolejnych aktualnych odczytów poza progiem; HOLD, brak odczytów lub inna funkcja resetują odliczanie. Dziennik zachowuje ostatnich 500 potwierdzonych zdarzeń, również po ponownym uruchomieniu; można go wyeksportować do CSV.
- W ustawieniach alarmu zaznacz **Rozpocznij rejestrację po alarmie**, wybierz czas i interwał. Potwierdzone przekroczenie uruchamia rejestrator, jeśli nie ma aktywnego lub oczekującego zapisu; pierwsza próbka jest zapisana z odebranej ramki. Alarm pozostaje pomocniczy. Opcjonalnie rejestrację wyzwoloną alarmem można automatycznie zakończyć po potwierdzonym powrocie do zakresu; limit czasu nadal obowiązuje.
- **Rejestrator**: wybierz czas sesji od 10 s do 4 h oraz odstęp między zapisywanymi próbkami 1–60 s. Program zapisuje wyłącznie odebrane ramki, nie tworzy brakujących próbek. Po upływie czasu, ręcznym zakończeniu lub rozłączeniu USB zapis trafia automatycznie do **Zapisane** jako „Rejestracja automatyczna” (CSV/PNG jak zwykła seria).
- Rejestrator jest niezależny od bufora ręcznego. Pauza pomiarów zatrzymuje odbiór próbek, lecz zaplanowany czas sesji nadal płynie. Ekran pozostaje włączony podczas aktywnej sesji. Pozostaw aplikację otwartą: nie jest to usługa działająca w tle, a dane niedokończonej sesji są w pamięci. Przy błędzie zapisu użyj **Ponów zapis**, zanim zamkniesz aplikację.

### Profile i stabilność (tryb zaawansowany)

- W panelu pomiarów wybierz **Więcej → Profile pomiarów**. Zapisz bieżącą konfigurację rejestratora i opcjonalnie alarmu oraz testu stabilności pod własną nazwą. Profile są przechowywane lokalnie; wczytanie ustawia parametry, ale nie uzbraja automatycznie alarmu i nie zaczyna nagrywania. Najpierw zakończ aktywny alarm lub zapis.
- **Więcej → Test stabilności** pozwala podać okno 3–60 s i maksymalną dopuszczalną różnicę MAX−MIN w jednostce odczytu. Stabilność jest potwierdzana tylko dla pełnego okna z co najmniej trzema rzeczywistymi, ważnymi próbkami; zmiana funkcji, HOLD, OL lub przerwy nie potwierdzają stabilności. Przeliczenia kompatybilnych jednostek działają automatycznie. Nie jest to pomiar dokładności urządzenia.

### Testy pomiarowe (tryb zaawansowany → Więcej)

- **PASS/FAIL**: podaj wartość nominalną i tolerancję procentową lub bezwzględną. Wynik obliczany jest z aktualnych, zgodnych odczytów, także po zmianie zakresu.
- **Auto Hold / Auto Snapshot**: ustaw czas stabilności i dopuszczalny MAX−MIN; uzbrój jeden automatyczny pomiar. Tylko nowe rzeczywiste próbki po uzbrojeniu mogą wyzwolić akcję. Auto Hold zamraża wyłącznie odczyt na ekranie (USB, alarmy i rejestrator nadal działają); Auto Snapshot zapisuje dokładną ramkę do archiwum. Użyj „Wznów wyświetlacz”, aby wrócić do odczytu na żywo. W razie błędu możesz ponowić zapis.
- **Odniesienie**: zapisz aktualny odczyt i obserwuj różnicę oraz procent odchylenia bez zmieniania surowych danych. Dla kompensacji przewodów w trybie Ω odłącz badany obwód od zasilania i zmierz same zwarte przewody; sprzętowy REL musi być wyłączony. To obliczenie pomocnicze, nie kalibracja.

### Zapis i eksport

- **Snapshot** zapisuje pojedynczy ostatni odczyt.
- **Zapisz serię** zapamiętuje cały bieżący bufor do 20 000 pomiarów. Zapis nie kasuje bufora.
- **Zapisane** pozwala otwierać lub usuwać zapisane rekordy i przeglądać ich wykresy. Dane pozostają w prywatnej pamięci aplikacji po jej ponownym uruchomieniu.
- Serie zawierające kompatybilne zakresy mogą być wyświetlane razem po przeliczeniu jednostek. Różne funkcje, AC/DC i REL tworzą oddzielne segmenty. CSV zachowuje wszystkie oryginalne odczyty i jednostki.
- **CSV** zapisuje plik UTF-8 z czasem UTC, znacznikiem czasu w milisekundach, wartością, jednostką, trybem, flagami i surową ramką HEX.
- **Zapisz PNG** w widoku archiwalnego wykresu eksportuje obraz wybranego segmentu. Lokalizację obu plików wybiera się w systemowym oknie Androida.
- **Reset** rozpoczyna nowy bufor i wymaga potwierdzenia, jeśli zawiera niezapisane pomiary. Nie usuwa archiwum.

**Projekty i sesje:** w trybie zaawansowanym otwórz zapis w archiwum i wybierz „Opis / znaczniki”. Wpisz wspólną nazwę projektu, nazwę sesji i notatki. W archiwum wyszukuj je po nazwie lub notatce, filtruj po projekcie i zmieniaj kolejność dat. Na zapisanym wykresie włącz Kursory, wybierz punkt A i dodaj znacznik z opisem. Eksport JSON zawiera opis, znaczniki, oryginalne odczyty i flagi. CSV nadal zachowuje dotychczasowy format. Opisy są zapisywane lokalnie, osobno od oryginalnych próbek. W otwartym zapisie wybierz „+ Zdjęcie”, aby wybrać zdjęcie z systemowego selektora (do 15 MB, obsługiwany format rastrowy). Aplikacja zapisuje lokalnie jedno zdjęcie JPEG, maksymalnie 1600 px, bez metadanych EXIF. Zdjęcie można wyeksportować osobno, zmienić lub usunąć po potwierdzeniu. JSON informuje o obecności zdjęcia, ale nie zawiera pikseli. W archiwum wybierz „Porównaj dwie serie”, wskaż dwa różne zapisy i odpowiednie segmenty. Przebiegi są wyrównane do początku każdego segmentu, nie do wspólnego czasu zegara. Aplikacja normalizuje zgodne jednostki, odrzuca różne funkcje, AC/DC i REL oraz pokazuje statystyki dla każdej serii i różnicę średnich. Przerwy, OL i HOLD nie są interpolowane.

**Odporność rejestracji automatycznej (2.0):** każda zaakceptowana próbka jest kolejno utrwalana w prywatnym dzienniku na wątku I/O, a rejestrator pokazuje liczbę utrwalonych próbek. Po przerwaniu procesu aplikacja przy następnym uruchomieniu odzyskuje czytelny zapis do archiwum jako „Odzyskana rejestracja”. Stabilny identyfikator zapobiega duplikatom po ponowieniu finalizacji. Ostatnie próbki oczekujące na dysk mogą zostać utracone przy nagłym zamknięciu; błędy zapisu są sygnalizowane. To nie jest gwarancja przeżycia wymuszonego zatrzymania procesu. Ręczne serie i snapshoty nadal trzeba zapisywać.

**Rejestracja w tle (2.0.1):** w zaawansowanym rejestratorze zaznacz „Rejestruj również w tle (powiadomienie)” i rozpocznij rejestrację, gdy miernik jest podłączony. Zezwól na powiadomienia na Androidzie 13+. Usługa pierwszoplanowa typu connectedDevice używa tej samej sesji USB, utrzymuje CPU podczas zaplanowanej rejestracji, pozwala wygasić ekran i pokazuje postęp. W powiadomieniu wybierz „Zakończ i zapisz” lub wróć do aplikacji. Odłączenie USB kończy i zapisuje serię. Usługa nie wznawia się samoczynnie po wymuszeniu zatrzymania lub restarcie; odzyskiwane są utrwalone próbki. Ręczne włączenie pracy w tle nie zmienia zachowania rejestracji uruchamianej alarmem (pozostaje bez usługi w tle). Android i zarządzanie baterią producenta urządzenia mogą przerwać usługę; sprawdź zachowanie na swoim sprzęcie.

**Jakość odbioru USB (2.0.2):** tryb zaawansowany → USB RAW → Jakość USB. Zobacz liczbę zapytań i błędów wysyłania, bajty UART, poprawne i odrzucone pomiary, sumy kontrolne, wiek próbki oraz obserwowane przerwy ≥5 s (z wyłączeniem pauzy). Protokół nie podaje numeracji próbek, więc nie wyliczamy rzekomej liczby utraconych ramek. Przycisk „Ponów połączenie” działa tylko dla poprzedniego adresu USB, VID/PID i numeru seryjnego, jeśli był dostępny, oraz zachowanych uprawnień. Gdy kabel otrzymał nowy adres, wybierz go ręcznie. Ponowienie nie uzbraja alarmu ani nie wznawia zakończonych rejestracji.

**Raport PDF (2.1):** w zaawansowanym archiwum otwórz zapis i wybierz „PDF”. Dla wielu segmentów wybierz właściwy segment strzałkami; raport obejmuje ten segment oraz metadane całego rekordu. Zawiera daty, projekt, nazwę, notatki, wykres, statystyki po przeliczeniu jednostek, zmianę i tempo między pierwszą i ostatnią ważną próbką, znaczniki oraz opcjonalne zdjęcie (zaznacz „Dołącz zdjęcie”). HOLD i nieliczbowe wartości są wyłączone ze statystyk; przerwy nie są interpolowane. PDF jest zapisywany przez systemowy wybór pliku i nie jest świadectwem wzorcowania. CSV i JSON nadal eksportują cały zapis.

**Pakiet diagnostyczny (2.1.1):** w USB RAW wybierz „Eksport”. Lokalny JSON zawiera jakość odbioru, wersję aplikacji, API Androida i deskryptory wybranego urządzenia dostępne bez otwierania kabla (VID/PID, konfiguracje, interfejsy, endpointy). Nie eksportuje numeru seryjnego ani adresu USB jako pól. Logi operacyjne są opcjonalne i bez wpisów pomiarowych; surowe ramki są domyślnie wyłączone, ponieważ mogą zawierać dane pomiarowe lub identyfikatory urządzenia. Surowe ramki nie są anonimizowane. Przed przekazaniem pliku do supportu sprawdź jego zawartość. Brak automatycznej wysyłki do sieci.

**Profile mierników (2.2):** protokół miernika i transport USB są rozdzielone; aktualnie jedyny obsługiwany profil to UT61D+. Profil jest jawnie wyświetlany w Jakości USB, nie jest automatycznie identyfikowany z VID/PID kabla. Dla kolejnych modeli potrzebujemy dokumentacji producenta i prób fizycznych. [Architektura i wymagania protokołów](PROTOCOLS.md).

Niezapisany bufor jest przechowywany w pamięci sesji. Zapisz serię przed zamknięciem aplikacji; odinstalowanie usuwa prywatne archiwum, dlatego ważne dane warto eksportować.

### Kontrolka ciągłości

| Stan | Wskazanie |
| --- | --- |
| 🟢 Zielony | Rezystancja < 50 Ω – ciągłość zgodnie z instrukcją UT61D+. |
| ⚪ Szary | OL lub rezystancja ≥ 70 Ω – przerwa. |
| 🟠 Pomarańczowy | Zakres 50–70 Ω, wynik niejednoznaczny, HOLD lub pauza. |

Kontrolka jest wskazaniem pomocniczym na podstawie odebranych danych. Nie jest wskaźnikiem braku napięcia. Ciągłość sprawdzaj wyłącznie w obwodzie odłączonym od zasilania.

## Architektura

```text
app/src/main/java/com/wadamski/ut61dconnect/
├── model/       # modele odczytów, wykresów i archiwum
├── parser/      # dekodowanie ramek binarnych UT61+
├── usb/         # transport CH9329 USB HID i USB Serial
├── storage/     # archiwum, CSV oraz renderowanie PNG
├── ui/          # ViewModel, ekrany i komponenty Compose
└── MainActivity.kt
```

- Transport USB wykonuje operacje wejścia/wyjścia poza wątkiem interfejsu.
- CH9329 używa 64-bajtowego raportu HID z długością danych UART na pierwszej pozycji. Jeśli zapis interrupt OUT jest niepełny, aplikacja próbuje standardowego HID SET_REPORT na endpoint 0, bez modyfikowania konfiguracji kabla.
- Miernik jest odpytywany komendą `AB CD 03 5E 01 D9` co około sekundę.
- Parser weryfikuje nagłówek `AB CD`, długość i 16-bitową sumę kontrolną oraz mapuje tryb, zakres, wartość i flagi. Nieznane tryby, zakresy i wadliwe sumy są odrzucane.
- ViewModel udostępnia stan przez StateFlow, oddzielając komunikację USB, dane aplikacji i interfejs.
- Zapisane rekordy przechowywane są w osobnych plikach w prywatnej pamięci aplikacji.

## Testy

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

Na Windows:

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```

**Status:** GitHub Actions uruchamia testy jednostkowe, tworzy APK, sprawdza podpis i wersję oraz publikuje pliki wydania. Próby na fizycznym mierniku/telefonie pozostają do wykonania zgodnie z checklistą w [ROADMAP.md](ROADMAP.md).

## Rozwiązywanie problemów

| Objaw | Co sprawdzić |
| --- | --- |
| Nie wykryto urządzenia | Obsługę OTG, adapter z transmisją danych, kabel i uprawnienie USB. |
| USB otwarte, brak pomiarów | Symbol S na mierniku, prawidłowe zamocowanie modułu optycznego i logi USB RAW. |
| HID TX zwraca 0 B | Konsola pokazuje wyniki interrupt OUT i SET_REPORT. Skopiuj wpisy HID TX/RX oraz UART RX do zgłoszenia błędu. |
| Wynik lub jednostka się nie zgadzają | Porównaj bezpieczny pomiar z LCD i zapisz ramkę RAW; parser odrzuca nierozpoznane tryby i zakresy. |
| Wykres nie aktualizuje się | Sprawdź pauzę pomiarów i pauzę widoku. Nieaktualny odczyt znika po około 5 sekundach, o ile nie jest wstrzymany. |

**Bezpieczeństwo:** aplikacja nie zastępuje instrukcji miernika ani niezależnego sprawdzenia pomiarów elektrycznych. Testuj oprogramowanie na bezpiecznych źródłach niskiego napięcia, nie na sieci 230 V.

## Dokumentacja protokołu

- [UNI-T UT61+ – instrukcja użytkownika](https://meters.uni-trend.com/download/ut61b-d-e-user-manual/)
- [WCH CH9329 – dokumentacja](https://www.wch-ic.com/downloads/CH9329DS1_PDF.html)
- [dmm-tools – protokół UT61+](https://github.com/antoinecellerier/dmm-tools/blob/main/docs/research/ut61eplus/reverse-engineered-protocol.md)
- [dmm-tools – zakresy UT61D+](https://github.com/antoinecellerier/dmm-tools/blob/main/crates/dmm-lib/src/protocol/ut61eplus/tables/ut61d_plus.rs)
- [libsigrok – raporty CH9329](https://github.com/sigrokproject/libsigrok/pull/298)
- [Android USB Host API](https://developer.android.com/develop/connectivity/usb/host)
- [Android Studio – uruchamianie na urządzeniu](https://developer.android.com/studio/run/device)

## Kanały wydań

`master` zawiera funkcje stabilne i publikuje podpisane wydania Latest. `beta` jest osobną gałęzią eksperymentalną i publikuje wyłącznie GitHub Prerelease `vX.Y.Z-beta.N`, bez zmiany Latest. Oba kanały używają tego samego identyfikatora i klucza; kody wersji rosną globalnie. W aplikacji: Ustawienia → Aktualizacje → Kanał beta (domyślnie wyłączony). Po włączeniu aktualizator porównuje dostępne wydania stabilne i beta. Wyłączenie nie instaluje starszego APK: powrót nastąpi przy kolejnym stabilnym wydaniu z wyższym kodem. Eksportuj ważne pomiary przed próbami beta. Przeniesienie funkcji z beta do master dopiero po testach i potwierdzeniu.

## Eksperymentalna częstotliwość odczytu (2.3.0-beta.1)

W becie: włącz tryb zaawansowany, Ustawienia → Częstotliwość odpytywania • BETA. 1 Hz pozostaje domyślne; 2 Hz (500 ms) i 3 Hz (333 ms) skracają odstęp pomiędzy zapytaniami, ale nie gwarantują nowych fizycznych pomiarów. Jakość USB pokazuje żądany interwał i rzeczywiste tempo odebranych poprawnych ramek z ostatnich pięciu sekund. W rejestratorze wybierz „Zapisuj każdą odebraną ramkę”; zapisuje on rzeczywiście odebrane dane, również identyczne wartości, bez interpolacji. Ograniczenie 20 000 ramek może skrócić sesję przed ustawionym limitem czasu. Funkcje te są wyłącznie w becie do czasu prób fizycznych. Porównaj na baterii 1/2/3 Hz, ilość ramek, błędy USB i przebieg zapisanej serii; jeśli występują problemy, wróć do 1 Hz.

## Uproszczony interfejs (2.3.0-beta.2)

Na głównym pasku są tylko Wykres oraz Zapisane. Wykres domyślnie pokazuje bieżący odczyt, połączenie, zapis i statystyki. Na telefonie widok przewija się do wykresu o stałej minimalnej wysokości. Przycisk Więcej w nagłówku otwiera ekran z opisanymi funkcjami, pogrupowanymi według celu: ustawienia, historia i wykres, narzędzia pomiarowe, połączenie USB. Historia jest zawsze dostępna w menu, USB RAW i złożone narzędzia tylko w trybie zaawansowanym. Aktywny alarm, rejestrator i test można obsłużyć również bez otwierania menu i bez włączania ponownie trybu zaawansowanego. Zmiana jest eksperymentalna, tylko w becie do akceptacji po próbach na telefonie/tablecie.

## Próba 5 i 10 Hz (2.3.0-beta.3)

W becie wybierz tryb zaawansowany → Więcej → Ustawienia → Częstotliwość odpytywania • BETA. 5 Hz oznacza 200 ms, 10 Hz 100 ms między zapytaniami, nie gwarantowane nowe odczyty miernika. Instrukcja UT61+ podaje odświeżanie wyświetlacza 2–3 razy na sekundę. Więcej → Jakość USB pokazuje żądany oraz efektywny odstęp, liczbę poprawnie wysłanych zapytań/s i odebranych ramek/s w ostatnich 5 sekundach. Gdy wybrano 5/10 Hz, błędy wysyłania albo brak poprawnych ramek powodują tymczasowe spowolnienie do 500/1000 ms, aż odbiór wróci. Nie tworzymy sztucznych próbek. Przetestuj zmianę napięcia na bezpiecznym źródle niskonapięciowym i porównaj wykres; w razie błędów wróć do 1–3 Hz. Zapis każdej ramki nadal ma limit 20 000.

## Próba ~15 i 20 Hz (2.3.0-beta.4)

Beta.4 dodaje ~15 Hz (67 ms) i 20 Hz (50 ms). Przy tych ustawieniach po wysłaniu zapytania aplikacja dodatkowo oczekuje na kolejną poprawną ramkę lub maks. 250 ms, a timeout spowalnia odpytywanie. Nie dopasowuje odpowiedzi do zapytań, ponieważ protokół nie podaje identyfikatorów. W Jakości USB widać licznik przekroczeń oczekiwania. Porównaj faktyczne ramki/s z 10 Hz; szybsze zapytania nie muszą zwiększyć liczby pomiarów. Domyślne 1 Hz i stabilny kanał pozostają bez zmian.

## Reset pomiarów (2.3.0-beta.5)

Przycisk „Reset pomiarów” jest ponownie widoczny na głównym ekranie, przy statystykach. Czyści bieżący ręczny bufor, wykres, historię i statystyki; zapisy w archiwum pozostają bez zmian, a aktywna rejestracja automatyczna trwa nadal. Jeśli są niezapisane próbki w buforze, pojawi się potwierdzenie. Reset nie przerywa połączenia USB.

## Wykres i szybki przełącznik trybu (2.3.0-beta.6)

Przełącznik trybu zaawansowanego znajduje się u góry głównego ekranu. W wykresie powiększanie/pomniejszanie pokazuje bieżącą długość okna i wyłącza niedostępne przyciski na granicach. Wejście w kursory automatycznie ustawia A/B na skrajnych liczbowych próbkach widocznego okna. Wybierz A lub B, dotknij wykresu albo użyj strzałek zmiany punktu. W trybie kursorów dotknięcia nie są równocześnie interpretowane jako gest przesuwania; do przesunięcia służą przyciski. Ręczne powiększanie lub kursory na żywym wykresie zamrażają tylko analizowany widok, nie odbiór USB ani rejestrację. „Wznów widok” usuwa zamrożenie. Brak interpolacji próbek.

## Dotyk kursorów (2.3.0-beta.7)

Włącz Kursory, dotknij uchwytu A lub B, a następnie przeciągnij bezpośrednio na wykresie. Dotknięcie w pobliżu linii wybiera kursor; dotknięcie poza uchwytem ustawia go na najbliższej liczbowej próbce. Przyciski punktów nadal działają. Test dotyku i zoomu przeszedł na emulatorze Androida; próba fizyczna pozostaje potrzebna.

## Analiza danych i bufor przed alarmem (2.3.0-beta.8)

W trybie zaawansowanym wybierz na wykresie **Analiza danych**. W oknie statystyk wybierzesz widoczny zakres lub próbki między A i B. Dostępne są histogram, mediana, percentyle P05/P25/P50/P75/P95, odchylenie populacyjne oraz trend liniowy ostatniego spójnego odcinka. Anomalie oznaczają podejrzane izolowane skoki, odstępy co najmniej 5 s i nieliczbowe odczyty (np. OL); nie są dowodem błędu miernika. Dane źródłowe pozostają niezmienione; analiza zamraża tylko swój zakres, nie połączenie.

W trybie zaawansowanym: Więcej → Alarm → włącz rejestrację po alarmie → Bufor przed alarmem (s). Ustaw 0–300 s (0 = wyłączony). Po uzbrojeniu aplikacja przechowuje maks. 5000 rzeczywistych zgodnych ramek z wybranym interwałem. W chwili potwierdzonego alarmu zapisuje je wraz z właściwą ramką wyzwalającą i późniejszymi próbkami; czas rejestracji po alarmie jest niezależny. Łączny limit to 20 000 próbek. Bufor RAM zeruje się przy zmianie funkcji, przerwie, rozłączeniu, pauzie lub resecie. Przy zapisie znacznik alarmu jest umieszczany na wykresie. Bufor nie działa po zamknięciu procesu; nie zastępuje niezależnego sprzętowego rejestratora. Funkcje eksperymentalne pozostają w kanale beta.

## Dotyk na rzeczywistym ekranie (2.3.0-beta.9)

Po zgłoszeniu problemu z beta.7 na tablecie obsługa kursorów korzysta bezpośrednio ze zdarzeń dotykowych Androida i blokuje przechwytywanie rozpoczętego gestu przez przewijanie. Na małym ekranie wykres i odczyty mają jeden wspólny przewijany obszar. W trybie Kursory: wybierz A/B, dotknij wykresu lub przeciągnij uchwyt; alternatywnie przesuń suwak aktywnego kursora. Odczyty A/B mają czas z milisekundami, nawet jeśli wartości są identyczne. Licznik „dotknięcia wykresu” pozwala rozpoznać, czy gest dociera do wykresu. W trybie kursora przewijaj ekran poza polem wykresu lub wyłącz Kursory, aby użyć gestów przesuwania i zoomu. Zmiana nadal wymaga próby na fizycznym urządzeniu.
