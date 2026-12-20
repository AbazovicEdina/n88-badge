# Prompt for an independent review

The app's users read German, so this prompt is in German. Copy it into an AI assistant of your choice together with the link to
this repository, and name the version you have installed (in the app under "Einstellungen", at the very bottom).

```text
Prüfe den öffentlichen Quellcode dieser Android-App für die Version, die ich nenne (Git-Tag), unabhängig und kritisch auf
Datenschutz und Sicherheit. Untersuche nur das Repository, nicht meine persönlichen Inhalte. Ändere nichts.

Ich möchte wissen: Welche Daten verarbeitet die App auf meinem Handy? Was kann das Handy verlassen? Kann der Mensch, der die
App entwickelt, meine Inhalte oder meine Nutzung sehen?

Prüfe besonders:
- Berechtigungen im Manifest, auch die, die durch Bibliotheken dazukommen
- Netzwerkzugriffe, Links nach außen, Statistik, Fehlerberichte, Fernzugriff
- Speicherung von Fotos, Videos, Playlists und Bluetooth-Daten, Protokolldateien, Backups
- Bluetooth-Befehle an das Badge
- direkte und indirekte Abhängigkeiten
- Updates, Signatur und Release-Ablauf (docs/release.md)
- ob PRIVACY.md mit dem Code übereinstimmt

Übernimm Aussagen aus der Dokumentation nicht ungeprüft. Nenne Dateien und Zeilen als Beleg. Trenne nachgewiesene Probleme,
mögliche Risiken und Dinge, die du nicht prüfen konntest. Sag ausdrücklich, wenn du nicht alle Dateien oder die APK einsehen
konntest. Erkläre mir, wie ich Prüfsumme und Zertifikat meines Downloads vergleiche, und dass weder öffentlicher Quellcode noch
eine KI-Prüfung ein Beweis für Sicherheit ist. Beginne mit einer kurzen, verständlichen Zusammenfassung.
```
