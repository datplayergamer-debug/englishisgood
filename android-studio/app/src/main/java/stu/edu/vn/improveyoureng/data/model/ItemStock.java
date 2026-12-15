package stu.edu.vn.improveyoureng.data.model;

public final class ItemStock {
    public final long balance;
    public final int quantity, price, capacity;
    public final boolean available;

    public ItemStock(long balance, int quantity, int price, int capacity, boolean available) {
        this.balance = balance;
        this.quantity = quantity;
        this.price = price;
        this.capacity = capacity;
        this.available = available;
    }
}
