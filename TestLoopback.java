import java.net.*;
import java.nio.channels.*;
public class TestLoopback {
    public static void main(String[] args) throws Exception {
        // Test TCP loopback
        try (ServerSocket ss = new ServerSocket(0)) {
            try (Socket s = new Socket("127.0.0.1", ss.getLocalPort())) {
                System.out.println("TCP loopback OK on port " + ss.getLocalPort());
            }
        }
        // Test Selector with WindowsSelectorProvider
        try (Selector sel = java.nio.channels.Selector.open()) {
            System.out.println("Selector open OK: " + sel.getClass().getName());
        }
    }
}
