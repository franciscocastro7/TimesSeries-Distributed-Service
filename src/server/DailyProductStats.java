package server;

public class DailyProductStats {
    private int totalQuantity;
    private double totalValue;
    private double maxUnitPrice;

    public DailyProductStats(int totalQuantity, double totalValue, double maxUnitPrice) {
        this.totalQuantity = totalQuantity;
        this.totalValue = totalValue;
        this.maxUnitPrice = maxUnitPrice;
    }
    
    public int getTotalQuantity() {
        return totalQuantity;
    }

    public double getTotalValue() {
        return totalValue;
    }

    public double getMaxUnitPrice() {
        return maxUnitPrice;
    }
    
}
