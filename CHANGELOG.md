# Changelog

## Unreleased

### Changed

- Installateur Windows : ses propriétés indiquent maintenant l'entreprise, SV DATCORE.

## 1.3.0 - 2026-12-25

### Added

- Installation sur Windows : Datload ajoute lui-même son extension à Chrome et à Edge, depuis Chrome Web Store, à la première installation comme à la mise à jour. Le navigateur vous demande de l'accepter. À l'installation, une case permet de ne pas l'ajouter.
- Menu Outils, « Télécharger l'extension du navigateur » : Chrome, Edge et Opera ouvrent la page de l'extension dans Chrome Web Store. Il n'y a plus de dossier à charger à la main. Firefox ouvre la page de l'extension dans Firefox Add-ons ; avant, il ouvrait le site de SV DATCORE.

### Changed

- Extension ajoutée à la main : dès que celle de Chrome Web Store est active dans le même navigateur, elle lui donne ses réglages, puis se retire. Sans cela, chaque vidéo aurait deux boutons. Il faut la version 1.0.2 de l'extension des deux côtés.

## 1.2.0 - 2026-12-22

### Added

- Mises à jour automatiques, sur ordinateur : Datload cherche les nouvelles versions, les télécharge et les contrôle en arrière-plan, puis les installe quand sa fenêtre est fermée et qu'il n'a rien à faire, ou quand vous le quittez. Un téléchargement en cours n'est jamais interrompu. Un réglage permet de les désactiver.
- Mises à jour automatiques, sur Android : Datload cherche les nouvelles versions à son ouverture et vous propose de les installer. Android demande toujours votre accord.
- Extension : elle capture aussi les documents Word, Excel, PowerPoint et OpenDocument, les livres EPUB, les fichiers CSV et `.ipynb`, les archives `.bz2` et `.xz`, les sous-titres `.vtt`, et les formats WebM, MOV, M4A, OGG, Opus et FLAC. Si vous aviez retiré des types de la liste, elle ne change pas.
- Vidéos en streaming (HLS) : les flux dont les segments ont une adresse sans extension sont acceptés, après contrôle du premier segment.
- Explorer un site, sur ordinateur (menu Fichier) : donnez l'adresse d'une page, Datload suit ses liens et dresse la liste des images, vidéos, documents et autres fichiers. Vous filtrez par catégorie ou par nom, cochez, et téléchargez.
- Contenu d'un ZIP, sur ordinateur : dans la fenêtre d'ajout, un bouton montre les fichiers d'une archive avant de la télécharger. Il marche aussi pour les formats faits comme un ZIP (APK, EPUB, CBZ, JAR…), si le serveur accepte les téléchargements partiels.
- Quota de données, sur ordinateur et Android : au-delà du volume choisi, par exemple 5 Go par jour, les téléchargements s'arrêtent, puis reprennent d'eux-mêmes à la fin de la période. Sur Android, ils reprennent si l'application est encore ouverte, sinon à la prochaine ouverture.
- Liens FTP, sur ordinateur et Android : `ftp://…`, avec plusieurs connexions par fichier, la pause et la reprise, et un compte ou non. Les liens `ftps://` ne sont pas acceptés.
- Surveiller le presse-papiers, sur ordinateur (désactivé au départ) : copier le lien d'un fichier dans un autre logiciel ouvre la fenêtre pour le télécharger.
- Antivirus, sur ordinateur (désactivé au départ) : chaque fichier terminé est confié à Microsoft Defender, à ClamAV ou au logiciel de votre choix, et une alerte s'affiche en cas de menace, avec un bouton pour supprimer le fichier. L'arrêt automatique de l'ordinateur attend la fin des analyses.
- Exporter et importer la liste des téléchargements, sur ordinateur (menu Fichier) : le fichier exporté ne contient ni mot de passe, ni cookie, ni emplacement sur votre ordinateur. Les torrents ouverts depuis un fichier `.torrent` n'y sont donc pas, et Datload le signale. L'import accepte aussi un texte avec des liens, ou une liste exportée par Internet Download Manager (`.ef2`).
- Sons propres à Datload, sur ordinateur et Android : ajout d'un téléchargement, fin, échec, message et, sur ordinateur, ouverture d'une fenêtre. Avant, on entendait le son du système, et rien à l'ajout. Dans les paramètres, chaque son peut être remplacé, et un seul bouton les coupe tous.

### Fixed

- Extension, sur Firefox : quand Datload est fermé ou refuse un fichier, Firefox termine lui-même le téléchargement. Avant, il était annulé.
- Extension, sur Firefox : les vidéos en streaming (HLS) sont aussi trouvées sur les sites qui n'acceptent que les demandes de leur propre page. Avant, le bouton de la vidéo était barré.
- Extension : les fichiers dont le nom contient une apostrophe courbe, un « œ » ou des caractères chinois sont capturés.
- Extension : quand le site n'annonce pas la taille d'un fichier, la taille minimale ne l'écarte plus à tort.
- Extension : dans une fenêtre privée ou un conteneur, seuls les cookies de cette fenêtre sont utilisés.
- Extension : le message « Datload ne répond pas » s'affiche dans le bon onglet quand plusieurs fenêtres sont ouvertes.
- Extension : sur ordinateur, les liens `datload://` ne contiennent plus les cookies ni les identifiants du site.
- Pause et reprise : quand l'ordinateur est très occupé, une pause arrête toujours toutes les connexions. Avant, l'une d'elles pouvait continuer et abîmer le fichier à la reprise.
- Disque plein : les morceaux qui n'ont pas pu être écrits sont téléchargés à nouveau.
- Un fichier dont le site d'origine redirige vers un autre site : ce dernier ne reçoit plus l'adresse complète de votre page, seulement le nom du site.
- Français et italien : des textes affichaient deux apostrophes au lieu d'une.
- Français : les textes restés en anglais sont traduits. Bengali, hongrois, lituanien et polonais : des phrases n'affichaient pas le nombre, le dossier ou la version.
- Fenêtres de message, sur ordinateur : leur titre est dans votre langue, et une erreur porte un triangle d'alerte rouge au lieu d'une icône d'information.
- Fenêtre d'ajout : il arrivait, rarement, que le téléchargement ne puisse pas être ajouté alors que son nom et son dossier étaient corrects.
- « Recommencer le téléchargement » marche quand le serveur a changé entre-temps, et un fichier vide se termine.
- File d'attente : retirer un fichier en cours libère sa place, et un fichier arrêté pendant sa connexion n'est plus oublié.
- « Arrêter tout » arrête aussi les fichiers en cours de vérification, d'assemblage ou de conversion.
- Proxy : un mot de passe refusé n'est plus renvoyé en boucle. Si le script de configuration (PAC) ne répond pas, le téléchargement attend et le dit, au lieu de passer sans proxy.
- DNS sécurisé : les ordinateurs du réseau local restent joignables par leur nom.
- Vidéos en streaming (HLS) : les flux dont la liste passe par une redirection, ou dont le type est suivi d'un encodage, sont acceptés. Une vidéo terminée n'est plus vidée si l'application se ferme au dernier moment.
- Torrents : après une coupure, les sources sont rappelées. Un torrent que personne ne partage attend et laisse sa place aux autres, au lieu de finir en erreur.
- Torrents : un proxy activé pendant un téléchargement est suivi aussitôt.
- Torrents : les noms longs en écriture non latine sont raccourcis correctement. Un torrent de ce type commencé avec une ancienne version peut être téléchargé à nouveau.
- Torrents : un fichier `.torrent` remplacé sur le disque est relu, et changer le lien d'un torrent terminé permet de télécharger le nouveau.
- Un lien envoyé à Datload pendant que la fenêtre « Modifier » est ouverte ouvre la fenêtre d'ajout s'il ne correspond pas au fichier modifié.
- Mise à jour : le bouton marche encore après un essai annulé, et l'installation démarre quand le nom d'utilisateur contient `&`.
- Mise à jour sur Windows : les raccourcis et les associations que vous avez retirés ne reviennent pas.
- Mise à jour : quand son fichier est déjà téléchargé, elle s'installe au lieu d'attendre sans fin.
- Installation sur Windows : la version en place reste entière tant que la nouvelle n'est pas complète sur le disque. Avant, un disque plein ou un arrêt de l'ordinateur au mauvais moment laissait une application incomplète.
- Mise à jour sur Linux et macOS : si la nouvelle version ne peut pas être copiée, l'ancienne est remise en place.
- Installation sur Linux : le fichier téléchargé est contrôlé avant d'être installé.
- API locale : la clé ne change plus à chaque démarrage, et une demande incorrecte reçoit une réponse claire.
- Ligne de commande : `--header` garde les valeurs qui contiennent « : » ou « = », et un dossier relatif part du dossier où la commande est lancée.
- Android : après un arrêt par le système, les téléchargements reprennent avec le service.
- Android : tourner le téléphone ne ferme plus les onglets du navigateur, et une page trop lourde ne ferme plus l'application.
- Android : les liens vers d'autres applications s'ouvrent, un fichier `.torrent` illisible ne ferme plus l'application, et les anciennes mises à jour sont effacées.

### Security

- Windows : les fichiers téléchargés sont marqués comme venant d'Internet, comme le font les navigateurs. Windows contrôle alors un programme avant son premier démarrage, et Office ouvre un document en mode protégé.
- Android : une page web ouverte dans le navigateur de Datload ne peut plus lancer un téléchargement sans votre accord, ni agir sur une autre page.
- Ordinateur : les autres comptes et programmes sans vos droits ne peuvent plus donner d'ordres à Datload, et la clé de l'API est tirée au hasard de façon sûre.
- Android : les mots de passe et les cookies enregistrés ne sont plus dans la sauvegarde automatique.

## 1.1.0 - 2026-12-21

### Added

- Torrents, sur ordinateur et Android : collez un lien magnet, ou ouvrez un fichier `.torrent` (menu Fichier, glisser-déposer ou double-clic). Vous choisissez les fichiers à garder, puis la file d'attente, la pause, la reprise et les limites de vitesse marchent comme pour les autres téléchargements.
- Torrents : Datload partage ce qu'il a reçu pendant le téléchargement, 256 Ko par seconde au plus, et s'arrête dès que c'est terminé.
- Torrents sur Windows : l'installation propose d'ouvrir les liens magnet et les fichiers `.torrent` avec Datload. Elle ne remplace jamais le choix d'un autre logiciel. Il n'y a pas de moteur pour Windows ARM : l'application le dit.
- Vidéos en streaming (HLS) : les flux fMP4 (`.m4s`) sont téléchargés et donnent un fichier `.mp4`.
- Extension : le bouton s'affiche sur toutes les vidéos. Quand une vidéo n'est pas téléchargeable, il est barré et explique pourquoi.
- Extension : les flux dont l'adresse ne finit pas par `.m3u8` sont reconnus, ainsi que les lecteurs qui travaillent en arrière-plan de la page.
- Extension : elle est livrée avec l'application sur ordinateur. Au premier lancement, une fenêtre aide à l'ajouter à Chrome, Edge, Opera, Brave ou Vivaldi, une seule fois.
- Extension : elle se met à jour toute seule avec l'application et se recharge sans intervention.
- Installation sur Windows : prête à proposer l'extension à Chrome et Edge dès qu'elle sera publiée dans leurs magasins.

### Performance

- Téléchargements plus rapides quand les connexions n'ont pas toutes la même vitesse : celles qui ont fini prennent le travail des plus lentes. Avant, une seule connexion lente retardait tout le fichier.
- Une connexion qui ne répond plus est remplacée en quelques secondes, au lieu de bloquer la fin du fichier.
- File d'attente : le fichier suivant commence dès que le précédent est terminé, sans pause entre les deux.
- Les données sont écrites sur le disque par grands blocs, sans que les connexions s'attendent entre elles. Sur Android, après une nouvelle installation, le fichier n'est plus rempli de zéros avant de commencer.
- Un serveur qui refuse les connexions en trop (erreurs 429 et 503) garde celles qui marchent ; les autres attendent qu'une place se libère. Un fichier refusé parce que les autres téléchargements du même site occupent toutes les places attend leur fin, au lieu de finir en erreur ; pendant ce temps, un fichier d'un autre site prend sa place dans la file d'attente.
- Les nouvelles files d'attente téléchargent 3 fichiers à la fois au lieu de 2.
- Ajout de nombreux liens : chaque lien n'est vérifié qu'une fois auprès du serveur, et l'historique n'est relu qu'une fois au moment de l'ajout.
- Vidéos en streaming (HLS) : les segments sont assemblés plus vite à la fin du téléchargement.
- YouTube : la vidéo MP4 terminée est réécrite une fois de moins sur le disque.

### Fixed

- Coupure de réseau : les téléchargements attendent plus longtemps son retour, et une file d'attente n'abandonne plus tous ses fichiers en quelques secondes.
- File d'attente : elle ne s'arrête plus toute seule quand plusieurs fichiers commencent en même temps.
- Changement du nombre de téléchargements simultanés : un fichier mis en attente pour respecter la limite reprend toujours ensuite.
- « Arrêter tout » arrête aussi les téléchargements qui attendent le retour du réseau.
- La fenêtre d'un téléchargement ne revient plus au premier plan à chaque nouvel essai.
- Limite de vitesse : la vitesse choisie est atteinte, elle restait nettement en dessous avec les sites en HTTPS.
- Vidéos en streaming (HLS) : quand tous les segments sont des morceaux d'un même fichier, l'application ne demande que le bon morceau, au lieu du fichier entier à chaque fois.
- Vidéos en streaming (HLS) : les fichiers temporaires sont tous effacés sur Windows, quand la vidéo est terminée ou quand on supprime un téléchargement en cours. Avant, une partie restait sur le disque.
- Vidéos en streaming (HLS) : quand le lien d'une vidéo a expiré et que vous en donnez un nouveau, seuls les segments manquants sont téléchargés, avec le nouveau lien. Avant, ils étaient toujours demandés avec l'ancien et le téléchargement restait bloqué.
- Vidéos en streaming (HLS) : quand les liens des segments expirent pendant le téléchargement, l'application relit la liste de la vidéo et continue avec les nouveaux liens. Avant, le téléchargement s'arrêtait avec une erreur.
- Fin d'un téléchargement : quand les derniers morceaux arrivent en même temps, le fichier n'est plus assemblé deux fois.
- Torrents : les sources découvertes lors de la lecture d'un lien magnet sont conservées au démarrage du téléchargement, les délais s'adaptent aux connexions lentes et un torrent sans source joignable réessaie automatiquement en gardant sa reprise.
- Extension : si Datload ne répond pas ou refuse un fichier capturé, le navigateur reprend et termine le téléchargement d'origine sans le perdre.
- Extension : l'exclusion de YouTube couvre aussi le clic droit, les sélections de plusieurs liens, les liens courts et les lecteurs intégrés, avant toute lecture de cookies.
- Extension : le son et les sous-titres d'une vidéo ne sont plus proposés comme d'autres vidéos.

## 1.0.0 - 2026-12-15

### Added

- Première version de Datload : nouveau nom, nouvelle icône et nouvelles images d'installation.
- Nouvel écran d'accueil sur ordinateur : barre latérale de navigation, grande barre « colle un lien » et vue en cartes avec une vignette colorée par type de fichier (films, musique, jeux et logiciels, YouTube…).
- Même écran d'accueil sur Android, adapté au téléphone et à la tablette : barre latérale avec les filtres, les catégories et les files d'attente, barre « colle un lien » et téléchargements en cartes.
- Bouton pour passer de la vue en cartes à la vue en tableau ; le choix est gardé entre deux lancements.
- Thème Datload (violet et lavande), en version sombre et claire, appliqué par défaut.
- Extension Datload pour Chrome, Edge, Opera, Brave, Vivaldi et Firefox, avec un bouton de téléchargement sur les vidéos et le choix de la qualité pour les vidéos en streaming.
- YouTube sur ordinateur : collez le lien d'une vidéo, choisissez le format et la qualité, puis téléchargez avec la file d'attente, la pause et la reprise habituelles. En vidéo : MP4, MKV, WebM, MOV, AVI et FLV, jusqu'à la meilleure qualité proposée. En audio, pour la musique : MP3, M4A, Opus, FLAC, WAV, OGG, AAC et ALAC.

### Fixed

- Ajout de plusieurs liens : la taille totale de la sélection ne compte plus deux fois le premier fichier.
- Vidéos en streaming (HLS) : les segments sont demandés avec les mêmes en-têtes que la liste de lecture, ce que beaucoup de sites exigent.
- Vidéos en streaming (HLS) : un segment refusé par le serveur est retenté puis signalé, au lieu de laisser le téléchargement bloqué.
- Les cookies d'un site ne suivent plus une redirection vers un autre site pendant un téléchargement.
- Un site web ouvert dans le navigateur ne peut plus envoyer de téléchargement à l'application ni la commander : seuls l'extension Datload et les programmes de l'ordinateur y ont accès.
- Extension : quand « Envoyer les cookies » est désactivé, la capture automatique des liens ne les transmet plus à l'application.
- Un lien `datload://` montre toujours la fenêtre d'ajout, même s'il demande un téléchargement silencieux.
- Mise à jour automatique : le fichier téléchargé est comparé à l'empreinte publiée par GitHub, et refusé s'il ne correspond pas.
- Mise à jour de la version zip sur Windows : elle fonctionne aussi quand le dossier contient des espaces, des accents ou des caractères comme `&`, et l'ancienne version est remise en place si la copie échoue.
- Recherche de mises à jour : elle passe par le proxy choisi dans les réglages, et l'absence de version publiée n'est plus une erreur.
- Désinstallation sur Windows : elle retire aussi le démarrage automatique, les bibliothèques et l'enregistrement dans les navigateurs. L'assistant existe en français.
- Port de l'extension déjà pris au lancement : l'application réessaie jusqu'à ce qu'il soit libre, au lieu de désactiver la connexion.
- Sur ordinateur, l'application ne s'ajoute plus elle-même au démarrage : c'est un choix dans les réglages.
- L'application installée écrit un journal, `.datload/system/log/AppLog.log`, utile en cas de problème.
- Ligne de commande : `download show` sans numéro montre tous les téléchargements.
- Android : les boutons d'une notification agissent sur le bon téléchargement quand il y en a plusieurs.
- Android : les autres applications du téléphone ne peuvent plus arrêter Datload ni ses téléchargements.
