package com.rubbas.repairflow.config;

public final class AppConstants {

    private AppConstants() {
    }

    // User roles
    public static final String ROLE_OWNER = "owner";
    public static final String ROLE_RECEPTION = "reception";
    public static final String ROLE_TECHNICIAN = "technician";
    public static final String ROLE_CUSTOMER = "customer";

    // Repair statuses
    public static final String STATUS_RECEIVED = "received";
    public static final String STATUS_INSPECTION = "under_inspection";
    public static final String STATUS_AWAITING_APPROVAL = "awaiting_approval";
    public static final String STATUS_APPROVED = "approved";
    public static final String STATUS_IN_REPAIR = "in_repair";
    public static final String STATUS_AWAITING_PARTS = "awaiting_parts";
    public static final String STATUS_QUALITY_TESTING = "quality_testing";
    public static final String STATUS_READY = "ready_for_pickup";
    public static final String STATUS_DELIVERED = "delivered";
    public static final String STATUS_CANCELLED = "cancelled";
    public static final String STATUS_UNREPAIRABLE = "unrepairable";

    // Repair priorities
    public static final String PRIORITY_LOW = "low";
    public static final String PRIORITY_NORMAL = "normal";
    public static final String PRIORITY_HIGH = "high";
    public static final String PRIORITY_URGENT = "urgent";

    // Estimate statuses
    public static final String ESTIMATE_DRAFT = "draft";
    public static final String ESTIMATE_SENT = "sent";
    public static final String ESTIMATE_APPROVED = "approved";
    public static final String ESTIMATE_DECLINED = "declined";
    public static final String ESTIMATE_REVISED = "revised";
    public static final String ESTIMATE_EXPIRED = "expired";

    // Payment statuses
    public static final String PAYMENT_UNPAID = "unpaid";
    public static final String PAYMENT_PARTIAL = "partial";
    public static final String PAYMENT_PAID = "paid";

    // Firestore collections
    public static final String USERS = "users";
    public static final String SHOPS = "shops";
    public static final String STAFF_ASSIGNMENTS = "staffAssignments";
    public static final String CUSTOMERS = "customers";
    public static final String DEVICES = "devices";
    public static final String REPAIR_TICKETS = "repairTickets";
    public static final String REPAIR_EVENTS = "repairEvents";
    public static final String REPAIR_ESTIMATES = "repairEstimates";
    public static final String ESTIMATE_APPROVALS = "estimateApprovals";
    public static final String INVENTORY_PARTS = "inventoryParts";
    public static final String STOCK_MOVEMENTS = "stockMovements";
    public static final String PART_RESERVATIONS = "partReservations";
    public static final String INVOICES = "invoices";
    public static final String WARRANTIES = "warranties";
    public static final String NOTIFICATIONS = "notifications";
    public static final String SHOP_SETTINGS = "shopSettings";
    public static final String SERVICE_FAQS = "serviceFAQs";

    // Intent extras
    public static final String EXTRA_USER_ID = "user_id";
    public static final String EXTRA_SHOP_ID = "shop_id";
    public static final String EXTRA_TICKET_ID = "ticket_id";
    public static final String EXTRA_DEVICE_ID = "device_id";
    public static final String EXTRA_CUSTOMER_ID = "customer_id";

}