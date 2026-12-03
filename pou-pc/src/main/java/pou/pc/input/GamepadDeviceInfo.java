package pou.pc.input;

/**
 * Descriptor for a connected physical or virtual gamepad slot.
 */
public record GamepadDeviceInfo(
        String id,
        String name,
        String backend,
        int slotIndex,
        int vendorId,
        int productId) {
}
