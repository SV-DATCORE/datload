<div align="center">
  <img width="140" src="assets/logo/app_logo_with_background.svg" alt="Logo Datload">
  <h1>Datload</h1>
  <p>Le gestionnaire de téléchargement rapide pour Windows, macOS, Linux et Android.</p>
  <p><a href="https://svdatcore.com/telecharger/datload"><strong>Télécharger la dernière version</strong></a></p>
</div>

## Télécharger

Téléchargez Datload sur [svdatcore.com/telecharger/datload](https://svdatcore.com/telecharger/datload) ; le site propose directement le fichier adapté à votre appareil :

| Appareil | Fin du nom du fichier |
|---|---|
| Windows | `windows_x64.exe` |
| Windows ARM | `windows_arm64.exe` |
| Android 8 ou plus récent | `android_universal.apk` |
| Mac avec puce Apple | `mac_arm64.dmg` |
| Mac Intel | `mac_x64.dmg` |
| Linux | `linux_x64.tar.gz` |
| Linux ARM | `linux_arm64.tar.gz` |

## Fonctions

- Téléchargements accélérés (plusieurs connexions par fichier) et reprise après coupure
- Capture des vidéos en streaming (HLS) depuis le navigateur
- Vidéos et musique de YouTube sur ordinateur, au format de votre choix (MP4, MKV, WebM, MP3, M4A, FLAC…)
- Torrents : liens magnet et fichiers `.torrent`, avec le choix des fichiers à garder (sauf sur Windows ARM)
- Liens HTTP, HTTPS et FTP
- Exploration d'un site : la liste de ses images, vidéos et documents, à filtrer et à télécharger (sur ordinateur)
- Contenu d'une archive ZIP visible avant de la télécharger (sur ordinateur)
- Files d'attente et planificateur, limite de vitesse, quota de données
- Surveillance du presse-papiers et contrôle des fichiers par l'antivirus, au choix (sur ordinateur)
- Export et import de la liste des téléchargements (sur ordinateur)
- [Extension](browser-extension/README.md) pour Chrome, Edge, Opera, Brave, Vivaldi et Firefox, avec un bouton de téléchargement sur les vidéos
- Mises à jour automatiques, sans interrompre un téléchargement (sur Android, avec votre accord)
- Thèmes clair et sombre

## Compiler le projet

Il faut un JDK 25. Le moteur des torrents vient des versions publiées de [jlibtorrent](https://github.com/frostwire/frostwire-jlibtorrent) ; Gradle vérifie son empreinte.

```bash
./gradlew :desktop:app:run
```

## Licence

Datload est distribué sous licence Apache 2.0 : voir [LICENSE](LICENSE) et [NOTICE](NOTICE).

---

<p align="center">Powered by <a href="https://svdatcore.com" target="_blank" rel="noopener" style="text-decoration: none;">SV&nbsp;DATCORE</a></p>
