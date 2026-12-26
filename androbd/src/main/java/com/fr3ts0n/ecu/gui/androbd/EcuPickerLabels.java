package com.fr3ts0n.ecu.gui.androbd;

import java.util.Locale;

/**
 * Display-only labels for ECU addresses already recognized by AndrOBD.
 * This class never infers or changes a connection, protocol, or address.
 */
final class EcuPickerLabels
{
    private EcuPickerLabels() {}

    static int name(int address)
    {
        switch (address)
        {
            case 0x10:
            case 0x7E8:
            case 0x18DAF110:
                return R.string.ecu_picker_engine;
            case 0x12:
            case 0x7E9:
            case 0x18DAF121:
                return R.string.ecu_picker_transmission;
            case 0x7EA:
                return R.string.ecu_picker_scm;
            default:
                return R.string.ecu_picker_unknown;
        }
    }

    /** Zero means that the existing address table does not identify a protocol. */
    static int protocol(int address)
    {
        switch (address)
        {
            case 0x10:
            case 0x12:
                return R.string.ecu_picker_protocol_kwp;
            case 0x7E8:
            case 0x7E9:
            case 0x7EA:
                return R.string.ecu_picker_protocol_can11;
            case 0x18DAF110:
            case 0x18DAF121:
                return R.string.ecu_picker_protocol_can29;
            default:
                return 0;
        }
    }

    static String formatAddress(int address)
    {
        return String.format(Locale.ROOT, "0x%X", address);
    }
}
