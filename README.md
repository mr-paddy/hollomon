# Hollomon Trading Cards

A networked card-trading game client in Java, written for a first-year OOP
assignment (Royal Holloway). The university ran a shared trading server;
every student's client connected over a socket to buy and sell cards
against each other with a line-based text protocol.

```
1. List my cards
2. Show my credits
3. List available cards
4. Buy card
5. Sell card
6. Auto-trading [Status: OFF]
7. Exit
```

## Classes

```
Card           - one card (id, name, rank, price); sorts by rank/name/id,
                 equal cards (same name + rank) count as duplicates
HollomonClient - all server I/O: login, card-list parsing, buy/sell/credits,
                 auto-reconnect, and the auto-trading background thread
HollomonGame   - the menu front end
```

## Auto-trading

A background thread that trades while you keep using the menu. Each cycle it
buys the cheapest offered card it doesn't own (preferring the rarest rank it
can afford) and sells any duplicates at a fixed price per rank. A single lock
guards the socket so the menu and the trader never interleave requests.

## Run

The university server is no longer available, so the repo includes a small
mock server that speaks the same protocol:

```bash
cd src
javac *.java
javac -cp . ../test/MockHollomonServer.java -d .
java MockHollomonServer 1812 &
java HollomonGame localhost 1812
```

Any username and password log in on the mock. Without arguments,
`java HollomonGame` dials the original university server address.

## AI assistance

Built as coursework with AI (Claude) used for design guidance, debugging
help, and test planning — the code itself was written by hand, as declared
in the submitted report.
