import java.util.Objects;

public class Card implements Comparable<Card> {
    private long ID;
    private int price;
    private String name;

    public enum Rank {
        UNIQUE, RARE, UNCOMMON, COMMON
    }

    public Rank rank;

    public Card (long ID, String name, Rank rank, int price) {
    this.ID = ID;
    this.name = name;
    this.rank = rank;
    this.price = price;
    }

    public int compareTo(Card other) {
    //compare card ranks
        int result = this.rank.compareTo(other.rank);
        if (result != 0) { return result; }
    //compare card names
        result = this.name.compareTo(other.name);
        if (result != 0) { return result; }
    //compare card IDs
       return Long.compare(this.ID, other.ID);
    }

    public int getPrice() { return price; }

    public long getID() { return ID; }

    @Override
    public boolean equals(Object other) {
        if (other instanceof Card) {
            Card otherCard = (Card) other;
            return this.name.equals(otherCard.name) && this.rank.equals(otherCard.rank);
        } else {
            return false;
        }
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, rank);
    }

    @Override
    public String toString() {
        return ID + ": " + name + " ["  + rank + "] - " +  price + " credit(s)";
    }
}
