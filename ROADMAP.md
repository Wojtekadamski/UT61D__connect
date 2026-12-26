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

## 1.7 — Zaawansowany wykres (w trakcie weryfikacji)

- [x] Okna czasu i dostęp do dłuższej historii bieżącej sesji
- [x] Powiększenie, przesuwanie, dopasowanie całego zakresu
- [x] Dwa kursory pomiarowe: czas, wartości, Δt, ΔX
- [x] Średnia krocząca, odchylenie standardowe i statystyki zaznaczenia
- [x] Czytelne etykiety, przerwy OL/brak próbek, obsługa okna również w archiwalnym wykresie
- [ ] Udana kompilacja i wydanie; próba interakcji na telefonie/tablecie (PNG nadal eksportuje cały segment archiwalny)

## 1.8 — Automatyzacja i profile

- [ ] Histereza alarmów, minimalny czas przekroczenia progu, dziennik zdarzeń
- [ ] Rejestracja wyzwalana zdarzeniem, przedział obserwacji i stop po czasie/warunku
- [ ] Profile powtarzalnych pomiarów z przypisanymi jednostkami i progami
- [ ] Tryb dużego wyświetlacza i test stabilności odczytu

## 1.9 — Sesje pomiarowe i dokumentacja

- [ ] Nazwane projekty i sesje, notatki oraz znaczniki czasu na wykresie
- [ ] Zdjęcie badanego urządzenia przez systemowy wybór pliku/aparatu
- [ ] Porównanie zgodnych serii pomiarowych i filtrowanie
- [ ] Wyszukiwanie, sortowanie, edycja opisów i eksport JSON

## 2.0 — Niezawodny rejestrator laboratoryjny

- [ ] Rejestracja długotrwała jako usługa pierwszoplanowa z widocznym powiadomieniem i kontrolą zakończenia
- [ ] Zapis przyrostowy/checkpointy, odzyskanie niepełnej sesji po błędzie, limity pamięci
- [ ] Kontrola utraconych ramek, przerw, stanu USB i bezpieczne ponowne połączenie
- [ ] Test długotrwałej sesji, odłączenia, rotacji, restartu i niskiego poziomu pamięci

## 2.1 — Raportowanie i jakość danych

- [ ] Eksport raportu PDF: wykres, statystyki, notatki, parametry sesji
- [ ] Porównanie zgodnych przebiegów, trend i statystyki zakresu
- [ ] Ulepszony ekran diagnostyki z jakością odbioru i eksportem logów
- [ ] Testy regresji, czytelność małych ekranów i aktualizacja dokumentacji

## Zasady

- Brak interpolacji brakujących próbek ani obietnic częstotliwości większej niż rzeczywiste odczyty miernika.
- Alarmy aplikacji są pomocnicze, nie zastępują zabezpieczeń elektrycznych.
- Każde wydanie zwiększa versionName/versionCode, zachowuje stały klucz właściciela, przechodzi CI i udostępnia APK w GitHub Releases.
- Nie mieszamy różnych wielkości fizycznych ani specjalnych funkcji. Surowe dane nie są nadpisywane przez obliczenia.
- Kolejne etapy mogą być dopracowane na podstawie prób użytkownika na mierniku.
