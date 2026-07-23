import java.io.*;
import java.net.*;
import java.util.*;

/**
 * Client for the Hollomon card-trading server.
 *
 * Speaks a line-based text protocol: after login the server streams card
 * lists as blocks of "CARD" / id / name / rank / price, terminated by "OK".
 * Commands are CARDS, OFFERS, CREDITS, BUY &lt;id&gt; and SELL &lt;id&gt; &lt;price&gt;.
 *
 * Also runs an optional auto-trading background thread. All server I/O is
 * guarded by a single lock so the menu thread and the auto-trader never
 * talk over each other on the socket.
 */
public class HollomonClient {
    private Socket socket;
    private BufferedReader read;
    private PrintWriter write;
    private ArrayList<Card> myCards = new ArrayList<>();
    private ArrayList<Card> offers = new ArrayList<>();
    private ArrayList<Card> newCardsBought = new ArrayList<>();
    private boolean autoTrading;
    private String savedUsername;
    private String savedPassword;
    private String savedHost;
    private int savedPort;

    private final Object socketLock = new Object();

    public void connect(String host, int port) throws IOException {
        synchronized (socketLock) {
            socket = new Socket(host, port);
            read = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            write = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true);
            // Remembered so reconnect() can dial back in after a dropped connection
            savedHost = host;
            savedPort = port;
        }
    }

    /** Sends the credentials; on success the server streams the starting hand. */
    public boolean login(String username, String password) throws IOException {
        synchronized (socketLock) {
            write.println(username.toLowerCase());
            write.println(password);

            String response = read.readLine();

            if (response.contains("logged in successfully")) {
                myCards = parseCards();
                savedUsername = username;
                savedPassword = password;
                return true;
            }
            return false;
        }
    }

    public boolean isConnected() {
        return socket != null && !socket.isClosed();
    }

    /**
     * Reads one card list from the server: "CARD" blocks of id / name /
     * rank / price, ending at "OK". Malformed blocks are skipped by
     * scanning ahead to the next CARD or OK marker.
     */
    public ArrayList<Card> parseCards() throws IOException {
        ArrayList<Card> cards = new ArrayList<>();

        String line = read.readLine();
        if (line.equals("TIMEOUT")) {
            throw new IOException("Server timeout");
        }
        while (line != null && !line.equals("OK")) {
            if (line.trim().equals("CARD")) {
                try {
                    String idLine = read.readLine().trim().replaceAll("[^0-9]", "");

                    if (idLine.isEmpty()) {
                        // No usable ID — consume the rest of this block and move on
                        read.readLine();
                        read.readLine();
                        read.readLine();
                        line = read.readLine();
                        continue;
                    }

                    long cardID = Long.parseLong(idLine);

                    if (cardID >= 4294967290L) {
                        // The server's special/system cards sit at the very top of
                        // the 32-bit ID range — skip their blocks entirely
                        read.readLine();
                        read.readLine();
                        read.readLine();
                        line = read.readLine();
                        continue;
                    }

                    String cardName = read.readLine().trim();
                    Card.Rank rank = Card.Rank.valueOf(read.readLine().trim());
                    int cardPrice = Integer.parseInt(read.readLine().trim());

                    cards.add(new Card(cardID, cardName, rank, cardPrice));

                } catch (Exception e) {
                    // Malformed block — resynchronise at the next CARD or OK
                    String nextLine;
                    while ((nextLine = read.readLine()) != null) {
                        if (nextLine.equals("CARD") || nextLine.equals("OK")) {
                            line = nextLine;
                            break;
                        }
                    }
                    if (nextLine == null || nextLine.equals("OK")) {
                        break;
                    }
                    continue;
                }
            }
            line = read.readLine();
        }
        return cards;
    }

    public ArrayList<Card> getMyCards() throws IOException {
        synchronized (socketLock) {
            write.println("CARDS");
            myCards = parseCards();
            return myCards;
        }
    }

    public int getMyCredit() throws IOException {
        synchronized (socketLock) {
            write.println("CREDITS");
            String response = read.readLine().trim();

            if (response.equals("TIMEOUT") || response.equals("ERROR")) {
                throw new IOException("Server timeout");
            }
            int credit = Integer.parseInt(response);
            read.readLine(); // trailing OK
            return credit;
        }
    }

    public ArrayList<Card> getOffers() throws IOException {
        synchronized (socketLock) {
            write.println("OFFERS");
            offers = parseCards();
            return offers;
        }
    }

    public boolean buyCard(long cardID) throws IOException {
        synchronized (socketLock) {
            write.println("BUY " + cardID);
            return read.readLine().trim().equals("OK");
        }
    }

    public boolean sellCard(long cardID, int cardPrice) throws IOException {
        synchronized (socketLock) {
            write.println("SELL " + cardID + " " + cardPrice);
            return read.readLine().trim().equals("OK");
        }
    }

    public void waitTwoSeconds() {
        try {
            Thread.sleep(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Tries up to five times to re-establish the connection and log back in. */
    public void reconnect() {
        int maxAttempts = 5;
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            waitTwoSeconds();
            try {
                connect(savedHost, savedPort);
                login(savedUsername, savedPassword);
                System.out.println("Reconnected successfully!");
                return;
            } catch (IOException e) {
                System.out.println("connection failed.....reconnecting");
            }
        }
    }

    public void close() throws IOException {
        synchronized (socketLock) {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        }
    }

    public void startAutoTrading() {
        autoTrading = true;
        Thread trader = new Thread(new AutoTrader());
        trader.setDaemon(true); // never keeps the program alive after exit
        trader.start();
    }

    public void stopAutoTrading() {
        autoTrading = false;
    }

    public ArrayList<Card> getNewCardsBought() {
        return newCardsBought;
    }

    public void clearNewCardsBought() {
        newCardsBought.clear();
    }

    /**
     * Background trading loop. Each cycle it buys the cheapest offered card
     * it doesn't already own (preferring the rarest rank it can afford),
     * then sells any duplicate cards at a fixed price per rank.
     */
    private class AutoTrader implements Runnable {

        @Override
        public void run() {
            while (autoTrading) {
                try {
                    ArrayList<Card> previousCards = new ArrayList<>(myCards);

                    offers = getOffers();
                    myCards = getMyCards();

                    if (offers.isEmpty() || myCards.isEmpty()) {
                        waitTwoSeconds();
                        continue;
                    }

                    // Cheapest unowned offer of each rank
                    Card cheapestUnique = null;
                    Card cheapestRare = null;
                    Card cheapestUncommon = null;
                    Card cheapestCommon = null;

                    for (Card offered : offers) {
                        if (myCards.contains(offered)) {
                            continue;
                        }
                        switch (offered.getRank()) {
                            case UNIQUE:
                                if (cheapestUnique == null || offered.getPrice() < cheapestUnique.getPrice()) {
                                    cheapestUnique = offered;
                                }
                                break;
                            case RARE:
                                if (cheapestRare == null || offered.getPrice() < cheapestRare.getPrice()) {
                                    cheapestRare = offered;
                                }
                                break;
                            case UNCOMMON:
                                if (cheapestUncommon == null || offered.getPrice() < cheapestUncommon.getPrice()) {
                                    cheapestUncommon = offered;
                                }
                                break;
                            case COMMON:
                                if (cheapestCommon == null || offered.getPrice() < cheapestCommon.getPrice()) {
                                    cheapestCommon = offered;
                                }
                                break;
                        }
                    }

                    // Buy the rarest one we can afford
                    int currentCredit = getMyCredit();
                    boolean bought = false;
                    if (cheapestUnique != null && currentCredit >= cheapestUnique.getPrice()) {
                        buyCard(cheapestUnique.getID());
                        bought = true;
                        newCardsBought.add(cheapestUnique);
                    } else if (cheapestRare != null && currentCredit >= cheapestRare.getPrice()) {
                        buyCard(cheapestRare.getID());
                        bought = true;
                        newCardsBought.add(cheapestRare);
                    } else if (cheapestUncommon != null && currentCredit >= cheapestUncommon.getPrice()) {
                        buyCard(cheapestUncommon.getID());
                        bought = true;
                        newCardsBought.add(cheapestUncommon);
                    } else if (cheapestCommon != null && currentCredit >= cheapestCommon.getPrice()) {
                        buyCard(cheapestCommon.getID());
                        bought = true;
                        newCardsBought.add(cheapestCommon);
                    }

                    if (bought) {
                        myCards = getMyCards();
                        currentCredit = getMyCredit();
                        System.out.println("[Auto-Trading update: Card bought successfully! \nYour card list is updated and your credit available now is " + currentCredit + "]\n");
                    }

                    waitTwoSeconds();

                    // Sell duplicates (same name + rank) at a fixed price per rank
                    boolean sold = false;
                    HashSet<Card> seen = new HashSet<>();
                    for (Card myCard : myCards) {
                        if (seen.contains(myCard)) {
                            switch (myCard.getRank()) {
                                case COMMON:
                                    sellCard(myCard.getID(), 3);
                                    break;
                                case UNCOMMON:
                                    sellCard(myCard.getID(), 8);
                                    break;
                                case RARE:
                                    sellCard(myCard.getID(), 100);
                                    break;
                                case UNIQUE:
                                    sellCard(myCard.getID(), 400);
                                    break;
                            }
                            sold = true;
                        } else {
                            seen.add(myCard);
                        }
                    }
                    if (sold) {
                        myCards = getMyCards();
                    }

                    // Report anything that left our hand since last cycle as sold
                    HashSet<Long> currentIDs = new HashSet<>();
                    for (Card card : myCards) {
                        currentIDs.add(card.getID());
                    }
                    for (Card old : previousCards) {
                        if (!currentIDs.contains(old.getID())) {
                            System.out.println("[Sale update: " + old + " has successfully been sold to a buyer!]\n");
                        }
                    }

                } catch (IOException e) {
                    if (!autoTrading) {
                        break; // socket was closed because the player quit
                    }
                    System.out.println("Connection lost, reconnecting....");
                    reconnect();
                }

                waitTwoSeconds();
            }
        }
    }
}
