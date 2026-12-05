/*
 * Decompiled with CFR 0.152.
 */
package bms.nametags;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

final class Checkout {
    private final Set<UUID> busy = ConcurrentHashMap.newKeySet();

    Checkout() {
    }

    boolean busy(UUID uUID) {
        return this.busy.contains(uUID);
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    void buy(UUID uUID, Account account, Consumer<Runnable> consumer, Consumer<Result> consumer2) {
        if (!this.busy.add(uUID)) {
            consumer2.accept(Result.BUSY);
            return;
        }
        boolean bl = false;
        boolean bl2 = false;
        try {
            if (account.owned()) {
                this.busy.remove(uUID);
                consumer2.accept(Result.OWNED);
                return;
            }
            if (!account.debit()) {
                this.busy.remove(uUID);
                consumer2.accept(Result.INSUFFICIENT);
                return;
            }
            bl = true;
            account.grant();
            bl2 = true;
            account.save().whenComplete((void_, throwable) -> consumer.accept(() -> {
                block8: {
                    try {
                        if (throwable != null) {
                            try {
                                account.revoke();
                            }
                            finally {
                                account.refund();
                            }
                            consumer2.accept(Result.REFUNDED);
                            break block8;
                        }
                        consumer2.accept(Result.PURCHASED);
                    }
                    finally {
                        this.busy.remove(uUID);
                    }
                }
            }));
        }
        catch (RuntimeException runtimeException) {
            try {
                try {
                    if (bl2) {
                        account.revoke();
                    }
                }
                finally {
                    if (bl) {
                        account.refund();
                    }
                }
            }
            finally {
                this.busy.remove(uUID);
            }
            consumer2.accept(Result.REFUNDED);
        }
    }

    static enum Result {
        PURCHASED,
        OWNED,
        BUSY,
        INSUFFICIENT,
        REFUNDED;

    }

    static interface Account {
        public boolean owned();

        public boolean debit();

        public void grant();

        public CompletionStage<Void> save();

        public void revoke();

        public void refund();
    }
}

