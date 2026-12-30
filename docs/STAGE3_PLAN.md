# Stage 3 Design Plan — Student Identification, Access Control & PIN Change

> **Status:** Design prepared. No Stage 1 or Stage 2 Java code has been modified yet.

This document specifies the exact APDU commands, security rules, and JUnit 5 test cases to implement inside `StudentCardApplet.java` and `StudentCardAppletTest.java` for **Stage 3**.

---

## 1. Security Gate

Every protected command (`GET_STUDENT_ID`, `CHECK_ACCESS`, `CHANGE_PIN`) must execute this check **before** accessing protected data or updating card state:

1. If `pin.getTriesRemaining() == 0` → throw `0x6983` (`SW_AUTH_METHOD_BLOCKED`).
2. If `!pin.isValidated()` → throw `0x6982` (`SW_SECURITY_STATUS_NOT_SATISFIED`).

---

## 2. New APDU Commands (`CLA = 0x80`)

### A. `GET_STUDENT_ID` (`INS = 0x30`)
- **Requires authentication:** Yes (`0x6982` if unauthenticated, `0x6983` if blocked).
- **Request:** `80 30 00 00` (no command data).
- **Response (`0x9000`):** ASCII key-value string (demo data only):
  ```text
  ID=USTHB-2026-0001;NAME=Demo Student;TYPE=UNIVERSITY_STUDENT;STATUS=ACTIVE
  ```
- **Security note:** No student data is returned before `VERIFY_PIN` succeeds, or after `LOGOUT` / applet deselection.

### B. `CHECK_ACCESS` (`INS = 0x40`)
- **Requires authentication:** Yes (`0x6982` if unauthenticated, `0x6983` if blocked).
- **Decision location:** Executed inside `StudentCardApplet` (never in the browser or host alone).
- **Area code (`P1` byte):**

| Area | `P1` | Decision | Response Data (ASCII) | SW |
|---|---|---|---|---|
| `LIBRARY` | `0x01` | ALLOWED | `ALLOWED` | `0x9000` |
| `CLASSROOM` | `0x02` | ALLOWED | `ALLOWED` | `0x9000` |
| `SERVER_ROOM` | `0x03` | DENIED | `DENIED` | `0x9000` |
| `ADMINISTRATION_ROOM` | `0x04` | DENIED | `DENIED` | `0x9000` |
| Unknown area code | any other | ERROR | *(none)* | `0x6A80` |

### C. `CHANGE_PIN` (`INS = 0x24`)
- **Requires authentication:** Yes (`0x6982` if unauthenticated, `0x6983` if blocked).
- **Request:** `80 24 00 00 08 <oldPIN: 4 ASCII digits> <newPIN: 4 ASCII digits>`
  - Example (`1234` → `5678`): `80 24 00 00 08 31 32 33 34 35 36 37 38`
- **Validation & behavior:**
  1. Verify `Lc == 8` and `bytesRead == 8`, otherwise throw `0x6A80` (do not consume tries).
  2. Validate that all 8 bytes are ASCII digits (`'0'`–`'9'`), otherwise throw `0x6A80`.
  3. Verify `<oldPIN>` via `pin.check(buffer, OFFSET_CDATA, (byte) 4)`:
     - On mismatch: decrement retry counter; throw `0x63Cx` (or `0x6983` if tries reach 0).
  4. On match: call `pin.update(buffer, (short) (OFFSET_CDATA + 4), (byte) 4)` to update the stored PIN atomically.
- **Security note:** Never return either PIN in the response or print it in logs.

---

## 3. Planned JUnit 5 Tests (Stage 3 Additions)

To be added to `StudentCardAppletTest.java` (preserving all 12 Stage 1–2 tests):

1. `TEST 5`: `GET_STUDENT_ID` without authentication → `0x6982` (empty data).
2. `TEST 6`: `GET_STUDENT_ID` after authentication → `0x9000` with `USTHB-2026-0001`, `Demo Student`, `UNIVERSITY_STUDENT`, `ACTIVE`.
3. `TEST 7`: `CHECK_ACCESS` for `LIBRARY` (`P1=0x01`) after auth → `0x9000`, `ALLOWED`.
4. `TEST 8`: `CHECK_ACCESS` for `CLASSROOM` (`P1=0x02`) after auth → `0x9000`, `ALLOWED`.
5. `TEST 9`: `CHECK_ACCESS` for `SERVER_ROOM` (`P1=0x03`) after auth → `0x9000`, `DENIED`.
6. `TEST 9b`: `CHECK_ACCESS` for `ADMINISTRATION_ROOM` (`P1=0x04`) after auth → `0x9000`, `DENIED`.
7. `TEST 9c`: `CHECK_ACCESS` without authentication → `0x6982`; unknown area code → `0x6A80`.
8. `TEST 10`: `CHANGE_PIN` (`1234` → `5678`) → `0x9000`; after logout, `1234` → `0x63C2` and `5678` → `0x9000`.
9. `TEST 10b`: `CHANGE_PIN` with malformed length/non-digits → `0x6A80`; wrong old PIN → `0x63C2`.
10. `TEST 11`: `LOGOUT` resets session so `GET_STUDENT_ID`, `CHECK_ACCESS`, and `CHANGE_PIN` return `0x6982` until re-authenticated.
