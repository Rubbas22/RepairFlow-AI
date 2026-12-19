package com.rubbas.repairflow.activities;

final class StockMath {
    static long quantity(String input, boolean allowZero) {
        long q=Long.parseLong(input.trim());
        if(q<(allowZero?0:1)||q>1000000) throw new IllegalArgumentException();
        return q;
    }
    static long price(String input) {
        if(!input.matches("[0-9]{1,8}([.][0-9]{1,2})?"))throw new IllegalArgumentException();
        long n=new java.math.BigDecimal(input).movePointRight(2).longValueExact();
        if(n>1000000000L)throw new IllegalArgumentException();
        return n;
    }
    static long balance(long before,long delta){
        long next=Math.addExact(before,delta);
        if(before<0||before>1000000||delta==0||next<0||next>1000000)throw new IllegalArgumentException();
        return next;
    }
    static boolean eligible(String status,String approval){
        return "in_repair".equals(status)&&"approved".equals(approval);
    }
    static long cost(long total,long delta,long price){
        if(delta>=0||price<0)throw new IllegalArgumentException();
        return Math.addExact(total,Math.multiplyExact(-delta,price));
    }
}
