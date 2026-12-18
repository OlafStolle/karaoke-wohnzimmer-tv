![Karaoke Wohnzimmer – Android TV mit Liedtext, Kamerabild und REAL-Einblendung](docs/wohnzimmer.svg)

# Karaoke Wohnzimmer

**Such dir in der YouTube-App am Fernseher ein Lied aus, nimm die Fernbedienung und sing los.** Die USB-Kamera zeigt euch direkt über dem Video. Wer den Abend mit anderen teilen möchte, kann das Bild für Facebook Live während des Songs neu aufteilen. Dafür reicht ein kompatibler Android TV.

*Android TV karaoke with a USB webcam, room audio and five switchable Facebook Live layouts. The TV menus support German and Cebuano.*

[Erster Start](#erster-start) · [Sendebild](#sendebild) · [Facebook Live](#facebook-live) · [Selbst bauen](#selbst-bauen) · [Ausblick](#ausblick)

## Erster Start

1. USB-Webcam anschließen und **Karaoke Wohnzimmer** öffnen. Kamera, Mikrofon und „Über anderen Apps einblenden“ freigeben.
2. Eine der vier Ecken auswählen. In der normalen YouTube-App am TV einen Karaoke-Titel suchen. Die Vorschau bleibt lokal.
3. Das Kamerabild anklicken, um das Menü zu öffnen. Mit dem optionalen Bedienungshilfedienst **Karaoke-Tasten** geht das auch über die rote Taste oder zweimal schnell ↑. Zurück oder ↓ schließt das Menü.
4. **Zurück zu YouTube** schließt bei laufender Kamera das Menü und gibt die darunterliegende App frei. So bleibt das laufende Video offen. Falls gerade eine andere App zu sehen ist, wähle **YouTube öffnen**. Beim Start kann YouTube nach dem Profil fragen.

Deutsch ist voreingestellt. Im Menü lässt sich auf **Cebuano** umschalten.

## Sendebild

Die Kamera kann auf dem Fernseher in ihrer Ecke bleiben, während die Zuschauer eine andere Aufteilung sehen. Über das Kameramenü lässt sich die Ansicht während der Übertragung wechseln.

| Ansicht | Was das Publikum sieht |
| --- | --- |
| Wie am TV | Die freigegebene TV-Ansicht mit der gewählten Kameraecke |
| Nebeneinander | Links der Bildschirm, rechts die Kamera |
| Übereinander | Oben der Bildschirm, unten die Kamera |
| Kamera rechts oben | Großes Bildschirmbild mit fester Kamera oben rechts |
| Nur Kamera | Die Webcam füllt das gesamte Video |

**Ton** kommt ausschließlich vom Mikrofon der Webcam. Die Musik ist so zu hören, wie sie im Raum ankommt. Das kleine **REAL** unten rechts ist eine grafische Kennzeichnung ohne technische Echtheitsprüfung.

## Facebook Live

| Zugang | So funktioniert er |
| --- | --- |
| **Live Profil 1 / Live Profil 2** | Für eine eigene, passend freigeschaltete [Meta-App](https://developers.facebook.com/apps/) App-ID und Client-Token einmal am TV eingeben. Den Gerätecode per QR am Handy bestätigen. Die App fragt `public_profile` und `publish_video` an. Ein Konto wählen und mit sechsstelliger PIN speichern. Weitere Profile lassen sich unter **Einstellungen → Profile einrichten** hinzufügen. |
| **[Live Producer](https://www.facebook.com/live/producer)** | Unter **Einstellungen** verfügbar. Der QR-Code öffnet die Website. Dort Streaming-Software wählen, Autostart deaktivieren, Zielgruppe prüfen und einen temporären Stream-Schlüssel am TV eingeben. Veröffentlichung, Status und Chat werden in Live Producer kontrolliert. |

Beim Geräte-Login zuerst **Live vorbereiten** öffnen. Die Auswahl beginnt mit **Nur ich**. **Freunde** umfasst den Freundeskreis. Eine Freigabe für genau eine weitere Person bietet diese Version nicht. Die gewählte Zielgruppe vor jeder Sendung kontrollieren.

**Chat testen** zeigt zwei Beispielnachrichten unter der Kamera. Für echte Kommentare bei der Vorbereitung **Chat unter der Kamera** auswählen oder beim Senden **Chat ein** bestätigen. Der Chat kann für Zuschauer sichtbar sein. Mit **Chat aus** verschwindet er wieder.

Die Bildschirmfreigabe bestätigen, den Song wählen und im Kameramenü **Start prüfen** öffnen. Erst nach der letzten Bestätigung sendet die App. Beim Geräte-Login zeigt der TV **LIVE** nur bei aktueller Bestätigung durch Facebook.

> **Vor dem Senden**
> Android kann den ganzen Bildschirm übertragen, einschließlich Menüs, Benachrichtigungen und Chat. Geschützte Videos können schwarz bleiben. Nur Inhalte mit entsprechender Freigabe senden und alle Personen im Raum vorher fragen. Ein Test mit „Nur ich“ überträgt bereits Daten an Facebook.

### Eigene Einrichtung

Das Projekt enthält keine eingerichteten Konten, Signaturschlüssel oder privaten Server. Die Meta-Konfiguration liegt lokal in den App-Einstellungen. Gespeicherte Profilzugänge sind mit PIN und Android Keystore verschlüsselt. Für die Geräteanmeldung die eigene Android-Registrierung mit Paket `app.karaoke.wohnzimmer`, Aktivität `app.karaoke.wohnzimmer.Home` und der Signatur des eigenen Builds verwenden. Die verfügbaren Funktionen hängen von der Freigabe der App und des Kontos bei Meta ab.

Niemals Facebook-Passwort oder App-Secret in den Fernseher eingeben. Auch in Fehlerberichten bitte QR-Codes, Stream-Schlüssel, Tokens, Kontonamen und private Bilder weglassen.

## Selbst bauen

**Gerät** · Android TV ab API 28 mit YouTube für TV, Bildschirmfreigabe, OpenGL ES 2.0 und H.264-Encoder. Die externe Kamera muss Android 1280 × 720 in NV21 anbieten. Der Audioeingang wird derzeit auf USB-Geräte mit „Web Camera“ oder der Kennung `0x5a3:0x9331` im Gerätenamen begrenzt. Fehlt dieser Eingang, startet die Übertragung nicht.

**Entwicklung** · Linux, Bash, JDK 17 oder neuer, Android SDK mit Plattform 34, Build Tools 36.1.0 und Platform Tools. Dazu curl, unzip, OpenSSL und sha256sum. `ANDROID_HOME` muss auf das SDK zeigen.

```bash
./build.sh test
./build.sh
"$ANDROID_HOME/platform-tools/adb" install -r build/karaoke-debug.apk
```

Der letzte Befehl installiert die App auf einem bereits verbundenen Testgerät. Für ein anderes SDK lassen sich `BUILD_TOOLS_VERSION` und `ANDROID_JAR` setzen. Beim ersten Lauf lädt das Skript die benötigten Pakete und prüft SHA-256. Der lokale Testschlüssel und das Passwort liegen unter `build/`. Dieses Verzeichnis privat halten. Wer den Schlüssel löscht, braucht für spätere Updates eine neue Installation.

Die Tests simulieren Facebook lokal und prüfen Anmeldung, Ablehnung, Live-Status, Kommentare, Sprachwechsel und PIN-Schutz. Kamera, Mikrofon, Videobild und die echte Freigabe durch Facebook müssen auf dem jeweiligen Gerät getestet werden.

### Unter der Haube

[Show](app/Show.java) zeichnet das Kamerafenster und steuert das Menü. [Mixer](app/Mixer.java) kombiniert Bildschirm und Kamera mit OpenGL. [Sender](app/Sender.java) codiert H.264 und AAC und überträgt per RTMPS. [Meta](app/Meta.java) verwaltet die Geräteanmeldung und den Live-Status.

Das Projekt verwendet unter anderem [RootEncoder](https://github.com/pedroSG94/RootEncoder), [ZXing](https://github.com/zxing/zxing), [Kotlin](https://github.com/JetBrains/kotlin) und [Kotlin Coroutines](https://github.com/Kotlin/kotlinx.coroutines). Die genauen Versionen und Prüfsummen stehen im [Build-Skript](build.sh).

## Ausblick

**Mehrere Kameras über einen optionalen Computer** sind geplant. Eine zweite Kamera könnte die ganze Gruppe zeigen, während die TV-Kamera auf die singende Person gerichtet bleibt. Die Idee ist, weitere Kameras am PC im Heimnetz freizugeben, am TV in der Vorschau anzusehen und per Fernbedienung umzuschalten. Der Raumton soll dabei durchlaufen. Die aktuelle Version verwendet eine einzelne Kamera direkt am TV.
