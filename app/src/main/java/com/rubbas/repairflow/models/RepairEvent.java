package com.rubbas.repairflow.models;

import java.util.Date;

public class RepairEvent {

    public String eventId;
    public String ticketId;
    public String shopId;

    public String eventType;
    public String actorId;

    public String previousStatus;
    public String newStatus;

    public String notes;

    public boolean customerVisible;

    public Date timestamp;

    public RepairEvent() {
    }

}