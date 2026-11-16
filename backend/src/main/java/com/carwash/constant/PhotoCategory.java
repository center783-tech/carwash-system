package com.carwash.constant;

/** 洗車前照片分類 */
public enum PhotoCategory {
    INTERIOR("車內"),
    EXTERIOR("車外");

    private final String label;

    PhotoCategory(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
