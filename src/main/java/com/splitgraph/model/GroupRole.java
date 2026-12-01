package com.splitgraph.model;

public enum GroupRole {
    OWNER,
    ADMIN,
    MEMBER,
    VIEWER;

    public boolean canManageGroup() {
        return this == OWNER || this == ADMIN;
    }

    public boolean canWriteExpenses() {
        return this == OWNER || this == ADMIN || this == MEMBER;
    }
}
