package server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

public class ServerMain {

    private static int parseIntOrDefault(String s, int def) {
        try { return Integer.parseInt(s); }
        catch (Exception e) { return def; }
    }

    public static void main(String[] args) throws IOException {
        // args: [D] [S]
        int D = (args.length >= 1) ? parseIntOrDefault(args[0], 5) : 5;
        int S = (args.length >= 2) ? parseIntOrDefault(args[1], 1) : 1;

        ServerSocket ss = new ServerSocket(12345);

        AuthService auth = new AuthService();
        TimeSeriesService ts = new TimeSeriesService(D, S);

        System.out.println("[Server] Listening on port " + 12345 + " (D=" + D + ", S=" + S + ")");

        while (true) {

            Socket socket = ss.accept();

            ClientHandler handler = new ClientHandler(socket, auth, ts);
            new Thread(handler).start();
        }
    }
}
