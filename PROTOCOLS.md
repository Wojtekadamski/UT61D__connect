# Obsługa kolejnych modeli mierników

## Granica sprzęt / protokół

Obecnie jedyny profil to **UNI-T UT61D+ (6000 zliczeń)**. Identyfikator USB 1A86:E429 oznacza mostek WCH CH9329, a nie model multimetru. Nie wolno rozpoznawać konkretnego miernika wyłącznie po VID/PID kabla. Aplikacja używa jawnego profilu, nie twierdzi, że automatycznie wykryła model. Obsługa UT61E+, starszego UT61D, UT71 itp. wymaga osobnego potwierdzenia.

- `MeterByteTransport` przekazuje bajty strumienia. Mostek CH9329 wyciąga UART z raportów HID, a zwykły USB–UART korzysta z portu szeregowego. Zarządzanie zasobami i dostęp USB pozostają w `UsbSerialManager`.
- `MeterProtocol` opisuje profil, złącza/transporty, domyślną prędkość, interwał oraz polecenie odczytu (null dla przyszłych udokumentowanych protokołów pasywnych).
- `MeterProtocolSession` to osobny dekoder na każde połączenie. Buforuje fragmenty ramek, sprawdza poprawność danych, zwraca kanoniczne odczyty i rzeczywiste statystyki parsera. Pause resetuje niepełną ramkę, lecz nie liczniki.
- `MeterProtocols` jest rejestrem świadomie dodanych, obsługiwanych profili. Nieznany identyfikator nie powoduje otwarcia USB ani wysłania domyślnego polecenia.
- Aktualny adapter `Ut61DPlusProtocol` deleguje do istniejącego `Ut61PlusParser`. Nie zmieniono sprawdzonej ramki odpytywania AB CD 03 5E 01 D9, częstotliwości 1 Hz ani 9600 8N1 dla CH9329.

## Co potrzebujemy od producenta

1. Lista modeli z oficjalną funkcją transferu danych i kompatybilnych kabli, VID/PID, typ transportu (HID, UART, CDC itp.), parametry linii i format transferu.
2. Udokumentowane polecenie rozpoczęcia/odczytu lub informacja o strumieniu pasywnym, częstotliwość, ramkowanie, checksum/CRC, reset i timeout.
3. Układ payloadu, jednostki i zakresy, znaki przepełnienia, AC/DC, REL/HOLD/AUTO, niska bateria, funkcje specjalne; identyfikator modelu lub udokumentowane polecenie identyfikacyjne, jeśli istnieje.
4. Przykładowe rzeczywiste ramki i odpowiadające im wskazania wyświetlacza; warunki licencyjne SDK lub dokumentacji.
5. Dostęp do fizycznego miernika i kabla. Bez tego testy parsera i kompilacji nie są weryfikacją sprzętu.

## Dodawanie profilu

Zaimplementuj `MeterProtocol` i `MeterProtocolSession` z danymi producenta, poinformuj użytkownika, dla jakiego modelu potwierdzono działanie, dodaj profil do rejestru dopiero po testach. Jeżeli wymaga innego formatu raportu HID lub parametrów szeregowych niż 8N1, dostosuj warstwę transportu na podstawie dokumentacji. Nie wysyłaj nieudokumentowanych poleceń, szczególnie w celu zgadywania modelu.

Przed rejestracją kolejnego profilu dopracuj trwały identyfikator modelu/protokołu w schemacie pomiarów oraz jawne mapowanie trybów na kanoniczną semantykę. Nie wolno porównywać niezgodnych funkcji nawet przy identycznej jednostce. Zachowaj zgodność istniejących rekordów UT61D+. Dodaj testy fragmentacji ramek, uszkodzonych danych, zmiany jednostki, OL/HOLD, oraz regresji archiwum, raportów i alarmów.

Automatyczne wykrywanie modelu jest obecnie celowo wstrzymane: do jego implementacji potrzebny jest udokumentowany i przetestowany identyfikator modelu w protokole niezależny od mostka.

## Diagnostyka

Tryb zaawansowany → USB RAW → Jakość USB lub Eksport. Pakiet JSON zawiera informacje o wybranym profilu i deskryptory wybranego kabla, interfejsy, endpointy oraz liczniki odbioru. Surowe ramki dołączaj tylko świadomie, bo mogą zawierać dane pomiarowe lub identyfikatory. Przed przekazaniem producentowi sprawdź plik. Aplikacja go nie wysyła automatycznie.
