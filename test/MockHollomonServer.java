import java.io.*;
import java.net.*;

/**
 * Minimal stand-in for the university's Hollomon trading server, speaking
 * the same line protocol the client expects. Serves one client at a time,
 * forever, with scripted data.
 */
public class MockHollomonServer {
    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(args[0]);
        try (ServerSocket ss = new ServerSocket(port)) {
            System.out.println("Mock Hollomon server listening on port " + port);
            while (true) {
                try (Socket s = ss.accept()) {
                    serve(s);
                } catch (IOException e) {
                    // Client dropped mid-session — wait for the next one
                }
            }
        }
    }

    static void serve(Socket s) throws IOException {
        BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream()));
        PrintWriter out = new PrintWriter(new OutputStreamWriter(s.getOutputStream()), true);

        String user = in.readLine();
        in.readLine(); // password
        out.println("User " + user + " logged in successfully");
        sendMyCards(out); // starting hand follows login

        String line;
        while ((line = in.readLine()) != null) {
            if (line.equals("CARDS")) {
                sendMyCards(out);
            } else if (line.equals("OFFERS")) {
                sendOffers(out);
            } else if (line.equals("CREDITS")) {
                out.println("500");
                out.println("OK");
            } else if (line.startsWith("BUY ")) {
                out.println(line.equals("BUY 9") ? "OK" : "ERROR");
            } else if (line.startsWith("SELL ")) {
                out.println("OK");
            }
        }
    }

    static void sendMyCards(PrintWriter out) {
        // Unsorted on purpose (client must sort); includes a duplicate pair
        // (same name+rank, different IDs) and a system card to be skipped.
        card(out, "2", "Goblin", "COMMON", "5");
        card(out, "1", "Dragon", "UNIQUE", "100");
        card(out, "3", "Goblin", "COMMON", "6");
        card(out, "4294967295", "SystemCard", "COMMON", "0");
        out.println("OK");
    }

    static void sendOffers(PrintWriter out) {
        card(out, "9", "Phoenix", "RARE", "50");
        card(out, "8", "Imp", "COMMON", "2");
        out.println("OK");
    }

    static void card(PrintWriter out, String id, String name, String rank, String price) {
        out.println("CARD");
        out.println(id);
        out.println(name);
        out.println(rank);
        out.println(price);
    }
}
