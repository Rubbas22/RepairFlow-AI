package com.rubbas.repairflow.models;

import java.util.Date;

public class Customer {

    public String customerId;
    public String shopId;
    public String linkedUserId;

    public String name;
    public String phone;
    public String email;
    public String address;

    public boolean active;

    public Date createdAt;
    public Date updatedAt;

    public Customer() {
    }

}