package com.reminduntildone.model;

public class CompletionRecord {
    public long id;
    public String itemUuid = "";
    public String title = "";
    public String tagName = "";
    public int tagColor = 0;
    public long completedAt;
    public boolean wasEarly;
    public boolean wasRepeating;
}
