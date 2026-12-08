package com.simulathon.entity;

/**
 * Competition phase identifiers aligned with the three official THIRAN 2027 Simulathon rounds.
 */
public enum PhaseCode {
    ROUND_1(1),
    ROUND_2(2),
    ROUND_3(3);

    private final int defaultOrder;

    PhaseCode(int defaultOrder) {
        this.defaultOrder = defaultOrder;
    }

    public int getDefaultOrder() {
        return defaultOrder;
    }
}
