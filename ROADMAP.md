# Roadmapa UT61D+ Connect

Cel: mobilne narzędzie laboratoryjne do pomiarów, rejestracji, analizy i dokumentacji na telefonie lub tablecie. Realizujemy etapy w kolejności; każde wydanie musi przejść testy i zachować zgodność podpisu, aktualizacji oraz archiwum.

## Stan obecny

- [x] Odczyt USB HID CH9329 i diagnostyka USB RAW
- [x] Wykres na żywo, statystyki, historia, archiwum, CSV i PNG
- [x] Układ dla telefonów i tabletów, samouczek, motyw i rozmiar czcionki
- [x] Podpisane wydania GitHub i aktualizator w aplikacji
- [x] Alarmy progowe z sygnalizacją oraz czasowy rejestrator

## 1.6 — Inteligentne jednostki (wydane)

- [x] Jawna konwersja jednostek napięcia, prądu, rezystancji, częstotliwości, pojemności i temperatury
- [x] Jeden przebieg i statystyki podczas zmian kompatybilnego zakresu
- [x] Progi alarmowe zachowują jednostkę konfiguracji, przeliczają kompatybilne odczyty
- [x] Oddzielenie AC/DC, REL i rzeczywiście różnych funkcji (w tym diody, ciągłości, NCV)
- [x] Archiwum i CSV zachowują oryginalny odczyt, jednostkę, czas i ramkę; wykres/PNG normalizuje tylko wizualizację
- [x] Udana kompilacja, testy i wydanie 1.6
- [ ] Sprawdzenie przełączania zakresów na fizycznym mierniku (oczekuje na próbę użytkownika)

## 1.7 — Zaawansowany wykres (wydane)

- [x] Okna czasu i dostęp do dłuższej historii bieżącej sesji
- [x] Powiększenie, przesuwanie, dopasowanie całego zakresu
- [x] Dwa kursory pomiarowe: czas, wartości, Δt, ΔX
- [x] Średnia krocząca, odchylenie standardowe i statystyki zaznaczenia
- [x] Czytelne etykiety, przerwy OL/brak próbek, obsługa okna również w archiwalnym wykresie
- [x] Udana kompilacja i wydanie 1.7
- [ ] Próba interakcji na telefonie/tablecie (PNG nadal eksportuje cały segment archiwalny)

## 1.8 — Automatyzacja i profile (częściowo wydane)

- [x] Histereza alarmów, minimalny czas przekroczenia progu, trwały dziennik zdarzeń i eksport CSV
- [x] Rejestracja wyzwalana potwierdzonym alarmem i stop po zaplanowanym czasie
- [x] Udana kompilacja i wydanie 1.8
- [ ] Próba zaawansowanych alarmów na urządzeniu
- [x] Opcjonalne zakończenie rejestracji wyzwalanej alarmem po powrocie do zakresu (z zachowaniem limitu czasu)
- [x] Profile powtarzalnych pomiarów z przypisanymi jednostkami i progami; wczytanie nie uzbraja alarmu
- [x] Tryb dużego wyświetlacza (dotknięcie odczytu)
- [x] Domyślny prosty tryb aplikacji, zaawansowane narzędzia dostępne po włączeniu w ustawieniach; aktywne alarmy/rejestracja pozostają widoczne
- [x] Weryfikacja CI i wydanie 1.8.1
- [ ] Próba trybu podstawowego na urządzeniu
- [x] Automatyczne ukrywanie wyboru USB po połączeniu, rozwijanie w trybie zaawansowanym
- [x] Test stabilności odczytu: pełne okno 3–60 s, tolerancja, rzeczywiste próbki i przerwy
- [x] Weryfikacja CI i wydanie 1.8.2
- [ ] Próba profili i stabilności na urządzeniu odczytu

## 1.8.3 — Testy pomiarowe (wydane)

- [x] PASS/FAIL: nominalna wartość, tolerancja procentowa lub bezwzględna
- [x] Auto Hold i Auto Snapshot po pełnym oknie stabilnych odczytów; pojedyncza akcja po uzbrojeniu
- [x] Wartość odniesienia, kompensacja pomocnicza i różnica procentowa bez zmiany surowych danych
- [x] Wszystkie narzędzia zgrupowane w trybie zaawansowanym (aktywne zamrożenie i oczekujący zapis można zawsze zakończyć)
- [x] Kompilacja, testy i podpisane wydanie 1.8.3
- [ ] Próba z miernikiem

## 1.9 — Sesje pomiarowe i dokumentacja

- [x] Nazwane projekty i sesje, notatki oraz znaczniki czasu na zapisanym wykresie (tylko rzeczywiste próbki)
- [x] Zdjęcie badanego urządzenia przez systemowy wybór pliku, prywatny zapis JPEG i osobny eksport
- [x] Filtrowanie po projekcie
- [x] Porównanie zgodnych serii pomiarowych na wspólnej osi czasu względnego i w tej samej jednostce
- [x] Wyszukiwanie, sortowanie, edycja opisów i eksport JSON
- [x] Weryfikacja CI i wydanie 1.9
- [x] Weryfikacja CI i wydanie 1.9.1
- [x] Weryfikacja CI i wydanie 1.9.2
- [ ] Próba archiwum i znaczników na urządzeniu

## 2.0 — Niezawodny rejestrator laboratoryjny

- [x] Rejestracja długotrwała jako usługa pierwszoplanowa connectedDevice z widocznym powiadomieniem i kontrolą zakończenia; start ręczny, limit czasu, ten sam silnik USB
- [x] Zapis przyrostowy/checkpointy, odzyskanie niepełnej sesji po błędzie, limity pamięci; trwały ID zapobiega duplikatom
- [x] Weryfikacja CI i wydanie 2.0
- [x] Weryfikacja CI i wydanie 2.0.1
- [x] Weryfikacja CI i wydanie 2.0.2
- [x] Kontrola jakości parsera, przerw, wieku próbki i stanu USB; ręczne ponowienie tego samego adresu oraz VID/PID i numeru seryjnego, jeśli dostępny (bez szacowania nieznanych utraconych ramek)
- [ ] Test długotrwałej sesji, odłączenia, rotacji, restartu i niskiego poziomu pamięci

## 2.1 — Raportowanie i jakość danych

- [x] Eksport raportu PDF wybranego segmentu: wykres, statystyki, notatki, parametry sesji, znaczniki, opcjonalne zdjęcie
- [x] Weryfikacja CI i wydanie 2.1
- [x] Weryfikacja CI i wydanie 2.1.1
- [ ] Próba otwarcia raportu PDF na fizycznym urządzeniu
- [x] Porównanie zgodnych przebiegów i statystyki obu serii (1.9.2)
- [x] Statystyki i zmiana między końcami wybranego segmentu w raporcie
- [x] Ulepszony ekran diagnostyki z jakością odbioru i świadomym lokalnym eksportem JSON logów / opcjonalnych ramek surowych
- [x] Testy modelu raportu i eksportu, układ przewijanych akcji, aktualizacja dokumentacji
- [ ] Próba czytelności i działania na małym fizycznym ekranie

## 2.2 — Przygotowanie obsługi wielu modeli mierników

- [x] Wspólny interfejs sterownika protokołu i transportów, jawny rejestr profili niezależny od kabla (jedyny profil UT61D+)
- [x] Instrukcja implementacji i wymagania dokumentacji producenta: [PROTOCOLS.md](PROTOCOLS.md)
- [x] Weryfikacja CI i podpisane wydanie 2.2
- [ ] Automatyczne rozpoznawanie modelu niezależnie od kabla (oczekuje na udokumentowany identyfikator modelu)
- [x] Narzędzia diagnostyczne do eksportu deskryptorów USB i opcjonalnych próbek ramek (2.1.1; bez odczytu numeru seryjnego z deskryptorów)
- [ ] Obsługa konkretnych nowych modeli po otrzymaniu specyfikacji i możliwości fizycznego testu (oczekuje na odpowiedź UNI-T)

## Priorytetowa próba fizyczna po wydaniu 2.2

Wersja 2.2: [podpisany APK](https://github.com/Wojtekadamski/UT61D__connect/releases/tag/v2.2). Wszystkie implementowane niezależnie od sprzętu etapy zostały ukończone. CI i testy jednostkowe nie zastępują próby z miernikiem i tabletem/telefonem.

- [ ] Zaktualizuj aplikację z zachowaniem archiwum; sprawdź prosty i zaawansowany tryb, również na małym ekranie.
- [ ] Sprawdź odczyty i zmiany zakresów na bezpiecznych źródłach niskiego napięcia, np. baterii; porównaj wskazania z fizycznym wyświetlaczem, sprawdź OL i ciągłość przy odłączonym zasilaniu badanego obwodu.
- [ ] Rejestruj przez kilka minut przy wygaszonym ekranie; sprawdź zakończenie z powiadomienia, odłączenie kabla, ponowienie połączenia i odzyskanie przerwanego zapisu.
- [ ] Zweryfikuj PASS/FAIL, Auto Hold/Snapshot, odniesienie, alarm i profil oraz wykres, eksport CSV/JSON/PDF, zdjęcie i pakiet diagnostyczny.
- [ ] Dalsze modele: otrzymać specyfikację UNI-T i sprawdzić sprzęt; patrz [PROTOCOLS.md](PROTOCOLS.md). Nie deklarujemy automatycznej identyfikacji modelu ani obsługi innych modeli.

## Kanał stabilny i beta

- [x] Oddzielne gałęzie i kanały publikacji; beta opt-in w ustawieniach aktualizacji; podpis i monotoniczne versionCode.
- [x] Weryfikacja CI i [wydanie stabilne 2.2.1](https://github.com/Wojtekadamski/UT61D__connect/releases/tag/v2.2.1).
- [x] W becie 2.3.0-beta.1: eksperymentalne odpytywanie 2/3 Hz, rzeczywiste tempo ramek, zapis każdej odebranej ramki.
- [x] CI i podpisana [publikacja prerelease 2.3.0-beta.1](https://github.com/Wojtekadamski/UT61D__connect/releases/tag/v2.3.0-beta.1); Latest pozostaje 2.2.1.
- [ ] Próby fizyczne przed przeniesieniem szybkości do master.

## Uproszczona nawigacja (beta.2)

- [x] Dwie główne zakładki, historia i USB RAW pod Więcej.
- [x] Jeden pełnoekranowy ekran narzędzi z krótkimi opisami; aktywne funkcje dostępne bez menu.
- [x] Przewijany widok na małym ekranie i uproszczone etykiety.
- [x] CI i podpisana [publikacja 2.3.0-beta.2](https://github.com/Wojtekadamski/UT61D__connect/releases/tag/v2.3.0-beta.2).
- [ ] Próba interfejsu na telefonie/tablecie przed przeniesieniem do stabilnego kanału.

## Wyższe tempo odpytywania (beta.3)

- [x] Eksperymentalne 5/10 Hz, pomiar faktycznych zapytań i ramek/s, automatyczny backoff przy błędach lub braku odbioru.
- [x] CI i podpisane [wydanie 2.3.0-beta.3](https://github.com/Wojtekadamski/UT61D__connect/releases/tag/v2.3.0-beta.3).
- [x] Wstępna fizyczna próba transmisji 10 Hz; nie potwierdza tempa nowych pomiarów.
- [ ] Porównanie reakcji miernika na zmianę niskiego napięcia przy różnym tempie; stabilny kanał dopiero po próbie fizycznej.

## Wyższe tempo z kontrolą oczekiwania (beta.4)

- [x] Eksperymentalne ~15 i 20 Hz z oczekiwaniem na kolejną poprawną ramkę lub 250 ms timeout; spowolnienie po timeout, statystyki.
- [x] CI i podpisane [wydanie 2.3.0-beta.4](https://github.com/Wojtekadamski/UT61D__connect/releases/tag/v2.3.0-beta.4).
- [ ] Porównanie rzeczywistej liczby ramek/s z 10 Hz.

## Widoczny reset (beta.5)

- [x] Przywrócony przycisk Reset pomiarów przy statystykach, z potwierdzeniem utraty niezapisanej serii.
- [x] CI i podpisane [wydanie 2.3.0-beta.5](https://github.com/Wojtekadamski/UT61D__connect/releases/tag/v2.3.0-beta.5).

## Kursory i szybka zmiana trybu (beta.6)

- [x] Rozdzielone gesty kursorów i zoomu, wybór A/B, strzałki punktów, widoczny zakres czasu i granice zoomu.
- [x] Zamrożenie analizowanego wykresu niezależnie od odbioru USB; przełącznik trybu zaawansowanego u góry.
- [x] CI i podpisane [wydanie 2.3.0-beta.6](https://github.com/Wojtekadamski/UT61D__connect/releases/tag/v2.3.0-beta.6).
- [ ] Próba sterowania dotykiem na fizycznym urządzeniu.

## Bezpośredni dotyk kursorów (beta.7)

- [x] Osobne uchwyty A i B, klik i przeciąganie, wybór najbliższej linii.
- [x] Test rzeczywistych gestów i zoomu na emulatorze Android API 35, testy jednostkowe, podpisane [wydanie beta.7](https://github.com/Wojtekadamski/UT61D__connect/releases/tag/v2.3.0-beta.7).
- [ ] Próba na fizycznym tablecie lub telefonie.

## Analiza danych i bufor przed alarmem (beta.8)

- [x] Analiza izolowanych skoków, odstępów i OL bez modyfikacji danych (okno / A–B).
- [x] Histogram, mediana, percentyle, odchylenie i trend na danych okna / A–B.
- [x] Konfigurowalny bufor przed alarmem, znacznik wyzwolenia i odzyskiwanie dziennika.
- [x] CI, testy emulatora i [publikacja podpisanego prerelease beta.8](https://github.com/Wojtekadamski/UT61D__connect/releases/tag/v2.3.0-beta.8).
- [ ] Próba z rzeczywistym miernikiem przed promocją do stabilnego kanału.

## Beta.9 – obsługa dotyku na urządzeniu

- [x] Jawne żądanie nieprzechwytywania dotyku przez rodzica przy aktywnych kursorach, jeden przewijany obszar na małym ekranie.
- [x] Suwak aktywnego kursora, czasy A/B i licznik dotknięć.
- [x] CI i wszystkie trzy testy interfejsu na emulatorze API 35 (w tym kompaktowy ekran, dotyk/drag przy napływających próbkach i identycznych wartościach); podpisane [wydanie beta.9](https://github.com/Wojtekadamski/UT61D__connect/releases/tag/v2.3.0-beta.9).
- [ ] Weryfikacja fizyczna po zgłoszeniu użytkownika o braku działania beta.7.

## Zasady

- Prosty tryb domyślny. Nowe złożone narzędzia umieszczamy w trybie zaawansowanym, z zachowaniem dostępu do aktywnego pomiaru.
- Brak interpolacji brakujących próbek ani obietnic częstotliwości większej niż rzeczywiste odczyty miernika.
- Alarmy aplikacji są pomocnicze, nie zastępują zabezpieczeń elektrycznych.
- Każde wydanie zwiększa versionName/versionCode, zachowuje stały klucz właściciela, przechodzi CI i udostępnia APK w GitHub Releases.
- Nie mieszamy różnych wielkości fizycznych ani specjalnych funkcji. Surowe dane nie są nadpisywane przez obliczenia.
- Kolejne etapy mogą być dopracowane na podstawie prób użytkownika na mierniku.
