package com.kosign.bizweb_lms.model.status;

/**
 * Kinds of organization units, from the widest to the narrowest. A unit may sit under a unit of the
 * same or a wider kind (a Team under a Department, a Department under a Department), never under a
 * narrower one (a Branch cannot sit under a Team).
 */
public enum OrgUnitType {
    GROUP(0, "Organization Group"),
    COMPANY(1, "Company"),
    SUBSIDIARY(2, "Subsidiary"),
    BRANCH(3, "Branch"),
    BUSINESS_UNIT(4, "Business Unit"),
    DIVISION(5, "Division"),
    DEPARTMENT(6, "Department"),
    SECTION(7, "Section"),
    TEAM(8, "Team");

    private final int rank;
    private final String label;

    OrgUnitType(int rank, String label) {
        this.rank = rank;
        this.label = label;
    }

    public int rank() {
        return rank;
    }

    public String label() {
        return label;
    }

    /** True when a unit of this kind may be placed directly under a unit of {@code parent} kind. */
    public boolean mayBeUnder(OrgUnitType parent) {
        return parent == null || rank >= parent.rank;
    }
}
