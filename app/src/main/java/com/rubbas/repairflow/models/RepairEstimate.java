package com.rubbas.repairflow.models;

import java.util.Date;

public class RepairEstimate {

    public String estimateId;
    public String ticketId;
    public String shopId;

    public int version;

    public String description;
    public String status;
    public String createdBy;

    public long partsTotalInPaisa;
    public long laborTotalInPaisa;
    public long otherChargesInPaisa;
    public long discountInPaisa;
    public long taxInPaisa;
    public long totalInPaisa;

    public Date validUntil;
    public Date createdAt;
    public Date updatedAt;

    public RepairEstimate() {
    }

    public long calculateTotal() {

        if (partsTotalInPaisa < 0
                || laborTotalInPaisa < 0
                || otherChargesInPaisa < 0
                || discountInPaisa < 0
                || taxInPaisa < 0) {

            throw new IllegalArgumentException(
                    "Estimate amounts cannot be negative"
            );
        }

        long subtotal = Math.addExact(
                partsTotalInPaisa,
                laborTotalInPaisa
        );

        subtotal = Math.addExact(
                subtotal,
                otherChargesInPaisa
        );

        if (discountInPaisa > subtotal) {
            throw new IllegalArgumentException(
                    "Discount cannot exceed subtotal"
            );
        }

        return Math.addExact(
                subtotal - discountInPaisa,
                taxInPaisa
        );
    }

}
