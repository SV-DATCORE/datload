# Signer Datload pour Windows

Une version signée affiche « SV DATCORE » au lieu de « Éditeur inconnu ». L'avertissement de Windows ne disparaît pas dès le premier jour : il s'efface quand assez de personnes ont installé des versions signées avec le même certificat.

Le certificat sert seulement pour Windows. Les fichiers pour Mac, Linux et Android ne changent pas.

## Une seule fois : le certificat

1. Demandez à Certum s'ils acceptent une entreprise enregistrée en Haïti, et quels papiers ils veulent.
2. Achetez [Standard Code Signing in the Cloud](https://shop.certum.eu/standard-code-signing-in-the-cloud.html), au nom de l'entreprise et pas à celui d'une personne. Le nom du certificat doit contenir `SV DATCORE`. S'il est différent, changez `$PublisherName` dans `signing.ps1`.
3. Installez l'application SimplySign sur le téléphone, et SimplySign Desktop sur l'ordinateur.
4. Il faut aussi, sur l'ordinateur : le Windows SDK (outils de signature), NSIS et GitHub CLI.

La clé reste chez Certum. Ne la mettez pas dans GitHub, et ne donnez à personne le code du téléphone.

## À chaque version

1. Envoyez le tag, par exemple `v1.4.0`. GitHub fabrique les fichiers et crée un **brouillon** : ne le rendez pas public tout de suite.
2. Placez le dossier du projet à cette version : `git checkout v1.4.0`.
3. Ouvrez SimplySign Desktop et connectez-vous avec le code du téléphone.
4. Lancez :

   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts\windows\sign-release.ps1 1.4.0 -Upload
   ```

5. Rendez le brouillon public, puis mettez le site à jour.

Sans `-Upload`, les fichiers signés restent dans `build\windows-signing\1.4.0` et rien n'est envoyé.

## Ce que fait la commande

- Elle télécharge les archives Windows du brouillon (x64 et ARM) et contrôle leur empreinte.
- Elle signe les programmes que personne n'a signés, y compris ceux des fichiers JAR, comme le moteur des torrents. Ceux qui sont déjà signés, par exemple par Microsoft, gardent leur signature.
- Elle refait l'installateur avec ces programmes, puis le signe, ainsi que le programme de désinstallation.
- Elle recalcule les fichiers `.md5` et remplace les fichiers du brouillon.

Elle s'arrête sans rien envoyer si le certificat manque, si la version est déjà publique, ou si le projet n'est pas exactement à cette version.

## Essayer sans le certificat

```powershell
keytool -genkeypair -alias test -keyalg RSA -validity 2 -dname "CN=Datload Test" -ext ExtendedKeyUsage=codeSigning -storetype PKCS12 -keystore test.pfx -storepass essai-datload
$env:DATLOAD_SIGN_TEST_PASSWORD = 'essai-datload'
powershell -ExecutionPolicy Bypass -File scripts\windows\sign-release.ps1 1.4.0 -TestCertificate test.pfx -Archives C:\dossier\des\zip
```

Windows ne fait pas confiance à ces fichiers, et la commande refuse de les envoyer.
