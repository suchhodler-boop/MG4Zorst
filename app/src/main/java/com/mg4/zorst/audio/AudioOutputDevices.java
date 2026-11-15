package com.mg4.zorst.audio;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;

public final class AudioOutputDevices {
    private AudioOutputDevices() { }
    public static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("mg4zorst_audio_output", Context.MODE_PRIVATE);
    }
    public static AudioDeviceInfo[] outputs(Context context) {
        AudioManager manager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        java.util.ArrayList<AudioDeviceInfo> outputs = new java.util.ArrayList<>();
        for (AudioDeviceInfo device : manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            // The modem/call uplink is not a speaker and can invalidate a normal AudioTrack.
            if (device.getType() != AudioDeviceInfo.TYPE_TELEPHONY) outputs.add(device);
        }
        return outputs.toArray(new AudioDeviceInfo[0]);
    }
    public static OutputDevicePolicy.Device describe(AudioDeviceInfo device) {
        String address = "";
        try { address = String.valueOf(AudioDeviceInfo.class.getMethod("getAddress").invoke(device)); }
        catch (Exception ignored) { }
        return new OutputDevicePolicy.Device(device.getId(), device.getType(), address, String.valueOf(device.getProductName()));
    }
    public static String label(AudioDeviceInfo device) {
        OutputDevicePolicy.Device d = describe(device);
        String kind;
        switch (d.type) {
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: kind = "Bluetooth audio"; break;
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO: kind = "Bluetooth call audio"; break;
            case AudioDeviceInfo.TYPE_BUS: kind = "Car audio bus"; break;
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER: kind = "Built-in speakers"; break;
            case AudioDeviceInfo.TYPE_USB_DEVICE:
            case AudioDeviceInfo.TYPE_USB_HEADSET: kind = "USB audio"; break;
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
            case AudioDeviceInfo.TYPE_WIRED_HEADSET: kind = "Wired audio"; break;
            default: kind = "Output type " + d.type;
        }
        return kind + " | " + d.name + (d.address.isEmpty() ? "" : " | " + d.address) + " | ID " + d.id;
    }
    public static void select(Context context, AudioDeviceInfo device) {
        SharedPreferences.Editor editor = preferences(context).edit();
        if (device == null) editor.putInt("type", -1).remove("address").remove("name");
        else {
            OutputDevicePolicy.Device d = describe(device);
            editor.putInt("type", d.type).putString("address", d.address).putString("name", d.name);
        }
        editor.putLong("request", System.nanoTime()).apply();
    }
    public static int selectedId(Context context, AudioDeviceInfo[] devices) {
        SharedPreferences prefs = preferences(context);
        OutputDevicePolicy.Device[] available = new OutputDevicePolicy.Device[devices.length];
        for (int i = 0; i < devices.length; i++) available[i] = describe(devices[i]);
        return OutputDevicePolicy.match(prefs.getInt("type", -1), prefs.getString("address", ""),
                prefs.getString("name", ""), available);
    }
}
