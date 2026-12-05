package bms.nametags;
import java.util.*;
import java.util.concurrent.*;
final class CheckoutTests {
    static final class Fake implements Checkout.Account {
        boolean owned;int balance=1000,debits,refunds,price=200;CompletableFuture<Void> saved=new CompletableFuture<>();
        public boolean owned(){return owned;}
        public boolean debit(){if(balance<price)return false;balance-=price;debits++;return true;}
        public void grant(){owned=true;}
        public CompletionStage<Void> save(){return saved;}
        public void revoke(){owned=false;}
        public void refund(){balance+=price;refunds++;}
    }
    static void check(boolean ok){if(!ok)throw new IllegalStateException("Tag checkout policy failed");}
    static int run(){
        int count=0;UUID id=UUID.randomUUID();Checkout c=new Checkout();List<Checkout.Result> out=new ArrayList<>();
        Fake a=new Fake();c.buy(id,a,Runnable::run,out::add);check(c.busy(id)&&a.balance==800);count++;
        c.buy(id,a,Runnable::run,out::add);check(out.getLast()==Checkout.Result.BUSY&&a.debits==1);count++;
        a.saved.complete(null);check(!c.busy(id)&&a.owned&&out.getLast()==Checkout.Result.PURCHASED);count++;
        c.buy(id,a,Runnable::run,out::add);check(out.getLast()==Checkout.Result.OWNED&&a.debits==1);count++;
        Fake poor=new Fake();poor.balance=199;c.buy(id,poor,Runnable::run,out::add);check(out.getLast()==Checkout.Result.INSUFFICIENT&&!poor.owned&&poor.debits==0);count++;
        Fake failure=new Fake();c.buy(id,failure,Runnable::run,out::add);failure.saved.completeExceptionally(new IllegalStateException("simulated save failure"));check(out.getLast()==Checkout.Result.REFUNDED&&failure.balance==1000&&failure.refunds==1&&!failure.owned&&!c.busy(id));count++;
        Fake owned=new Fake();owned.owned=true;c.buy(id,owned,Runnable::run,out::add);check(out.getLast()==Checkout.Result.OWNED&&owned.debits==0);count++;
        for(int price:new int[]{100,150}){Fake color=new Fake();color.price=price;c.buy(id,color,Runnable::run,out::add);color.saved.complete(null);check(color.balance==1000-price&&color.owned&&color.debits==1);count++;c.buy(id,color,Runnable::run,out::add);check(color.debits==1&&color.balance==1000-price&&out.getLast()==Checkout.Result.OWNED);count++;}
        return count;
    }
    public static void main(String[] args){System.out.println("Checkout tests passed: "+run());}
}
