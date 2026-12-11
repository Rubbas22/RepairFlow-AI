package com.rubbas.repairflow.models;

import java.util.Date;

public class Shop {

    public String shopId;
    public String shopName;
    public String ownerId;

    public String address;
    public String contact;
    public String email;
    public String operatingHours;
    public String logoUrl;

    public String currencyCode = "PKR";

    public boolean active;

    public Date createdAt;
    public Date updatedAt;

    public Shop() {
    }

}