# Stage 3 Specification & Implementation — Student Identification, Access Control & PIN Change

> **Status:** Implemented in `StudentCardApplet.java` and `StudentCardAppletTest.java` (24 total JUnit 5 tests). Awaiting Java 17 + Maven execution (`./run-tests.sh`) in Codespaces before tagging `tp7-stage-3`.

---

## 1. Security Gate (`requireAuthenticated()`)

Every protected command (`GET_STUDENT_ID`, `CHECK_ACCESS`, `CHANGE_PIN`) executes this check inside `StudentCardApplet` before reading protected data or modifying state:

1. If `pin.getTriesRemaining() == 0` → throw `0x6983` (`SW_AUTH_METHOD_BLOCKED`).
2. If `!pin.isValidated()` → throw `0x6982` (`SW_SECURITY_STATUS_NOT_SATISFIED`).

---

## 2. Implemented APDU Commands (`CLA = 0x80`)

### A. `GET_STUDENT_ID` (`INS = 0x30`)
- **Requires authentication:** Yes (`0x6982` if unauthenticated, `0x6983` if blocked).
- **Request:** `80 30 00 00`
- **Response (`0x9000`):**
  ```text
  ID=USTHB-2026-0001;NAME=Demo Student;TYPE=UNIVERSITY_STUDENT;STATUS=ACTIVE
  ```

### B. `CHECK_ACCESS` (`INS = 0x40`)
- **Requires authentication:** Yes (`0x6982` if unauthenticated, `0x6983` if blocked).
- **On-card policy (`P1` area code):**

| Area | `P1` | Decision | Response Data | SW |
|---|---|---|---|---|
| `LIBRARY` | `0x01` | ALLOWED | `ALLOWED` | `0x9000` |
| `CLASSROOM` | `0x02` | ALLOWED | `ALLOWED` | `0x9000` |
| `SERVER_ROOM` | `0x03` | DENIED | `DENIED` | `0x9000` |
| `ADMINISTRATION_ROOM` | `0x04` | DENIED | `DENIED` | `0x9000` |
| Unknown area code | any other | ERROR | *(none)* | `0x6A80` |

### C. `CHANGE_PIN` (`INS = 0x24`)
- **Requires authentication:** Yes (`0x6982` if unauthenticated, `0x6983` if blocked).
- **Request:** `80 24 00 00 08 <oldPIN: 4 ASCII digits> <newPIN: 4 ASCII digits>`
- **Validation & security:**
  1. Rejects `Lc != 8`, `bytesRead != 8`, or non-digit bytes with `0x6A80` **without consuming PIN tries**.
  2. Re-verifies `<oldPIN>` via `OwnerPIN.check()` (`0x63Cx` / `0x6983` on mismatch).
  3. Updates PIN via `OwnerPIN.update()`, zeroes the APDU buffer slice containing PIN bytes, and clears the validated session flag so the holder must authenticate with the new PIN.

---

## 3. Implemented JUnit 5 Tests (24 Total)

- **Stage 1 baseline (3 tests):** initial `GET_STATUS`, unsupported INS (`0x6D00`), unsupported CLA (`0x6E00`).
- **Stage 2 authentication (9 tests):** correct PIN, 1st/2nd/3rd wrong PINs, card blocking (`0x6983`), correct PIN after block, remaining attempt counter, malformed PIN format/length (`0x6A80`), auth state & logout, deselection cleanup without resetting retry counter.
- **Stage 3 identification, access control & PIN change (12 tests):**
  1. `testGetStudentIdWithoutAuthentication` (`0x6982`, empty data)
  2. `testGetStudentIdAfterAuthentication` (`0x9000`, full student profile)
  3. `testCheckAccessLibraryAllowed` (`0x9000`, `ALLOWED`)
  4. `testCheckAccessClassroomAllowed` (`0x9000`, `ALLOWED`)
  5. `testCheckAccessServerRoomDenied` (`0x9000`, `DENIED`)
  6. `testCheckAccessAdministrationRoomDenied` (`0x9000`, `DENIED`)
  7. `testCheckAccessWithoutAuthAndUnknownArea` (`0x6982` and `0x6A80`)
  8. `testChangePinSuccess` (old PIN rejected `0x63C2`, new PIN accepted `0x9000`)
  9. `testChangePinValidationAndWrongOldPin` (`0x6982`, `0x6A80` without burning tries, wrong old PIN `0x63C2`)
  10. `testLogoutBlocksProtectedCommands` (`0x6982` on all protected commands until re-auth)
  11. `testBlockedCardRejectsProtectedCommands` (`0x6983` on all protected commands)
  12. `testDeselectBlocksProtectedCommands` (`0x6982` on all protected commands after reset/deselect)
