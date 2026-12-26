# End City Finder (Minecraft 1.21.11, Fabric)

Zeigt im End oben links deine Koordinaten und die 10 nächsten End-Cities
im Umkreis von 5000 Blöcken. Taste J blendet die Anzeige ein/aus.

## Bauen (Windows)
1. JDK 21 installieren (z. B. Temurin von adoptium.net).
2. ZIP entpacken, im Ordner die Eingabeaufforderung öffnen.
3. `gradlew.bat build` ausführen (beim ersten Mal dauert es einige Minuten).
4. Die Mod liegt danach in `build\libs\endcity-finder-1.0.0.jar`.
   (Nicht die Datei mit `-sources` nehmen.)

Linux/macOS: `sh gradlew build`

## Installieren
1. Fabric Loader für 1.21.11 installieren (fabricmc.net/use).
2. Fabric API für 1.21.11 und die gebaute Jar in den `mods`-Ordner legen.

## Grenzen
- Nur Einzelspieler und selbst geöffnete LAN-Welten (als Host). Auf Servern
  kennt der Client den Seed nicht.
- Die Liste sagt nicht, ob eine Stadt ein Schiff hat oder schon geplündert ist.
- In Chunks, die mit einer älteren Spielversion erzeugt wurden, kann die
  Welt vom berechneten Ergebnis abweichen.
