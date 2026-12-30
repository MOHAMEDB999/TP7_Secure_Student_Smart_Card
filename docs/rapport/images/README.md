# Checklist de Capture des 15 Captures d'Écran (`docs/rapport/images/`)

Ce dossier accueille les **15 captures d'écran réelles** référencées dans `docs/rapport/RAPPORT_TP7.md`.
Aucune capture factice ou maquette ne doit être utilisée : chaque image doit provenir de votre exécution réelle dans **GitHub Codespaces** (terminal + tableau de bord sur le port `8080`).

## Liste exacte des fichiers à enregistrer ici

| # | Nom de fichier exact | Source | Action à effectuer dans Codespaces | Élément visible obligatoire sur la capture |
|---|---|---|---|---|
| 1 | `01_repository_structure.png` | Explorateur Codespaces ou page GitHub | Ouvrir l'arborescence complète (`src/`, `docs/`, `scripts/`, `pom.xml`, `run-tests.sh`) | Structure claire des dossiers Java, web, tests et docs |
| 2 | `02_browser_dashboard_overview.png` | Navigateur (port `8080`) | Lancer `WebDemoServer` et ouvrir le port `8080` | Vue globale : carte USTHB, PIN, Student Info, 4 zones, journal APDU |
| 3 | `03_initial_card_status.png` | Navigateur (port `8080`) | Observer/cliquer **Refresh Status (0x50)** au démarrage | Badges `ACTIVE`, `UNAUTHENTICATED`, `PIN Tries: 3 / 3`, log `80 50 00 00` / `9000` |
| 4 | `04_pin_authentication_success.png` | Navigateur (port `8080`) | Saisir `1234` → **Verify PIN** | Badge `AUTHENTICATED`, bannière verte, log `80 20 00 00 04 ** ** ** **` / `9000` |
| 5 | `05_student_identification_info.png` | Navigateur (port `8080`) | Cliquer **Get Student Info** | `USTHB-2026-0001`, `Demo Student`, `UNIVERSITY_STUDENT`, `ACTIVE`, log `80 30 00 00` / `9000` |
| 6 | `06_access_library_allowed.png` | Navigateur (port `8080`) | Cliquer **Library** (`P1 = 0x01`) | Bandeau vert `LIBRARY: ALLOWED (SW 9000)`, log `80 40 01 00` |
| 7 | `07_access_classroom_allowed.png` | Navigateur (port `8080`) | Cliquer **Classroom** (`P1 = 0x02`) | Bandeau vert `CLASSROOM: ALLOWED (SW 9000)`, log `80 40 02 00` |
| 8 | `08_access_server_room_denied.png` | Navigateur (port `8080`) | Cliquer **Server Room** (`P1 = 0x03`) | Bandeau rouge `SERVER_ROOM: DENIED (SW 9000)`, log `80 40 03 00` |
| 9 | `09_access_administration_room_denied.png` | Navigateur (port `8080`) | Cliquer **Administration Room** (`P1 = 0x04`) | Bandeau rouge `ADMINISTRATION_ROOM: DENIED (SW 9000)`, log `80 40 04 00` |
| 10 | `10_pin_change_success.png` | Navigateur (port `8080`) | Dans *Change PIN* : Old `1234`, New `5678` → **Change PIN** | Bannière verte `PIN changed successfully (SW 9000)`, `UNAUTHENTICATED`, log `80 24 00 00 08 ** ** ...` |
| 11 | `11_logout_session_cleared.png` | Navigateur (port `8080`) | Se ré-authentifier (`5678`), puis cliquer **Logout (0x60)** et **Get Student Info** | Badge `UNAUTHENTICATED`, champs réinitialisés à `—`, log `80 60 00 00` (`9000`) et `80 30 00 00` (`6982`) |
| 12 | `12_wrong_pin_attempts_tries_decreasing.png` | Navigateur (port `8080`) | Saisir `0000` puis `1111` → **Verify PIN** | `PIN Tries: 1 / 3`, logs `63C2` puis `63C1` avec PIN masqué `**` |
| 13 | `13_card_blocked_three_attempts.png` | Navigateur (port `8080`) | Saisir un 3e faux PIN (`2222`), puis tenter le bon PIN (`5678`) | Carte rouge `BLOCKED`, `0 / 3`, logs `6983` sur le 3e essai et sur le bon PIN |
| 14 | `14_maven_junit_44_tests_passed.png` | Terminal Codespaces | Exécuter `bash run-tests.sh` | `Tests run: 44, Failures: 0, Errors: 0, Skipped: 0` et `BUILD SUCCESS` |
| 15 | `15_cli_demo_runner_output.png` | Terminal Codespaces | Exécuter `mvn -q compile exec:java -Dexec.mainClass="com.usthb.smartcard.DemoRunner"` | Sortie console des étapes APDU avec `**`, `ALLOWED`/`DENIED`, `6983` |

## Export PDF du rapport une fois les 15 captures ajoutées

Une fois les 15 fichiers PNG placés dans `docs/rapport/images/` et les champs de page de garde complétés dans `docs/rapport/RAPPORT_TP7.md` :

### Option A — Dans VS Code / Codespaces (le plus simple)
1. Installez l'extension gratuite **Markdown PDF** (`yzane.markdown-pdf`) dans VS Code.
2. Ouvrez `docs/rapport/RAPPORT_TP7.md` → `Ctrl+Shift+P` → **Markdown PDF: Export (pdf)**.
3. Le fichier `docs/rapport/RAPPORT_TP7.pdf` est généré directement dans `docs/rapport/` avec toutes les captures intégrées.

### Option B — En ligne de commande (Linux / Codespaces avec Pandoc)
```bash
cd docs/rapport
pandoc RAPPORT_TP7.md -o RAPPORT_TP7.pdf --pdf-engine=xelatex -V geometry:margin=2cm -V lang=fr
```
