package com.rubbas.repairflow.models;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class RepairTicket {

    public String ticketId;
    public String ticketNumber;

    public String shopId;
    public String customerId;
    public String deviceId;

    public String assignedTechnicianId;
    public String createdBy;

    public String reportedIssue;
    public String physicalCondition;

    public List<String> accessoriesReceived =
            new ArrayList<>();

    public String status;
    public String priority;
    public String approvalStatus;

    public boolean approvalRequired;

    public Date estimatedCompletionAt;

    public Date createdAt;
    public Date updatedAt;
    public Date completedAt;
    public Date deliveredAt;

    public RepairTicket() {
    }

}