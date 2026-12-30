# TP7 — Secure University Student Smart Card

**Identification and Access Control System (Java Card + jCardSim)**

University assignment: *TP7 — Projets de programmation des cartes à puce (Smart Cards)*.

This project implements a genuine Java Card applet (`StudentCardApplet`) running inside **jCardSim** (Java Card 3.0.5 Classic API simulator), tested with **JUnit 5** and **Apache Maven** on **Java 17**. It requires **no physical smart card, no card reader, no paid services, and no desktop IDE**.

> **Important limitation:** jCardSim is a software simulator for the Java Card Runtime Environment (JCRE), not a physical smart card or a certified secure element. No CAP file has been deployed to hardware.

---

## Project Status

| Stage | Scope | Tag | Status |
|---|---|---|---|
| **Stage 1** | Maven, jCardSim, devcontainer, `StudentCardApplet` lifecycle & basic APDU | [`tp7-stage-1`](https://github.com/MOHAMEDB999/TP7_Secure_Student_Smart_Card/releases/tag/tp7-stage-1) | Verified (3/3 tests passed in GitHub Actions) |
| **Stage 2** | `OwnerPIN` auth (`1234`), 3-try counter, blocking (`0x6983`), logout, deselection | [`tp7-stage-2`](https://github.com/MOHAMEDB999/TP7_Secure_Student_Smart_Card/releases/tag/tp7-stage-2) | Verified on OpenJDK 17.0.21.1 (12/12 tests passed, `BUILD SUCCESS`) |
| **Stage 3** | Student ID retrieval, access control, PIN change | — | Planned (see [`docs/STAGE3_PLAN.md`](docs/STAGE3_PLAN.md)) |
| **Stage 4** | `SmartCardSimulator`, `DemoRunner`, `WebDemoServer`, browser UI | — | Pending |
| **Stage 5** | Full test suite, final French report, architecture diagram, ZIP archive | — | Pending |

---

## Repository Structure

```text
TP7_Secure_Student_Smart_Card/
├── .devcontainer/
│   └── devcontainer.json          # GitHub Codespaces (Java 17 + Maven + port 8080)
├── .github/workflows/
│   └── ci.yml                     # Optional GitHub Actions CI (not required for dev)
├── docs/
│   └── STAGE3_PLAN.md             # Stage 3 APDU & test design blueprint
├── src/
│   ├── main/java/com/usthb/smartcard/
│   │   └── StudentCardApplet.java # Real Java Card applet (OwnerPIN + APDU handler)
│   └── test/java/com/usthb/smartcard/
│       └── StudentCardAppletTest.java # JUnit 5 + jCardSim automated tests
├── pom.xml                        # Java 17, com.klinec:jcardsim:3.0.5.11, JUnit 5.10.2
├── run-tests.sh                   # Free local / Codespaces test runner script
└── README.md
```

---

## Running Tests in GitHub Codespaces (Recommended — Free)

GitHub Actions hosted runners may occasionally stay queued on private repositories due to account/budget gating. Development and testing do **not** depend on GitHub Actions; run tests directly inside **GitHub Codespaces** (or any environment with JDK 17 + Maven):

1. Open your Codespace: `https://upgraded-lamp-rjgrj6vpv6rfwqgw.github.dev/` (or launch a new one from **Code → Codespaces → Create codespace on main**).
2. In the terminal, pull the latest commits:
   ```bash
   git pull origin main
   ```
3. Run the test script:
   ```bash
   chmod +x run-tests.sh
   ./run-tests.sh
   ```
   Or run Maven directly:
   ```bash
   java -version
   mvn -version
   mvn -B clean test
   ```

### Expected Output (Stage 2)

```text
[INFO] Running com.usthb.smartcard.StudentCardAppletTest
[INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0
[INFO]
[INFO] Results:
[INFO]
[INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0
[INFO]
[INFO] BUILD SUCCESS
```

`run-tests.sh` exits with code `0` when all tests pass and returns a **non-zero exit code** if `java`/`mvn` is missing, compilation fails, or any JUnit test fails.

> **Optional GitHub Actions CI:** `.github/workflows/ci.yml` is kept in the repository (`ubuntu-24.04`, JDK 17, `mvn -B test`) for whenever hosted runners are available, but it is not required to build, test, or demonstrate TP7.

---

## Implemented APDU Commands (Stages 1 & 2)

Proprietary class byte: `CLA = 0x80`  
Applet AID: `F0 00 00 00 01 01`  
Default demo PIN: `1234` (ASCII bytes `31 32 33 34`, max 3 attempts)

| Command | INS | APDU (Hex) | Expected SW | Response Data |
|---|---|---|---|---|
| Select Applet | `0xA4` | `00 A4 04 00 06 F0 00 00 00 01 01` | `0x9000` | *(none)* |
| `GET_STATUS` | `0x50` | `80 50 00 00` | `0x9000` | `STATUS=ACTIVE\|BLOCKED;AUTH=0\|1;TRIES=<0..3>` |
| `VERIFY_PIN` (correct) | `0x20` | `80 20 00 00 04 31 32 33 34` | `0x9000` | *(none — PIN never returned)* |
| `VERIFY_PIN` (1st wrong) | `0x20` | `80 20 00 00 04 30 30 30 30` | `0x63C2` | *(none — 2 tries remaining)* |
| `VERIFY_PIN` (2nd wrong) | `0x20` | `80 20 00 00 04 31 31 31 31` | `0x63C1` | *(none — 1 try remaining)* |
| `VERIFY_PIN` (3rd wrong / blocked) | `0x20` | `80 20 00 00 04 39 99 99 99` | `0x6983` | *(none — card blocked)* |
| `VERIFY_PIN` (malformed) | `0x20` | `80 20 00 00 03 31 32 33` | `0x6A80` | *(none — tries unchanged)* |
| `LOGOUT` | `0x60` | `80 60 00 00` | `0x9000` | *(none — clears auth session)* |
| Unsupported INS | `0x99` | `80 99 00 00` | `0x6D00` | *(none)* |
| Unsupported CLA | `0x50` | `00 50 00 00` | `0x6E00` | *(none)* |
