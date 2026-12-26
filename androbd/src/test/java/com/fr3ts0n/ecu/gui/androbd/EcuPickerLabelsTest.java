package com.fr3ts0n.ecu.gui.androbd;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class EcuPickerLabelsTest
{
    @Test
    public void retainsEveryPreviouslyRecognizedModuleAndProtocol()
    {
        int[][] cases = {
                {0x10, R.string.ecu_picker_engine, R.string.ecu_picker_protocol_kwp},
                {0x12, R.string.ecu_picker_transmission, R.string.ecu_picker_protocol_kwp},
                {0x7E8, R.string.ecu_picker_engine, R.string.ecu_picker_protocol_can11},
                {0x7E9, R.string.ecu_picker_transmission, R.string.ecu_picker_protocol_can11},
                {0x7EA, R.string.ecu_picker_scm, R.string.ecu_picker_protocol_can11},
                {0x18DAF110, R.string.ecu_picker_engine, R.string.ecu_picker_protocol_can29},
                {0x18DAF121, R.string.ecu_picker_transmission, R.string.ecu_picker_protocol_can29}
        };
        for (int[] entry : cases)
        {
            assertEquals(entry[1], EcuPickerLabels.name(entry[0]));
            assertEquals(entry[2], EcuPickerLabels.protocol(entry[0]));
        }
    }

    @Test
    public void unknownAddressStaysGenericAndExact()
    {
        assertEquals(R.string.ecu_picker_unknown, EcuPickerLabels.name(0x123));
        assertEquals(0, EcuPickerLabels.protocol(0x123));
        assertEquals("0x123", EcuPickerLabels.formatAddress(0x123));
        assertEquals("0x18DAF110", EcuPickerLabels.formatAddress(0x18DAF110));
    }
}
