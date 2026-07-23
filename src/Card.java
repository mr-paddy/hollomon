import java.util.Objects;

/**
 * A Hollomon trading card. Cards sort by rank (UNIQUE first), then name,
 * then ID. Two cards are equal when they share a name and rank — that is
 * how duplicates are detected, regardless of ID or price.
 */
public class Card implements Comparable<Card> {

    public enum Rank {
        UNIQUE, RARE, UNCOMMON, COMMON
    }

    private final long id;
    private final String name;
    private final Rank rank;
    private final int price;

    public Card(long id, String name, Rank rank, int price) {
        this.id = id;
        this.name = name;
        this.rank = rank;
        this.price = price;
    }

    public long getID() {
        return id;
    }

    public Rank getRank() {
        return rank;
    }

    public int getPrice() {
        return price;
    }

    /** Sort by rank first, then name, then ID. */
    @Override
    public int compareTo(Card other) {
        int result = this.rank.compareTo(other.rank);
        if (result != 0) {
            return result;
        }
        result = this.name.compareTo(other.name);
        if (result != 0) {
            return result;
        }
        return Long.compare(this.id, other.id);
    }

    /** Cards with the same name and rank count as duplicates of each other. */
    @Override
    public boolean equals(Object other) {
        if (!(other instanceof Card)) {
            return false;
        }
        Card otherCard = (Card) other;
        return name.equals(otherCard.name) && rank == otherCard.rank;
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, rank);
    }

    @Override
    public String toString() {
        return id + ": " + name + " [" + rank + "] - " + price + " credit(s)";
    }
}
