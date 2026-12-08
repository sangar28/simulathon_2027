package com.simulathon.entity;

public enum OptionLabel {
    A(1),
    B(2),
    C(3),
    D(4);

    private final int defaultOrder;

    OptionLabel(int defaultOrder) {
        this.defaultOrder = defaultOrder;
    }

    public int getDefaultOrder() {
        return defaultOrder;
    }
}
