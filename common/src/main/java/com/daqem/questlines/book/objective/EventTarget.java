package com.daqem.questlines.book.objective;

/**
 * What kind of thing an event objective preset targets, which decides the JSON fields it reads
 * and the Arc condition it generates.
 */
public enum EventTarget {
    /** Reads {@code block} or {@code blocks}; generates {@code arc:blocks}. */
    BLOCK("block", "blocks", "arc:blocks", "blocks"),
    /** Reads {@code item} or {@code items}; generates {@code arc:items}. */
    ITEM("item", "items", "arc:items", "items"),
    /** Reads {@code entity} or {@code entities}; generates {@code arc:entity_types}. */
    ENTITY("entity", "entities", "arc:entity_types", "entity_types"),
    /** No target field. */
    NONE(null, null, null, null);

    public final String singleField;
    public final String listField;
    public final String conditionType;
    public final String conditionField;

    EventTarget(String singleField, String listField, String conditionType, String conditionField) {
        this.singleField = singleField;
        this.listField = listField;
        this.conditionType = conditionType;
        this.conditionField = conditionField;
    }
}
