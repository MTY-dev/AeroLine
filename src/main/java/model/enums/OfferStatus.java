package model.enums;

public enum OfferStatus {
    OFFERED, ACCEPTED, DECLINED, EXPIRED;

    @Override
    public String toString() {
        return name().charAt(0)
                + name().substring(1).toLowerCase()
                .replace('_', ' ');
    }
}