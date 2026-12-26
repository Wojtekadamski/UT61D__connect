# UT61D+ Connect

Natywna aplikacja Android (Kotlin / Jetpack Compose) do odczytu UNI-T UT61D+.

## Test kabla WCH UART TO KB-MS_V1.8 (1A86:E429)

Ta wersja używa USB HID CH9329, nie emuluje układu CH340/341.
Kabel ma zaprogramowany UART 9600 8N1; aplikacja nie zapisuje jego konfiguracji.
Gdy zapis interrupt OUT zwróci 0 B lub niepełną liczbę bajtów, aplikacja
automatycznie próbuje standardowego HID SET_REPORT na endpoint 0. Udana
metoda jest zapamiętana na czas połączenia. Nieudana próba nie przerywa
nasłuchu; konsola USB RAW pokazuje wyniki obu metod.
Obsługa HID wymaga Androida 8.0 (API 26) lub nowszego i USB OTG.
Przewody z prawdziwym portem szeregowym obsługuje dotychczasowa biblioteka USB Serial,
jednak transport HID CP2110 i starszy HID CH9325 nie są tu zaimplementowane.

### Uruchomienie przez Wi-Fi (Android Studio, Windows)

1. Otwórz projekt w Android Studio. W Terminalu pobierz gałąź:
   ```powershell
   git fetch origin
   git switch --track origin/fix/ch9329-hid
   ```
   Jeżeli gałąź lokalna już istnieje, użyj `git switch fix/ch9329-hid`.
   Jeśli masz niezapisane lokalne zmiany, zachowaj je w osobnym commicie przed przełączeniem.
2. Wykonaj **File > Sync Project with Gradle Files**. W razie potrzeby
   doinstaluj Android SDK Platform 37 przez SDK Manager, zgodnie z konfiguracją oryginalnego projektu.
3. Na urządzeniu: Opcje programisty > Debugowanie bezprzewodowe.
   Urządzenie i komputer muszą być w tej samej sieci Wi-Fi.
4. Jeżeli urządzenie nie jest sparowane: w Android Studio wybierz **Pair Devices Using Wi-Fi**,
   na Androidzie wybierz sparowanie kodem lub QR, a następnie przejdź proces parowania.
5. Wybierz urządzenie w górnym pasku Android Studio i uruchom konfigurację **app**
   przyciskiem Run (Shift+F10).
6. Podłącz kabel optyczny do miernika, drugi koniec USB do urządzenia z Androidem przez OTG.
   Włącz miernik oraz jego transmisję USB (przytrzymaj Hz%/USB, jeśli na LCD nie ma symbolu transmisji S).
   Do pierwszego testu ustaw DC V i porównaj odczyt z LCD, np. na baterii AA.
7. W aplikacji: **Skanuj**, wybierz `VID 0x1A86 PID 0xE429`, **Połącz** i zaakceptuj
   uprawnienie USB. Ustawienie 9600 8N1 jest automatyczne dla tego kabla.
8. W **Konsola USB RAW** oczekuj informacji o otwartym interfejsie HID,
   wysyłaniu `AB CD 03 5E 01 D9`, raportach HID RX oraz danych UART RX.
   Otwarte USB bez ramek nie oznacza poprawnego odczytu miernika.
   Jeżeli brak danych, sprawdź symbol USB i pozycję kabla. Zapisz ekran logów
   oraz porównaj wskazanie aplikacji z wyświetlaczem miernika.

## Wykres pomiarów

- Wybierz zakładkę **Wykres**, aby obserwować do 100 ostatnich ramek z pomiaru.
- Przycisk **Wykres** w górnym pasku lub **Pełny ekran** otwiera duży wykres.
- **Wstrzymaj** zatrzymuje widok, nie przerywając odczytu USB. **Wznów**
  pokazuje najnowsze pomiary.
- Oś X pokazuje czas, oś Y wartość w jednostce miernika; skala dostosowuje
  się automatycznie. Zmiana trybu lub jednostki rozpoczyna nową serię.
  OL oraz dłuższe przerwy w danych pozostawiają przerwę w linii.
- **Reset** czyści historię i wykres.

## Pauza i archiwum

- **Pauza / Wznów** zatrzymuje lub uruchamia odpytywanie miernika, bez
  zamykania połączenia USB. W czasie pauzy nowe odebrane ramki nie są
  dodawane do historii ani bufora zapisu. Pauza widoku wykresu jest osobna.
- **Snapshot** zapisuje ostatni odczyt z czasem i jednostką. **Zapisz serię**
  zapisuje bieżący bufor (maks. 20 000 ramek; limit jest widoczny w aplikacji).
  Zapisywanie nie kasuje bufora. Reset wymaga potwierdzenia, jeśli są w nim dane.
- Zakładka **Zapisane** otwiera archiwum zachowane w prywatnej pamięci aplikacji
  po ponownym uruchomieniu. Otwórz snapshot lub wykres; serie z różnymi
  jednostkami/trybami mają osobne segmenty i można je przełączać.
- **CSV** eksportuje wszystkie zapisane pomiary z czasem UTC, wartością,
  jednostką i flagami. Wybierz lokalizację w systemowym oknie Androida.
  W widoku zapisanej serii przycisk **Zapisz PNG** eksportuje wykres
  aktualnie wybranego segmentu. Eksport jest również kopią, niezależną od aplikacji.
- Bieżące niezapisane dane pozostają w pamięci sesji. Zapisz serię przed
  zamknięciem aplikacji; odinstalowanie usuwa prywatne archiwum.
- W trybie ciągłości zielona kontrolka oznacza rezystancję <50 Ω, szara
  oznacza OL lub ≥70 Ω, pomarańczowa oznacza wynik niejednoznaczny 50–70 Ω,
  HOLD lub pauzę. Jest to wskazanie pomocnicze na podstawie odebranej
  wartości, nie dowód braku napięcia. Ciągłość sprawdzaj wyłącznie w
  odłączonym od zasilania obwodzie.

## Protokół i testy

- CH9329: 64-bajtowy raport na magistrali USB, pierwszy bajt to liczba bajtów UART.
- Ramki UT61+: nagłówek AB CD, długość, dane i suma kontrolna 16-bitowa.
  Polling odczytu komendą 0x5E raz na sekundę.
- Dekodowanie 19-bajtowych pomiarów oraz jednostek według mapy dla UT61D+;
  nieznane tryby, zakresy i wadliwe sumy są odrzucane.
- Wskaźnik braku danych usuwa nieaktualny pomiar po 5 sekundach; statystyki
  nie mieszają różnych trybów lub jednostek.
- Testy jednostkowe: `gradlew.bat :app:testDebugUnitTest`.
  Testy parserów oraz raportów nie zastępują próby z fizycznym miernikiem.
- Zweryfikuj wartości i jednostki na wyświetlaczu przed użyciem aplikacji
  do podejmowania decyzji związanych z pomiarami elektrycznymi.

### Źródła protokołu
- [WCH CH9329 datasheet](https://www.wch-ic.com/downloads/CH9329DS1_PDF.html)
- [dmm-tools: UT61+ USB protocol](https://github.com/antoinecellerier/dmm-tools/blob/main/docs/research/ut61eplus/reverse-engineered-protocol.md)
- [UT61D+ range table](https://github.com/antoinecellerier/dmm-tools/blob/main/crates/dmm-lib/src/protocol/ut61eplus/tables/ut61d_plus.rs)
- [CH9329 64-byte USB transport investigation](https://github.com/sigrokproject/libsigrok/pull/298)
- [Android USB Host API](https://developer.android.com/develop/connectivity/usb/host)
