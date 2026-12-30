package com.reminduntildone.model;

import java.util.UUID;

public class Tag {
    public long id;
    public String uuid = UUID.randomUUID().toString();
    public String name = "";
    public int colorHex = 0xFF6366F1;

    public Tag() {}

    public Tag(long id, String uuid, String name, int colorHex) {
        this.id = id;
        this.uuid = uuid;
        this.name = name;
        this.colorHex = colorHex;
    }
}
