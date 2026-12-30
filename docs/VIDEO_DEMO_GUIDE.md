# Guide d'Enregistrement Vidéo — Démonstration TP7 (5 à 8 minutes)

Ce script vous permet d'enregistrer une vidéo fluide, professionnelle et convaincante (sans montage complexe) démontrant votre carte à puce étudiante Java Card + jCardSim à un évaluateur hors ligne.

> **Outils d'enregistrement gratuits recommandés :** OBS Studio, Xbox Game Bar (`Win + G` sur Windows), Capture d'écran macOS (`Cmd + Shift + 5`), ou SimpleScreenRecorder sur Linux. Enregistrez en **1080p** avec une taille de police lisible dans le terminal (`14–16 pt`).

---

## Préparation avant de lancer l'enregistrement (1 minute)

1. Ouvrez votre **GitHub Codespace** en plein écran.
2. Ouvrez un terminal propre (`clear`) à la racine du dépôt (`TP7_Secure_Student_Smart_Card`).
3. Vérifiez que le dépôt est à jour :
   ```bash
   git pull origin main
   ```
4. Gardez deux onglets prêts dans votre navigateur :
   - **Onglet 1 :** GitHub Codespaces (éditeur + terminal).
   - **Onglet 2 :** Le tableau de bord web (qui s'ouvrira sur le port `8080`).

---

## Script minuté (Durée cible : ~6 min 30 s)

### Séquence 1 — Présentation du projet et de l'architecture (`00:00 – 00:50`)
- **Écran :** Explorateur de fichiers Codespaces (montrer `StudentCardApplet.java`, `SmartCardSimulator.java`, `WebDemoServer.java`, `src/main/resources/web/`, `src/test/`).
- **Actions :**
  - Ouvrir brièvement `StudentCardApplet.java` sur les constantes (`CLA_PROPRIETARY`, `INS_*`, `AREA_*`, `OwnerPIN`).
- **À dire à l'oral :**
  > « Bonjour. Je présente le projet TP7 : une carte à puce étudiante sécurisée développée en Java Card et exécutée sur le simulateur jCardSim. Toute la logique de sécurité — vérification du code PIN avec `OwnerPIN`, blocage après 3 erreurs, identification étudiante et politique de contrôle d'accès — est implémentée dans l'applet `StudentCardApplet`. Il s'agit d'une simulation logicielle JCRE et non d'une carte physique. »

---

### Séquence 2 — Exécution des 44 tests automatisés (`00:50 – 01:45`)
- **Écran :** Terminal Codespaces.
- **Commande à taper :**
  ```bash
  bash run-tests.sh
  ```
- **Résultat attendu à l'écran :**
  - OpenJDK 17 et Apache Maven détectés.
  - `StudentCardAppletTest`: 24 tests, `SmartCardSimulatorTest`: 10 tests, `WebDemoServerTest`: 10 tests.
  - `Tests run: 44, Failures: 0, Errors: 0, Skipped: 0` et `BUILD SUCCESS`.
- **À dire à l'oral :**
  > « Je lance la suite complète via `run-tests.sh`. Les 44 tests JUnit 5 couvrent l'applet APDU, le pont jCardSim et l'API HTTP. Tous passent avec zéro échec et zéro erreur. »

---

### Séquence 3 — Démonstration rapide en ligne de commande (`01:45 – 02:30`)
- **Écran :** Terminal Codespaces.
- **Commande à taper :**
  ```bash
  mvn -q compile exec:java -Dexec.mainClass="com.usthb.smartcard.DemoRunner"
  ```
- **Résultat attendu à l'écran :**
  - Défilement des 21 étapes APDU (`80 50 00 00`, `80 20 00 00 04 ** ** ** **`, `ALLOWED`/`DENIED`, `63C2`, `63C1`, `6983`).
- **À dire à l'oral :**
  > « `DemoRunner` exécute 21 échanges APDU réels contre jCardSim. On remarque que les octets de PIN sont toujours masqués par des astérisques `**` dans les journaux. »

---

### Séquence 4 — Lancement du tableau de bord web (`02:30 – 03:00`)
- **Écran :** Terminal Codespaces → bascule vers le navigateur.
- **Commande à taper :**
  ```bash
  mvn -q compile exec:java -Dexec.mainClass="com.usthb.smartcard.WebDemoServer"
  ```
- **Actions :**
  - Cliquer sur **Open in Browser** (notification port `8080`, ou onglet **Ports** → port `8080` → icône globe).
- **Résultat attendu à l'écran :**
  - Carte virtuelle affichant `ACTIVE`, `UNAUTHENTICATED`, `PIN Tries: 3 / 3`.
  - Journal APDU : `GET_STATUS` | `80 50 00 00` | `STATUS=ACTIVE;AUTH=0;TRIES=3` | `9000`.

---

### Séquence 5 — Sécurité avant authentification & PIN malformé (`03:00 – 03:45`)
- **Écran :** Navigateur (port `8080`).
- **Actions :**
  1. Cliquer sur **Get Student Info** → bannière rouge `SW 6982` (*Security status not satisfied*), aucune donnée affichée.
  2. Cliquer sur **Library** → `LIBRARY: REJECTED — SW 6982`.
  3. Taper `12ab` dans le champ **4-Digit PIN** → cliquer **Verify PIN**.
- **Résultat attendu :**
  - Log APDU : `VERIFY_PIN` | `80 20 00 00 04 ** ** ** **` | `SW 6A80`.
  - **Point clé visible :** `PIN Tries` reste à **`3 / 3`** (un format invalide ne consomme pas de tentative).
- **À dire à l'oral :**
  > « Avant authentification, la carte refuse l'identification et l'accès avec `6982`. De plus, un PIN malformé comme `12ab` est rejeté avec `6A80` sans consommer d'essai. »

---

### Séquence 6 — Authentification, identification et contrôle d'accès (`03:45 – 04:50`)
- **Écran :** Navigateur (port `8080`).
- **Actions :**
  1. Taper `1234` → cliquer **Verify PIN** → badge passe à **`AUTHENTICATED`**, log `80 20 00 00 04 ** ** ** **` | `9000`.
  2. Cliquer **Get Student Info** → affiche `USTHB-2026-0001`, `Demo Student`, `UNIVERSITY_STUDENT`, `ACTIVE` (`80 30 00 00` | `9000`).
  3. Cliquer successivement sur les 4 zones :
     - **Library** → vert `ALLOWED` (`80 40 01 00` | `9000`).
     - **Classroom** → vert `ALLOWED` (`80 40 02 00` | `9000`).
     - **Server Room** → rouge `DENIED` (`80 40 03 00` | `9000`).
     - **Administration Room** → rouge `DENIED` (`80 40 04 00` | `9000`).
- **À dire à l'oral :**
  > « Avec le PIN `1234`, la session s'ouvre. L'applet renvoie alors le profil étudiant et applique la politique de moindre privilège : bibliothèque et salle de cours autorisées, salle serveurs et administration refusées. »

---

### Séquence 7 — Changement de PIN et déconnexion (`04:50 – 05:45`)
- **Écran :** Navigateur (port `8080`).
- **Actions :**
  1. Dans **Change PIN** : Current PIN `1234`, New PIN `5678` → cliquer **Change PIN**.
     - Résultat : `SW 9000`, log `80 24 00 00 08 ** ** ** ** ** ** ** **`, badge repasse à `UNAUTHENTICATED`.
  2. Tester l'ancien PIN `1234` → rejeté `63C2` (`PIN Tries: 2 / 3`).
  3. Tester le nouveau PIN `5678` → accepté `9000` (`PIN Tries: 3 / 3`, `AUTHENTICATED`).
  4. Cliquer **Logout (0x60)** → `SW 9000`, retour à `UNAUTHENTICATED`, puis cliquer **Get Student Info** → `SW 6982`.
- **À dire à l'oral :**
  > « Le changement de PIN met à jour `OwnerPIN` et ferme la session. L'ancien PIN échoue désormais (`63C2`), le nouveau fonctionne (`9000`), et la déconnexion révoque immédiatement l'accès. »

---

### Séquence 8 — Blocage de la carte après 3 erreurs et conclusion (`05:45 – 06:40`)
- **Écran :** Navigateur (port `8080`) → bref retour au terminal (`Ctrl + C`).
- **Actions :**
  1. Saisir `0000` → **Verify PIN** → `SW 63C2` (`2 / 3`).
  2. Saisir `1111` → **Verify PIN** → `SW 63C1` (`1 / 3`).
  3. Saisir `2222` → **Verify PIN** → carte devient rouge **`BLOCKED`**, `0 / 3`, `SW 6983`.
  4. Saisir le bon PIN `5678` → **Verify PIN** → toujours refusé avec **`SW 6983`**.
  5. Cliquer **Insert New Card** pour montrer la réinitialisation sur une nouvelle carte virtuelle (`ACTIVE`, `3 / 3`).
  6. Revenir au terminal et appuyer sur `Ctrl + C`.
- **À dire à l'oral :**
  > « Après trois erreurs consécutives, la carte est immédiatement bloquée (`6983`) et refuse même le bon PIN. En résumé, l'ensemble du projet — applet Java Card, 44 tests automatisés, CLI et tableau de bord web — fonctionne de bout en bout sur jCardSim. Merci pour votre attention. »
