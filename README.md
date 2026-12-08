# Docket

Schlichte Android-App für Todos und Notizen. Alle Daten bleiben lokal auf dem Gerät.
Die Oberfläche ist auf Englisch und Deutsch verfügbar (folgt der Gerätesprache).

## Funktionen

**Todos**
- Beliebig viele Ebenen, auf- und zuklappbar
- Schnell erfassen: unten eintippen und Enter; in einer Zeile mit Enter direkt den nächsten Punkt anlegen
- Verschieben per langem Druck und Ziehen (horizontal ziehen = Ebene ändern) oder über die Werkzeugleiste/das Menü
  (einrücken, ausrücken, hoch, runter, „Verschieben nach …“)
- Erledigt-Markierung, erledigte ein-/ausblenden, Löschen mit „Rückgängig“
- Details: Fälligkeitsdatum (optional mit Uhrzeit), Erinnerung (z. B. 15 Min. oder 1 Tag vorher) als
  Push-Benachrichtigung mit „Erledigt“ und „In 1 Std.“, Notiztext, Fotos/Bilder/Skizzen, Unterpunkte

**Notizen**
- Gruppen (auf- und zuklappbar, umbenennen, sortieren), Suche
- Text in beliebiger Länge plus beliebig viele Zeichnungen
- Zeichnen: Stift, Marker, Radierer, Linie, Pfeil, Rechteck, Ellipse, 10 Farben, 4 Strichstärken,
  Rückgängig/Wiederholen, Zoomen/Verschieben mit zwei Fingern, Seite verlängern,
  optional „nur mit Stift zeichnen“ (S Pen)
- Fotos direkt aufnehmen oder aus der Galerie laden und hineinzeichnen
- Teilen (z. B. WhatsApp, Mail) als Text + Bilder oder als PDF

**Allgemein**
- Hell-Modus mit dezentem Grün- oder Blauton, Dunkel-Modus in neutralen Grautönen
- Tablet-Layout mit Seitenleiste
- Sicherung/Wiederherstellung als ZIP (Einstellungen → Daten)

## Technik

- Kotlin, Jetpack Compose (Material 3), Room, Navigation Compose, Coil
- minSdk 26 (Android 8.0) – läuft damit auch auf dem Galaxy Tab S3 (Android 9)
- IDs sind UUIDs und alle Einträge haben `updatedAt`-Zeitstempel; das ZIP-Sicherungsformat (`data.json` +
  `media/`) eignet sich als Grundlage für eine spätere Synchronisation mit einem eigenen Server.

## Bauen und installieren

In Android Studio öffnen und auf dem Gerät ausführen, oder:

```bash
./gradlew :app:installDebug
```

Die Release-Variante ist zum direkten Installieren mit dem Debug-Schlüssel signiert.
