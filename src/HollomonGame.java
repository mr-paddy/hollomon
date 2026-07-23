import java.io.*;
import java.util.*;

/**
 * Menu-driven front end for the Hollomon card-trading game.
 *
 * Connects to the trading server (host and port can be overridden on the
 * command line: {@code java HollomonGame [host] [port]}), logs the player
 * in, then loops over the menu. A dropped connection triggers an automatic
 * reconnect and returns to the menu.
 */
public class HollomonGame {

    private static final String DEFAULT_HOST = "netsrv.cim.rhul.ac.uk";
    private static final int DEFAULT_PORT = 1812;

    public static void main(String[] args) throws IOException {
        String host = args.length > 0 ? args[0] : DEFAULT_HOST;
        int port = args.length > 1 ? Integer.parseInt(args[1]) : DEFAULT_PORT;

        Scanner input = new Scanner(System.in);
        HollomonClient client = new HollomonClient();
        boolean running = true;
        String autoTradingStatus = "OFF";

        try {
            System.out.print("Username: ");
            String username = input.nextLine();

            System.out.print("Password: ");
            String password = input.nextLine();

            System.out.println();

            try {
                client.connect(host, port);
                if (!client.login(username, password)) {
                    System.err.println("Incorrect username or password!");
                    return;
                }
            } catch (IOException e) {
                System.err.println("Could not connect: " + e.getMessage());
                return;
            }

            System.out.println("\nWelcome to the Hollomon Trading Cards game!\n");

            while (running) {
                String menu = """
                            1. List my cards
                            2. Show my credits
                            3. List available cards
                            4. Buy card
                            5. Sell card
                            6. Auto-trading [Status: %s]
                            7. Exit
                            """.formatted(autoTradingStatus);

                System.out.println(menu + "\n\nPlease enter your choice: ");

                int menuInput;
                try {
                    menuInput = Integer.parseInt(input.nextLine().trim());
                } catch (NumberFormatException e) {
                    System.out.println("Invalid input! Please enter a number from 1 to 7:\n");
                    continue;
                }

                // Server errors reconnect and drop back to the menu
                try {
                    ArrayList<Card> cards;
                    long id;
                    int price;
                    switch (menuInput) {
                        case 1:
                            cards = client.getMyCards();
                            Collections.sort(cards);
                            for (Card card : cards) {
                                System.out.println(card);
                            }
                            System.out.println("\n");
                            break;
                        case 2:
                            int credit = client.getMyCredit();
                            System.out.println("Your available credit: " + credit + "\n");
                            break;
                        case 3:
                            cards = client.getOffers();
                            Collections.sort(cards);
                            for (Card card : cards) {
                                System.out.println(card);
                            }
                            System.out.println("\n");
                            break;
                        case 4:
                            System.out.println("Enter card ID: ");
                            try {
                                id = Long.parseLong(input.nextLine().trim());
                            } catch (NumberFormatException e) {
                                System.out.println("Invalid ID! Please enter card ID.\n");
                                break;
                            }
                            if (client.buyCard(id)) {
                                System.out.println("Card bought successfully!\n");
                            } else {
                                System.out.println("Purchase failed!\n");
                            }
                            break;
                        case 5:
                            System.out.println("Enter card ID: ");
                            try {
                                id = Long.parseLong(input.nextLine().trim());
                            } catch (NumberFormatException e) {
                                System.out.println("Invalid ID! Please enter card ID.\n");
                                break;
                            }
                            System.out.println("Enter card price: ");
                            try {
                                price = Integer.parseInt(input.nextLine().trim());
                            } catch (NumberFormatException e) {
                                System.out.println("Invalid number! Please enter a selling price.\n");
                                break;
                            }
                            if (client.sellCard(id, price)) {
                                System.out.println("Card successfully sold!\n");
                            } else {
                                System.out.println("Selling failed! Check if you have card.\n");
                            }
                            break;
                        case 6:
                            if (autoTradingStatus.equals("OFF")) {
                                System.out.println("[Auto-Trading initiated!]\n");
                                client.clearNewCardsBought();
                                client.startAutoTrading();
                                autoTradingStatus = "ON";
                            } else {
                                System.out.println("[Auto-Trading stopped!]\n");
                                client.stopAutoTrading();
                                autoTradingStatus = "OFF";
                                ArrayList<Card> cardsBought = client.getNewCardsBought();
                                if (cardsBought.isEmpty()) {
                                    System.out.println("[No new cards were bought during auto-trading.]\n");
                                } else {
                                    System.out.println("Cards bought during auto-trading: ");
                                    for (Card card : cardsBought) {
                                        System.out.println(card);
                                    }
                                    System.out.println();
                                }
                            }
                            break;
                        case 7:
                            running = false;
                            client.stopAutoTrading();
                            System.out.println("\nThanks for playing!\n");
                            break;
                        default:
                            System.out.println("Invalid option! Please enter a number from 1 to 7:\n");
                            break;
                    }
                } catch (IOException e) {
                    System.err.println("Connection error: " + e.getMessage());
                    client.reconnect();
                    if (client.isConnected()) {
                        System.out.println("Reconnected. Please try again.");
                    } else {
                        System.out.println("Could not reconnect. Exiting......");
                        running = false;
                    }
                }
            }
        } finally {
            client.close();
        }
    }
}
