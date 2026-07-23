import java.io.*;
import java.net.*;
import java.util.*;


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
    private boolean isConnected;

    private final Object socketLock = new Object();

    public void connect(String host, int port) throws IOException {
        synchronized (socketLock) {
            socket = new Socket(host, port);
            read = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            write = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true);
            savedHost = host;
            savedPort = port;
        }
    }

    public boolean login (String username, String password) throws IOException {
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

    public boolean isConnected() {
        return socket !=null && !socket.isClosed();
    }

    public ArrayList<Card> parseCards() throws IOException {
        ArrayList<Card> card = new ArrayList<>();

        String line = read.readLine();
        if (line.equals("TIMEOUT")) {
            throw new IOException("Server timeout");
        }
        while (line != null && !line.equals("OK")) {
            if (line.trim().equals("CARD")) {
                 try {
                    String idLine = read.readLine().trim().replaceAll("[^0-9]", "");


                    if (idLine.isEmpty()) {
                        read.readLine();
                        read.readLine();
                        read.readLine();
                        line = read.readLine();
                        continue;
                    }

                    long cardID = Long.parseLong(idLine);

                    if (cardID >= 4294967290L) {
                        read.readLine();
                        read.readLine();
                        read.readLine();
                        line = read.readLine();
                        continue;
                    }

                    String cardName = read.readLine().trim();
                    String cardRank = read.readLine().trim();
                    Card.Rank rank = Card.Rank.valueOf(cardRank);
                    int cardPrice = Integer.parseInt(read.readLine().trim());

                    card.add(new Card(cardID, cardName, rank, cardPrice));

                } catch (Exception e) {


                    String nextLine;
                    while ((nextLine = read.readLine()) != null) {
                        if (nextLine.equals("CARD") || nextLine.equals("OK"))  {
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
        return card;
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
            read.readLine();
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

    public boolean sellCard (long cardID, int cardPrice) throws IOException {
        synchronized (socketLock) {
            write.println("SELL " + cardID + " " + cardPrice);
            return read.readLine().trim().equals("OK");
        }
    }

    public void waitTwoSeconds() {
        try {
            Thread.sleep(2000);
            } catch (InterruptedException e) {
        }
    }

    public void reconnect() {
        int maxAttempts = 5;
            for (int attempt = 0; attempt < maxAttempts; attempt++ ) {
                waitTwoSeconds();
                try {
                    connect(savedHost, savedPort);
                    login(savedUsername, savedPassword);
                    System.out.println("Reconnected successfully!");
                    return;
                    } catch (IOException e){
                        System.out.println("connection failed.....reconnecting");
                    }
        }
    }


    public void close() throws IOException {
        if (socket != null && !socket.isClosed()) {
            synchronized (socketLock) { socket.close(); }
        }
    }
    public void startAutoTrading() {
        autoTrading = true;
        new Thread(new AutoTrader()).start();
    }

    public void stopAutoTrading() { autoTrading = false; }

    public ArrayList<Card> getNewCardsBought() { return newCardsBought; }

    public void clearNewCardsBought() { newCardsBought.clear(); }


    private class AutoTrader implements Runnable {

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

                    Card cheapestUnique = null;
                    Card cheapestRare = null;
                    Card cheapestUncommon = null;
                    Card cheapestCommon = null;

                    //Checks card to buy
                    for (Card offeredCard : offers) {
                        if (offeredCard.rank == Card.Rank.UNIQUE && !myCards.contains(offeredCard)) {
                            if (cheapestUnique == null || offeredCard.getPrice() < cheapestUnique.getPrice()) { cheapestUnique = offeredCard; }
                        } else if (offeredCard.rank == Card.Rank.RARE && !myCards.contains(offeredCard)) {
                            if (cheapestRare == null || offeredCard.getPrice() < cheapestRare.getPrice()) { cheapestRare = offeredCard; }
                        } else if (offeredCard.rank == Card.Rank.UNCOMMON && !myCards.contains(offeredCard)) {
                            if (cheapestUncommon == null || offeredCard.getPrice() < cheapestUncommon.getPrice()) { cheapestUncommon = offeredCard; }
                        } else if (offeredCard.rank == Card.Rank.COMMON && !myCards.contains(offeredCard)) {
                            if (cheapestCommon == null || offeredCard.getPrice() < cheapestCommon.getPrice()) { cheapestCommon = offeredCard; }
                        }
                    }

                    //buying
                    int currentCredit = getMyCredit();
                    boolean bought = false;
                    if (cheapestUnique != null && currentCredit >= cheapestUnique.getPrice()) { buyCard(cheapestUnique.getID());
                    bought = true;
                    newCardsBought.add(cheapestUnique);
                    } else if (cheapestRare != null && currentCredit >= cheapestRare.getPrice()) {
                    buyCard(cheapestRare.getID());
                    bought = true;
                    newCardsBought.add(cheapestRare);
                    } else if (cheapestUncommon != null && currentCredit >= cheapestUncommon.getPrice()) { buyCard(cheapestUncommon.getID());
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
                        System.out.println("[Auto-Trading update: Card bought successfully! \nYour card list is updated and your credit available now is " + currentCredit +"]\n");
                    }

                    waitTwoSeconds();

                //selling
                    boolean sold = false;
                    HashSet<Card> c = new HashSet<>();
                    for (Card myCard:myCards) {
                        if (c.contains(myCard)) {
                            if (myCard.rank == Card.Rank.COMMON) {
                                sellCard(myCard.getID(), 3);
                                sold = true;
                            } else if (myCard.rank == Card.Rank.UNCOMMON) {
                                sellCard(myCard.getID(), 8);
                                sold = true;
                            } else if (myCard.rank == Card.Rank.RARE) {
                                sellCard(myCard.getID(), 100);
                                sold = true;
                            } else if (myCard.rank == Card.Rank.UNIQUE) {
                                sellCard(myCard.getID(), 400);
                                sold = true;
                            }
                        } else { c.add(myCard); }
                    }
                    if (sold) { myCards = getMyCards(); }

                    HashSet<Long> currentIDs = new HashSet<>();
                    for (Card card:myCards) {
                        currentIDs.add(card.getID());
                    }
                    for (Card old:previousCards) {
                        if (!currentIDs.contains(old.getID())) {
                            System.out.println("[Sale update: " + old + " has successfully been sold to a buyer!]\n");
                        }
                    }

                } catch (IOException e) {
                    System.out.println("Connection lost, reconnecting....");
                    reconnect();
                }

                    waitTwoSeconds();
            }
        }

    }

}

