import com.mg4.zorst.audio.OutputDevicePolicy;
import com.mg4.zorst.audio.OutputDevicePolicy.Device;

public final class CheckOutputDevicePolicy {
    public static void main(String[] args) {
        Device[] devices = {new Device(1,21,"bus_front","Car"), new Device(2,21,"bus_rear","Car"),
                new Device(3,8,"AA:BB:CC","Speaker"), new Device(4,2,"","Built-in")};
        check(OutputDevicePolicy.match(-1,"","",devices)==-1,"Default not honored");
        check(OutputDevicePolicy.match(21,"bus_rear","Car",devices)==2,"Rear address ignored");
        check(OutputDevicePolicy.match(8,"AA:BB:CC","Speaker",devices)==3,"Bluetooth not resolved");
        check(OutputDevicePolicy.match(8,"AA:BB:CC","Old name",new Device[]{new Device(75,8,"AA:BB:CC","New name")})==75,"Reconnect ID/name change failed");
        check(OutputDevicePolicy.match(2,"","Built-in",devices)==4,"Unique addressless device failed");
        check(OutputDevicePolicy.match(21,"","Car",devices)==-1,"Ambiguous bus guessed");
        check(OutputDevicePolicy.match(8,"DD:EE:FF","Speaker",devices)==-1,"Missing Bluetooth chose wrong speaker");
        check(OutputDevicePolicy.match(8,"AA:BB:CC","Speaker",new Device[0])==-1,"Removed device retained");
        System.out.println("PASS: default, bus address, Bluetooth reconnect, name fallback, ambiguity and removal");
    }
    static void check(boolean value,String message) { if(!value)throw new AssertionError(message); }
}
