package com.mg4.zorst.audio;

/** Audio device IDs are transient; reconnect by a stable address or an unambiguous name. */
public final class OutputDevicePolicy {
    public static final class Device {
        public final int id, type;
        public final String address, name;
        public Device(int id, int type, String address, String name) {
            this.id = id; this.type = type;
            this.address = address == null ? "" : address;
            this.name = name == null ? "" : name;
        }
    }

    public static int match(int type, String address, String name, Device[] devices) {
        if (type < 0) return -1;
        int found = -1;
        for (Device device : devices) {
            boolean same = address != null && !address.isEmpty() ? address.equals(device.address)
                    : name != null && !name.isEmpty() && name.equals(device.name);
            if (device.type == type && same) {
                if (found != -1) return -1;
                found = device.id;
            }
        }
        return found;
    }
}
