# Guide de Démonstration — TP7 Secure University Student Smart Card

Ce guide décrit pas à pas comment lancer, tester et présenter l'application dans **GitHub Codespaces** (100 % navigateur, sans carte physique ni frais).

---

## 1. Préparation dans GitHub Codespaces

Ouvrez le terminal intégré de votre Codespace, puis exécutez :

```bash
git pull origin main
bash run-tests.sh
```

**Résultat attendu :**
- Détection d'OpenJDK 17 et Maven.
- Exécution des 3 classes de tests (`StudentCardAppletTest`, `SmartCardSimulatorTest`, `WebDemoServerTest`).
- `Tests run: 44, Failures: 0, Errors: 0, Skipped: 0` et `BUILD SUCCESS`.

> *[Capture d'écran 1 — Résultat de `bash run-tests.sh` dans le terminal Codespaces affichant 44 tests réussis et `BUILD SUCCESS`]*

---

## 2. Démonstration en ligne de commande (`DemoRunner`)

```bash
mvn -q compile exec:java -Dexec.mainClass="com.usthb.smartcard.DemoRunner"
```

**Ce qui est démontré (21 étapes automatiques) :**
1. État initial (`STATUS=ACTIVE;AUTH=0;TRIES=3`, `SW 9000`).
2. Rejet de `GET_STUDENT_ID` avant authentification (`SW 6982`).
3. Mauvais PIN (`63C2`) puis bon PIN `1234` (`9000`) avec octets masqués `**`.
4. Lecture du profil étudiant et test des 4 zones (`LIBRARY`/`CLASSROOM` → `ALLOWED`, `SERVER_ROOM`/`ADMINISTRATION_ROOM` → `DENIED`).
5. Changement de PIN (`1234` → `5678`), échec de l'ancien PIN, succès du nouveau.
6. Déconnexion (`LOGOUT`) et rejet `6982`, instruction non supportée (`6D00`).
7. Insertion d'une carte vierge puis 3 essais erronés menant au blocage (`63C2` → `63C1` → `6983`).

> *[Capture d'écran 2 — Sortie console de `DemoRunner` montrant les APDU masqués (`**`) et les mots d'état ISO 7816-4]*

---

## 3. Lancement du tableau de bord Web interactif (`WebDemoServer`)

```bash
mvn -q compile exec:java -Dexec.mainClass="com.usthb.smartcard.WebDemoServer"
```

### Ouverture du port 8080 dans Codespaces
1. Lorsque la notification **« Your application running on port 8080 is available »** apparaît en bas à droite, cliquez sur **Open in Browser**.
2. Sinon, ouvrez l'onglet **Ports** (en bas du terminal), repérez le port **8080** (*Smart Card Web Demo*) et cliquez sur l'icône **globe (Open in Browser)**.

---

## 4. Scénario de démonstration recommandé (Browser UI)

Suivez cette séquence devant l'examinateur pour illustrer chaque exigence de sécurité :

| Étape | Action dans l'interface | Résultat attendu | Mot d'état (`SW`) |
|---|---|---|---|
| **1. État initial** | Observer la carte virtuelle au chargement | Badge `ACTIVE`, `UNAUTHENTICATED`, `PIN Tries: 3 / 3` | `9000` |
| **2. Accès avant auth** | Cliquer sur **Get Student Info** puis sur **Library** | Profil masqué, bannière d'erreur rouge (authentification requise) | `6982` |
| **3. PIN malformé** | Saisir `12ab` dans *4-Digit PIN* → **Verify PIN** | Rejet de format ; **le compteur reste à `3 / 3`** | `6A80` |
| **4. Authentification** | Saisir `1234` → **Verify PIN** | Badge passe à `AUTHENTICATED` ; log APDU affiche `80 20 00 00 04 ** ** ** **` | `9000` |
| **5. Identification** | Cliquer sur **Get Student Info** | Affiche `USTHB-2026-0001`, `Demo Student`, `UNIVERSITY_STUDENT`, `ACTIVE` | `9000` |
| **6. Contrôle d'accès** | Cliquer sur **Library** et **Classroom** | Bandeau vert : `ALLOWED` | `9000` |
| **7. Zones restreintes** | Cliquer sur **Server Room** et **Administration Room** | Bandeau rouge/orange : `DENIED` (décision prise par l'applet) | `9000` |
| **8. Changement de PIN** | Dans *Change PIN* : Current `1234`, New `5678` → **Change PIN** | Succès, session effacée (`UNAUTHENTICATED`), log `80 24 00 00 08 ** ** ...` | `9000` |
| **9. Vérif. nouveau PIN** | Tester `1234` (rejet `63C2`, `2 / 3`), puis tester `5678` | Authentification réussie, compteur réinitialisé à `3 / 3` | `63C2` puis `9000` |
| **10. Déconnexion** | Cliquer sur **Logout (0x60)** puis **Get Student Info** | Session révoquée (`UNAUTHENTICATED`), lecture refusée | `9000` puis `6982` |
| **11. Warm Reset** | Saisir un faux PIN (`0000` → `2 / 3`), puis cliquer **Warm Reset (Deselect)** | Session reste `UNAUTHENTICATED` et le compteur **reste à `2 / 3`** | `9000` |
| **12. Blocage carte** | Saisir encore 2 faux PIN (`1111`, puis `2222`), puis tester le bon PIN `5678` | Carte passe en rouge (`BLOCKED`, `0 / 3`) ; même le bon PIN est refusé | `63C1` → `6983` → `6983` |
| **13. Nouvelle carte** | Cliquer sur **Insert New Card** | Carte virtuelle réinitialisée (`ACTIVE`, `3 / 3`, PIN par défaut `1234`) | `9000` |

### Emplacements prévus pour les captures d'écran du rapport
- *[Capture d'écran 3 — Tableau de bord Web après authentification réussie (`1234`) et affichage du profil étudiant]*
- *[Capture d'écran 4 — Décisions de contrôle d'accès (`LIBRARY: ALLOWED` et `SERVER_ROOM: DENIED`) avec journal APDU]*
- *[Capture d'écran 5 — Carte bloquée (`BLOCKED`, `0 / 3`, `SW 6983`) après 3 tentatives PIN erronées]*

---

## 5. Arrêt du serveur et création de l'archive de remise

Appuyez sur `Ctrl + C` dans le terminal pour arrêter `WebDemoServer`.

Pour générer une archive `.zip` propre (excluant `target/`, `.git/` et tout fichier temporaire) :

```bash
bash scripts/package-submission.sh
```

L'archive `TP7_Secure_Student_Smart_Card_Submission.zip` est créée à la racine du dépôt (ignorée par `.gitignore`) et son contenu est vérifié automatiquement dans le terminal.
