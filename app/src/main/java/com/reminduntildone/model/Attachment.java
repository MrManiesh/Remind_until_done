package com.reminduntildone.model;

import java.util.UUID;

public class Attachment {
    public enum Type {
        WEB_LINK(0),
        LOCAL_REFERENCE(1),
        INTERNAL_COPY(2);

        public final int code;

        Type(int code) {
            this.code = code;
        }

        public static Type fromCode(int code) {
            for (Type value : values()) {
                if (value.code == code) return value;
            }
            return LOCAL_REFERENCE;
        }
    }

    public long id;
    public String uuid = UUID.randomUUID().toString();
    public long itemId;
    public Type type = Type.WEB_LINK;
    public String displayName = "";
    public String uriOrPath = "";
    public String mimeType = "";
    public String contextNote = "";
    public long createdAt;
}
