package com.daqem.questlines.book.objective;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EventTargetTest {

    @Test
    void eachTargetNamesItsFieldsAndArcCondition() {
        assertEquals("block", EventTarget.BLOCK.singleField);
        assertEquals("blocks", EventTarget.BLOCK.listField);
        assertEquals("arc:blocks", EventTarget.BLOCK.conditionType);
        assertEquals("blocks", EventTarget.BLOCK.conditionField);

        assertEquals("item", EventTarget.ITEM.singleField);
        assertEquals("items", EventTarget.ITEM.listField);
        assertEquals("arc:items", EventTarget.ITEM.conditionType);
        assertEquals("items", EventTarget.ITEM.conditionField);

        assertEquals("entity", EventTarget.ENTITY.singleField);
        assertEquals("entities", EventTarget.ENTITY.listField);
        assertEquals("arc:entity_types", EventTarget.ENTITY.conditionType);
        assertEquals("entity_types", EventTarget.ENTITY.conditionField);
    }

    @Test
    void noneHasNoFields() {
        assertNull(EventTarget.NONE.singleField);
        assertNull(EventTarget.NONE.listField);
        assertNull(EventTarget.NONE.conditionType);
        assertNull(EventTarget.NONE.conditionField);
        assertEquals(EventTarget.NONE, EventTarget.valueOf("NONE"));
    }
}
