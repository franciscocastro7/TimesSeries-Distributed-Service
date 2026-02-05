package server;

import java.time.LocalTime;

public class Event {
    private String product;
    private int quantity;
    private double unitPrice;
    private LocalTime time;

    public Event(String product, int quantity, double unitPrice, LocalTime time) {
        this.product = product;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.time = time;
    }

    public String getProduct() {
        return product;
    }

    public int getQuantity() {
        return quantity;
    }

    public double getUnitPrice() {
        return unitPrice;
    }

    public LocalTime getTime() {
        return time;
    }

    public double getTotalPrice() {
        return unitPrice * quantity;
    }

}

