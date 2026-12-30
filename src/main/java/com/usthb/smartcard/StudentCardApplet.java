package com.usthb.smartcard;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.framework.OwnerPIN;
import javacard.framework.Util;

/**
 * StudentCardApplet — Java Card Applet for Secure University Student Smart Card.
 *
 * Stage 1: Applet lifecycle (install, select), CLA validation, basic APDU communication.
 * Stage 2: OwnerPIN authentication, 3-attempt retry counter, card blocking (0x6983),
 *          session state tracking, logout, and deselection cleanup.
 * Stage 3: Protected student identification (GET_STUDENT_ID), on-card access control
 *          (CHECK_ACCESS), and authenticated PIN modification (CHANGE_PIN).
 */
public class StudentCardApplet extends Applet {

    // Proprietary CLA byte
    public static final byte CLA_PROPRIETARY = (byte) 0x80;

    // Instruction bytes (INS)
    public static final byte INS_VERIFY_PIN     = (byte) 0x20;
    public static final byte INS_CHANGE_PIN     = (byte) 0x24;
    public static final byte INS_GET_STUDENT_ID = (byte) 0x30;
    public static final byte INS_CHECK_ACCESS   = (byte) 0x40;
    public static final byte INS_GET_STATUS     = (byte) 0x50;
    public static final byte INS_LOGOUT         = (byte) 0x60;

    // University area codes (P1 parameter for CHECK_ACCESS)
    public static final byte AREA_LIBRARY             = (byte) 0x01;
    public static final byte AREA_CLASSROOM           = (byte) 0x02;
    public static final byte AREA_SERVER_ROOM         = (byte) 0x03;
    public static final byte AREA_ADMINISTRATION_ROOM = (byte) 0x04;

    // Default Applet AID (hex: F0 00 00 00 01 01)
    public static final String AID_HEX = "F00000000101";

    // PIN parameters
    public static final byte PIN_TRY_LIMIT = (byte) 3;
    public static final byte PIN_SIZE      = (byte) 4;

    // Custom / ISO 7816-4 Status Words
    public static final short SW_AUTH_FAILED_BASE    = (short) 0x63C0;
    public static final short SW_AUTH_METHOD_BLOCKED = (short) 0x6983;

    // Default demonstration PIN: "1234" (ASCII bytes) — used only at installation
    private static final byte[] DEFAULT_PIN = { (byte) '1', (byte) '2', (byte) '3', (byte) '4' };

    // Static ASCII fragments for GET_STATUS response (no String usage inside applet)
    private static final byte[] PREFIX_ACTIVE  = {
        'S','T','A','T','U','S','=','A','C','T','I','V','E',';','A','U','T','H','='
    };
    private static final byte[] PREFIX_BLOCKED = {
        'S','T','A','T','U','S','=','B','L','O','C','K','E','D',';','A','U','T','H','='
    };
    private static final byte[] MID_TRIES = {
        ';','T','R','I','E','S','='
    };

    // Protected demonstration student data (exposed only after PIN authentication)
    private static final byte[] STUDENT_INFO = {
        'I','D','=','U','S','T','H','B','-','2','0','2','6','-','0','0','0','1',';',
        'N','A','M','E','=','D','e','m','o',' ','S','t','u','d','e','n','t',';',
        'T','Y','P','E','=','U','N','I','V','E','R','S','I','T','Y','_','S','T','U','D','E','N','T',';',
        'S','T','A','T','U','S','=','A','C','T','I','V','E'
    };

    // Access decision responses
    private static final byte[] ACCESS_ALLOWED = { 'A','L','L','O','W','E','D' };
    private static final byte[] ACCESS_DENIED  = { 'D','E','N','I','E','D' };

    // Java Card OwnerPIN managing PIN storage, verification, and retry counter
    private final OwnerPIN pin;

    /**
     * Private constructor invoked during applet installation.
     * Initializes OwnerPIN with max 3 tries, max length 4, and default PIN "1234".
     */
    private StudentCardApplet() {
        pin = new OwnerPIN(PIN_TRY_LIMIT, PIN_SIZE);
        pin.update(DEFAULT_PIN, (short) 0, PIN_SIZE);
        register();
    }

    /**
     * Java Card entry point called by the JCRE to instantiate and register the applet.
     */
    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new StudentCardApplet();
    }

    /**
     * Called by the JCRE when the applet is deselected or the card is reset.
     * Clears the authenticated session without resetting the retry counter if unauthenticated.
     */
    @Override
    public void deselect() {
        clearAuthenticationSession();
    }

    /**
     * Processes incoming APDU commands from the host/CAD.
     */
    @Override
    public void process(APDU apdu) {
        // Return 0x9000 when the applet is selected
        if (selectingApplet()) {
            return;
        }

        byte[] buffer = apdu.getBuffer();
        byte cla = buffer[ISO7816.OFFSET_CLA];
        byte ins = buffer[ISO7816.OFFSET_INS];

        if (cla != CLA_PROPRIETARY) {
            ISOException.throwIt(ISO7816.SW_CLA_NOT_SUPPORTED);
        }

        switch (ins) {
            case INS_VERIFY_PIN:
                handleVerifyPin(apdu);
                break;
            case INS_CHANGE_PIN:
                handleChangePin(apdu);
                break;
            case INS_GET_STUDENT_ID:
                handleGetStudentId(apdu);
                break;
            case INS_CHECK_ACCESS:
                handleCheckAccess(apdu);
                break;
            case INS_GET_STATUS:
                handleGetStatus(apdu);
                break;
            case INS_LOGOUT:
                handleLogout();
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    /**
     * Security gate for all protected commands.
     * Throws 0x6983 if the card is blocked, or 0x6982 if not authenticated.
     */
    private void requireAuthenticated() {
        if (pin.getTriesRemaining() == (byte) 0) {
            ISOException.throwIt(SW_AUTH_METHOD_BLOCKED);
        }
        if (!pin.isValidated()) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }
    }

    /**
     * VERIFY_PIN (INS 0x20):
     * - Rejects immediately with 0x6983 if the card is already blocked.
     * - Validates incoming APDU length and ensures 4 ASCII digits (0x6A80 if malformed).
     * - Verifies via OwnerPIN.check():
     *     - Match: returns 0x9000 and activates authenticated session.
     *     - Mismatch with tries left > 0: throws 0x63Cx (x = remaining tries).
     *     - Mismatch with tries left == 0: throws 0x6983 (card blocked).
     */
    private void handleVerifyPin(APDU apdu) {
        if (pin.getTriesRemaining() == (byte) 0) {
            ISOException.throwIt(SW_AUTH_METHOD_BLOCKED);
        }

        byte[] buffer = apdu.getBuffer();
        short lc = (short) (buffer[ISO7816.OFFSET_LC] & 0xFF);
        short bytesRead = apdu.setIncomingAndReceive();

        if (lc != PIN_SIZE || bytesRead != PIN_SIZE) {
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }

        if (!isValidNumericPin(buffer, ISO7816.OFFSET_CDATA, PIN_SIZE)) {
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }

        boolean matched = pin.check(buffer, ISO7816.OFFSET_CDATA, PIN_SIZE);
        Util.arrayFillNonAtomic(buffer, ISO7816.OFFSET_CDATA, PIN_SIZE, (byte) 0);

        if (!matched) {
            byte triesRemaining = pin.getTriesRemaining();
            if (triesRemaining == (byte) 0) {
                ISOException.throwIt(SW_AUTH_METHOD_BLOCKED);
            }
            ISOException.throwIt((short) (SW_AUTH_FAILED_BASE | (triesRemaining & 0x0F)));
        }
    }

    /**
     * CHANGE_PIN (INS 0x24):
     * Requires prior authentication (0x6982 if not authenticated, 0x6983 if blocked).
     * Expects 8 bytes in CData: <4-digit old PIN><4-digit new PIN>.
     * - Rejects malformed lengths or non-digit bytes with 0x6A80 without consuming tries.
     * - Re-verifies old PIN via OwnerPIN.check() (0x63Cx / 0x6983 on mismatch).
     * - Updates PIN via OwnerPIN.update() (which also clears the validated flag so the
     *   holder must authenticate with the new PIN).
     */
    private void handleChangePin(APDU apdu) {
        requireAuthenticated();

        byte[] buffer = apdu.getBuffer();
        short expectedLen = (short) (PIN_SIZE * 2);
        short lc = (short) (buffer[ISO7816.OFFSET_LC] & 0xFF);
        short bytesRead = apdu.setIncomingAndReceive();

        if (lc != expectedLen || bytesRead != expectedLen) {
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }

        short oldPinOffset = ISO7816.OFFSET_CDATA;
        short newPinOffset = (short) (ISO7816.OFFSET_CDATA + PIN_SIZE);

        if (!isValidNumericPin(buffer, oldPinOffset, PIN_SIZE)
                || !isValidNumericPin(buffer, newPinOffset, PIN_SIZE)) {
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }

        if (!pin.check(buffer, oldPinOffset, PIN_SIZE)) {
            Util.arrayFillNonAtomic(buffer, oldPinOffset, expectedLen, (byte) 0);
            byte triesRemaining = pin.getTriesRemaining();
            if (triesRemaining == (byte) 0) {
                ISOException.throwIt(SW_AUTH_METHOD_BLOCKED);
            }
            ISOException.throwIt((short) (SW_AUTH_FAILED_BASE | (triesRemaining & 0x0F)));
        }

        pin.update(buffer, newPinOffset, PIN_SIZE);
        Util.arrayFillNonAtomic(buffer, oldPinOffset, expectedLen, (byte) 0);
    }

    /**
     * GET_STUDENT_ID (INS 0x30):
     * Requires authentication. Returns demonstration student identification fields.
     */
    private void handleGetStudentId(APDU apdu) {
        requireAuthenticated();

        byte[] buffer = apdu.getBuffer();
        short len = (short) STUDENT_INFO.length;
        Util.arrayCopyNonAtomic(STUDENT_INFO, (short) 0, buffer, (short) 0, len);
        apdu.setOutgoingAndSend((short) 0, len);
    }

    /**
     * CHECK_ACCESS (INS 0x40):
     * Requires authentication. Enforces on-card access policy based on P1 area code:
     *   0x01 LIBRARY             -> ALLOWED
     *   0x02 CLASSROOM           -> ALLOWED
     *   0x03 SERVER_ROOM         -> DENIED
     *   0x04 ADMINISTRATION_ROOM -> DENIED
     *   Any other P1             -> 0x6A80 (SW_WRONG_DATA)
     */
    private void handleCheckAccess(APDU apdu) {
        requireAuthenticated();

        byte[] buffer = apdu.getBuffer();
        byte areaCode = buffer[ISO7816.OFFSET_P1];
        byte[] decision;

        switch (areaCode) {
            case AREA_LIBRARY:
            case AREA_CLASSROOM:
                decision = ACCESS_ALLOWED;
                break;
            case AREA_SERVER_ROOM:
            case AREA_ADMINISTRATION_ROOM:
                decision = ACCESS_DENIED;
                break;
            default:
                ISOException.throwIt(ISO7816.SW_WRONG_DATA);
                return;
        }

        short len = (short) decision.length;
        Util.arrayCopyNonAtomic(decision, (short) 0, buffer, (short) 0, len);
        apdu.setOutgoingAndSend((short) 0, len);
    }

    /**
     * GET_STATUS (INS 0x50):
     * Returns ASCII status without exposing any PIN data:
     *   STATUS=ACTIVE|BLOCKED;AUTH=0|1;TRIES=<0..3>
     */
    private void handleGetStatus(APDU apdu) {
        byte[] buffer = apdu.getBuffer();
        byte triesRemaining = pin.getTriesRemaining();
        boolean blocked = (triesRemaining == (byte) 0);
        boolean authenticated = pin.isValidated();

        byte[] prefix = blocked ? PREFIX_BLOCKED : PREFIX_ACTIVE;
        short offset = (short) 0;

        offset = Util.arrayCopyNonAtomic(prefix, (short) 0, buffer, offset, (short) prefix.length);
        buffer[offset++] = authenticated ? (byte) '1' : (byte) '0';
        offset = Util.arrayCopyNonAtomic(MID_TRIES, (short) 0, buffer, offset, (short) MID_TRIES.length);
        buffer[offset++] = (byte) ('0' + (triesRemaining & 0x0F));

        apdu.setOutgoingAndSend((short) 0, offset);
    }

    /**
     * LOGOUT (INS 0x60):
     * Clears the authenticated session without resetting a decremented retry counter.
     */
    private void handleLogout() {
        clearAuthenticationSession();
    }

    /**
     * Clears the OwnerPIN validated flag ONLY if currently validated.
     * Preserves any decremented retry counter or blocked state.
     */
    private void clearAuthenticationSession() {
        if (pin.isValidated()) {
            pin.reset();
        }
    }

    /**
     * Validates that every byte in the PIN slice is an ASCII digit ('0'..'9').
     */
    private boolean isValidNumericPin(byte[] buf, short offset, short length) {
        for (short i = 0; i < length; i++) {
            byte b = buf[(short) (offset + i)];
            if (b < (byte) '0' || b > (byte) '9') {
                return false;
            }
        }
        return true;
    }
}
