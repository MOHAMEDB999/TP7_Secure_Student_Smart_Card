package com.usthb.smartcard;

import com.usthb.smartcard.SmartCardSimulator.ApduResult;

/**
 * DemoRunner — Command-line demonstration of the TP7 Secure University Student Smart Card.
 *
 * Run in Codespaces with:
 *   mvn -q compile exec:java -Dexec.mainClass="com.usthb.smartcard.DemoRunner"
 */
public class DemoRunner {

    public static void main(String[] args) {
        System.out.println("==================================================================");
        System.out.println(" TP7 — Secure University Student Smart Card (jCardSim CLI Demo)");
        System.out.println(" Applet AID: " + StudentCardApplet.AID_HEX + " | CLA: 0x80");
        System.out.println("==================================================================\n");

        SmartCardSimulator sim = new SmartCardSimulator();

        // 1. Initial card status
        printStep("1. Card initialized & selected -> GET_STATUS", sim.getStatus());

        // 2. Try reading student ID before authentication
        printStep("2. GET_STUDENT_ID before authentication (expected 6982)", sim.getStudentId());

        // 3. Wrong PIN then correct PIN
        printStep("3. VERIFY_PIN with wrong PIN (expected 63C2)", sim.verifyPin("0000"));
        printStep("4. VERIFY_PIN with default demo PIN (expected 9000)", sim.verifyPin("1234"));
        printStep("5. GET_STATUS after authentication", sim.getStatus());

        // 4. Student identification
        printStep("6. GET_STUDENT_ID after authentication", sim.getStudentId());

        // 5. Access control checks (all 4 university areas)
        printStep("7. CHECK_ACCESS -> LIBRARY (P1=0x01)", sim.checkAccess(StudentCardApplet.AREA_LIBRARY));
        printStep("8. CHECK_ACCESS -> CLASSROOM (P1=0x02)", sim.checkAccess(StudentCardApplet.AREA_CLASSROOM));
        printStep("9. CHECK_ACCESS -> SERVER_ROOM (P1=0x03)", sim.checkAccess(StudentCardApplet.AREA_SERVER_ROOM));
        printStep("10. CHECK_ACCESS -> ADMINISTRATION_ROOM (P1=0x04)", sim.checkAccess(StudentCardApplet.AREA_ADMINISTRATION_ROOM));

        // 6. PIN change
        printStep("11. CHANGE_PIN (old -> new demo PIN)", sim.changePin("1234", "5678"));
        printStep("12. VERIFY_PIN with old PIN (expected 63C2)", sim.verifyPin("1234"));
        printStep("13. VERIFY_PIN with new PIN (expected 9000)", sim.verifyPin("5678"));

        // 7. Logout and session revocation
        printStep("14. LOGOUT", sim.logout());
        printStep("15. GET_STUDENT_ID after logout (expected 6982)", sim.getStudentId());

        // 8. Unsupported instruction
        printStep("16. Unsupported INS 0x99 (expected 6D00)", sim.sendUnsupportedInstruction(0x99));

        // 9. Fresh card: 3 wrong attempts -> blocked card
        System.out.println("--- Inserting fresh virtual card to demonstrate 3-try card blocking ---\n");
        sim.insertNewCard();
        printStep("17. Wrong PIN attempt #1 (expected 63C2)", sim.verifyPin("9999"));
        printStep("18. Wrong PIN attempt #2 (expected 63C1)", sim.verifyPin("8888"));
        printStep("19. Wrong PIN attempt #3 (expected 6983 — BLOCKED)", sim.verifyPin("7777"));
        printStep("20. Correct PIN after blocking (expected 6983)", sim.verifyPin("1234"));
        printStep("21. GET_STATUS on blocked card", sim.getStatus());

        System.out.println("==================================================================");
        System.out.println(" Demo complete. (Note: PIN bytes are masked as '**' in APDU logs.)");
        System.out.println("==================================================================");
    }

    private static void printStep(String title, ApduResult result) {
        System.out.println(title);
        System.out.println("  >> APDU CMD : " + result.commandHex());
        System.out.println("  << SW       : " + result.swHex() + " (" + result.swMeaning() + ")");
        if (!result.responseData().isEmpty()) {
            System.out.println("  << DATA     : " + result.responseData());
        }
        System.out.println();
    }
}
