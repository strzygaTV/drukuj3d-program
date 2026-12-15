# Pogoda – apka dla seniora

Osobna, prosta apka Android (`pl.pogoda.senior`) wycięta z modułu Pogoda (narzedzia/pogoda). Nie ma w niej nic z DRUKUJ 3D.

- Strona: `app/src/main/assets/www/` (index.html, pogoda.js, pogoda.css, Leaflet 1.9.4 – BSD-2).
- Duże kafle, ostrzeżenia dla seniora (ślisko, wiatr, burza, mróz, upał, parasol), dziś/jutro, godzina po godzinie, 7 dni, mapa opadów, czytanie na głos, 3 wielkości liter.
- Dane: Open-Meteo (użytek niekomercyjny, prywatnie), RainViewer, EUMETSAT, OpenStreetMap. Wysyłane są tylko współrzędne miejscowości.
- Budowa: .github/workflows/pogoda-apk.yml w repo drukuj3d-program → publiczne wydanie „pogoda” (Pogoda.apk + pogoda.json), z którego apka sama się aktualizuje.
