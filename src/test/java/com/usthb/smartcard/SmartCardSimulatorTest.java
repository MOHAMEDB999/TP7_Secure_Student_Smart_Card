package com.usthb.smartcard;

import com.usthb.smartcard.SmartCardSimulator.ApduResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Stage 4 automated tests for SmartCardSimulator (real jCardSim APDU transmission).
 */
class SmartCardSimulatorTest {

    private SmartCardSimulator sim;

    @BeforeEach
    void setUp() {
        sim = new SmartCardSimulator();
    }

    @Test
    @DisplayName("Simulator [1]: Initializes card, selects applet, and reads initial GET_STATUS")
    void testInitializationAndStatus() {
        ApduResult status = sim.getStatus();
        assertTrue(status.success());
        assertEquals(0x9000, status.sw());
        assertEquals("9000", status.swHex());
        assertEquals("80 50 00 00", status.commandHex());
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=3", status.responseData());
    }

    @Test
    @DisplayName("Simulator [2]: Protected commands are rejected before authentication (0x6982)")
    void testProtectedCommandsBeforeAuth() {
        ApduResult student = sim.getStudentId();
        assertFalse(student.success());
        assertEquals(0x6982, student.sw());
        assertEquals("", student.responseData());

        ApduResult access = sim.checkAccessByName("LIBRARY");
        assertFalse(access.success());
        assertEquals(0x6982, access.sw());

        ApduResult change = sim.changePin("1234", "5678");
        assertFalse(change.success());
        assertEquals(0x6982, change.sw());
    }

    @Test
    @DisplayName("Simulator [3]: Correct PIN authenticates and masks PIN bytes in APDU command log")
    void testAuthenticationAndPinMasking() {
        ApduResult auth = sim.verifyPin("1234");
        assertTrue(auth.success());
        assertEquals(0x9000, auth.sw());
        assertEquals("80 20 00 00 04 ** ** ** **", auth.commandHex());
        assertFalse(auth.commandHex().contains("31 32 33 34"));
        assertFalse(auth.commandHex().contains("1234"));
        assertEquals("STATUS=ACTIVE;AUTH=1;TRIES=3", sim.getStatus().responseData());
    }

    @Test
    @DisplayName("Simulator [4]: Student identification succeeds after authentication")
    void testStudentIdentificationAfterAuth() {
        assertEquals(0x9000, sim.verifyPin("1234").sw());

        ApduResult student = sim.getStudentId();
        assertTrue(student.success());
        assertEquals(0x9000, student.sw());
        assertEquals("ID=USTHB-2026-0001;NAME=Demo Student;TYPE=UNIVERSITY_STUDENT;STATUS=ACTIVE",
                student.responseData());
    }

    @Test
    @DisplayName("Simulator [5]: Access control enforces all four areas plus unknown area rejection")
    void testAllFourAccessAreas() {
        assertEquals(0x9000, sim.verifyPin("1234").sw());

        ApduResult library = sim.checkAccessByName("LIBRARY");
        assertEquals(0x9000, library.sw());
        assertEquals("ALLOWED", library.responseData());

        ApduResult classroom = sim.checkAccessByName("CLASSROOM");
        assertEquals(0x9000, classroom.sw());
        assertEquals("ALLOWED", classroom.responseData());

        ApduResult serverRoom = sim.checkAccessByName("SERVER_ROOM");
        assertEquals(0x9000, serverRoom.sw());
        assertEquals("DENIED", serverRoom.responseData());

        ApduResult adminRoom = sim.checkAccessByName("ADMINISTRATION_ROOM");
        assertEquals(0x9000, adminRoom.sw());
        assertEquals("DENIED", adminRoom.responseData());

        ApduResult unknown = sim.checkAccessByName("ROOFTOP");
        assertFalse(unknown.success());
        assertEquals(0x6A80, unknown.sw());
    }

    @Test
    @DisplayName("Simulator [6]: PIN change updates PIN, masks command log, rejects old PIN, accepts new PIN")
    void testPinChangeThroughSimulator() {
        assertEquals(0x9000, sim.verifyPin("1234").sw());

        ApduResult changed = sim.changePin("1234", "5678");
        assertTrue(changed.success());
        assertEquals(0x9000, changed.sw());
        assertEquals("80 24 00 00 08 ** ** ** ** ** ** ** **", changed.commandHex());

        assertEquals(0x63C2, sim.verifyPin("1234").sw());
        assertEquals(0x9000, sim.verifyPin("5678").sw());
        assertEquals(0x9000, sim.getStudentId().sw());
    }

    @Test
    @DisplayName("Simulator [7]: Logout revokes session until re-authentication")
    void testLogoutRevokesSession() {
        assertEquals(0x9000, sim.verifyPin("1234").sw());
        assertEquals(0x9000, sim.getStudentId().sw());

        ApduResult logout = sim.logout();
        assertTrue(logout.success());
        assertEquals(0x9000, logout.sw());
        assertEquals(0x6982, sim.getStudentId().sw());
        assertEquals(0x6982, sim.checkAccessByName("LIBRARY").sw());
    }

    @Test
    @DisplayName("Simulator [8]: Warm reset clears session without resetting decremented retry counter")
    void testWarmResetPreservesTries() {
        assertEquals(0x9000, sim.verifyPin("1234").sw());
        sim.warmReset();
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=3", sim.getStatus().responseData());
        assertEquals(0x6982, sim.getStudentId().sw());

        assertEquals(0x63C2, sim.verifyPin("0000").sw());
        sim.warmReset();
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=2", sim.getStatus().responseData());
    }

    @Test
    @DisplayName("Simulator [9]: Three failed PIN attempts block the card and reject subsequent valid PIN")
    void testThreeFailedAttemptsBlockCard() {
        assertEquals(0x63C2, sim.verifyPin("0000").sw());
        assertEquals(0x63C1, sim.verifyPin("1111").sw());
        assertEquals(0x6983, sim.verifyPin("2222").sw());
        assertEquals(0x6983, sim.verifyPin("1234").sw());
        assertEquals("STATUS=BLOCKED;AUTH=0;TRIES=0", sim.getStatus().responseData());
    }

    @Test
    @DisplayName("Simulator [10]: Inserting new card resets blocked card and unsupported INS returns 0x6D00")
    void testInsertNewCardAndUnsupportedIns() {
        sim.verifyPin("0000");
        sim.verifyPin("1111");
        sim.verifyPin("2222");
        assertEquals("STATUS=BLOCKED;AUTH=0;TRIES=0", sim.getStatus().responseData());

        sim.insertNewCard();
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=3", sim.getStatus().responseData());
        assertEquals(0x6D00, sim.sendUnsupportedInstruction(0x99).sw());
    }
}
