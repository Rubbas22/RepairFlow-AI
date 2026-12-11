package com.rubbas.repairflow.models;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class InventoryPart {

    public String partId;
    public String shopId;

    public String name;
    public String category;
    public String sku;
    public String supplierReference;

    public List<String> compatibleModels =
            new ArrayList<>();

    public int onHandQuantity;
    public int reservedQuantity;
    public int reorderThreshold;

    public long purchaseCostInPaisa;
    public long sellingPriceInPaisa;

    public boolean active;

    public Date createdAt;
    public Date updatedAt;

    public InventoryPart() {
    }

    public int calculateAvailableQuantity() {
        return onHandQuantity - reservedQuantity;
    }

    public boolean isLowStock() {
        return calculateAvailableQuantity()
                <= reorderThreshold;
    }

    public boolean hasAvailableStock(int quantity) {
        return quantity > 0
                && calculateAvailableQuantity() >= quantity;
    }

}