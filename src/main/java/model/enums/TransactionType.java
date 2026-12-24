package model.enums;

public enum TransactionType {
    TOPUP, PAYMENT, REFUND;

    @Override
    public String toString() {
        return name().charAt(0)
                + name().substring(1).toLowerCase()
                .replace('_', ' ');
    }
}