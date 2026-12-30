package com.reminduntildone.model;

import java.util.UUID;

public class ChecklistItem {
    public long id;
    public String uuid = UUID.randomUUID().toString();
    public long itemId;
    public String text = "";
    public boolean isChecked = false;
    public int sortOrder = 0;

    public ChecklistItem() {}

    public ChecklistItem(String text, boolean isChecked) {
        this.text = text;
        this.isChecked = isChecked;
    }

    public ChecklistItem copy() {
        ChecklistItem c = new ChecklistItem();
        c.id = id;
        c.uuid = uuid;
        c.itemId = itemId;
        c.text = text;
        c.isChecked = isChecked;
        c.sortOrder = sortOrder;
        return c;
    }
}
