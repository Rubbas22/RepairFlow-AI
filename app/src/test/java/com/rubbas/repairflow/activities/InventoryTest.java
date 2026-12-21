package com.rubbas.repairflow.activities;
public class InventoryTest {
    static int passed;
    static void check(boolean ok){if(!ok)throw new AssertionError();passed++;}
    static void invalid(Runnable r){try{r.run();throw new AssertionError();}catch(IllegalArgumentException | ArithmeticException expected){passed++;}}
    @org.junit.Test public void inventoryChecks(){passed=0;
        check(StockMath.balance(5,-3)==2);
        check(StockMath.balance(2,-2)==0);
        check(StockMath.balance(0,5)==5);
        invalid(()->StockMath.balance(2,-3));
        invalid(()->StockMath.balance(1000000,1));
        invalid(()->StockMath.balance(2,0));
        check(StockMath.quantity("0",true)==0);
        invalid(()->StockMath.quantity("0",false));
        invalid(()->StockMath.quantity("-1",true));
        invalid(()->StockMath.quantity("1.5",false));
        check(StockMath.price("12.01")==1201);
        invalid(()->StockMath.price("1.234"));
        invalid(()->StockMath.price("-5"));
        invalid(()->StockMath.price("10000000.01"));
        check(StockMath.eligible("in_repair","approved"));
        check(!StockMath.eligible("in_repair","sent"));
        check(!StockMath.eligible("delivered","approved"));
        check(StockMath.cost(250,-3,1201)==3853);
        invalid(()->StockMath.cost(0,-1,-1));
        invalid(()->StockMath.cost(Long.MAX_VALUE,-2,100));
        org.junit.Assert.assertEquals(20,passed);
    }
}
