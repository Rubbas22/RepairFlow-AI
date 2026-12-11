package com.rubbas.repairflow.models;

import java.util.Date;

public class User {

    public String uid;
    public String fullName;
    public String email;
    public String phone;
    public String role;
    public String shopId;
    public String profileImageUrl;

    public boolean active;

    public Date createdAt;
    public Date updatedAt;

    public User() {
        // Required for database deserialization.
    }

}