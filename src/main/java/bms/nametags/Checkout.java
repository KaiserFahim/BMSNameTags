package bms.nametags;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Shared payment policy. A pending save keeps the buyer locked against repeated clicks. */
final class Checkout {
    enum Result { PURCHASED, OWNED, BUSY, INSUFFICIENT, REFUNDED }
    interface Account {
        boolean owned(); boolean debit(); void grant();
        CompletionStage<Void> save(); void revoke(); void refund();
    }
    private final Set<UUID> busy=ConcurrentHashMap.newKeySet();
    boolean busy(UUID id){return busy.contains(id);}
    void buy(UUID id,Account account,Consumer<Runnable> main,Consumer<Result> done){
        if(!busy.add(id)){done.accept(Result.BUSY);return;}
        boolean charged=false,granted=false;
        try {
            if(account.owned()){busy.remove(id);done.accept(Result.OWNED);return;}
            if(!account.debit()){busy.remove(id);done.accept(Result.INSUFFICIENT);return;}
            charged=true;account.grant();granted=true;
            account.save().whenComplete((ignored,error)->main.accept(()->{
                try {
                    if(error!=null){try{account.revoke();}finally{account.refund();}done.accept(Result.REFUNDED);}
                    else done.accept(Result.PURCHASED);
                }finally{busy.remove(id);}
            }));
        }catch(RuntimeException error){
            try {try{if(granted)account.revoke();}finally{if(charged)account.refund();}}
            finally{busy.remove(id);}
            done.accept(Result.REFUNDED);
        }
    }
}
