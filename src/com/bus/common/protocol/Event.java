package com.bus.common.protocol;

import com.google.gson.JsonElement;

public class Event {
    private String type = "EVENT";
    private String event;
    private JsonElement data;

    public Event() {}

    public Event(String event, JsonElement data) {
        this.type = "EVENT";
        this.event = event;
        this.data = data;
    }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getEvent() { return event; }
    public void setEvent(String event) { this.event = event; }

    public JsonElement getData() { return data; }
    public void setData(JsonElement data) { this.data = data; }
}
