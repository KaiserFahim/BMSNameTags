/*
 * Decompiled with CFR 0.152.
 */
package bms.nametags;

import bms.nametags.Checkout;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

final class CheckoutTests {
    CheckoutTests() {
    }

    static void check(boolean bl) {
        if (!bl) {
            throw new IllegalStateException("Tag checkout policy failed");
        }
    }

    static int run() {
        int n = 0;
        UUID uUID = UUID.randomUUID();
        Checkout checkout = new Checkout();
        ArrayList arrayList = new ArrayList();
        Fake fake = new Fake();
        checkout.buy(uUID, fake, Runnable::run, arrayList::add);
        CheckoutTests.check(checkout.busy(uUID) && fake.balance == 800);
        ++n;
        checkout.buy(uUID, fake, Runnable::run, arrayList::add);
        CheckoutTests.check(arrayList.getLast() == Checkout.Result.BUSY && fake.debits == 1);
        ++n;
        fake.saved.complete(null);
        CheckoutTests.check(!checkout.busy(uUID) && fake.owned && arrayList.getLast() == Checkout.Result.PURCHASED);
        ++n;
        checkout.buy(uUID, fake, Runnable::run, arrayList::add);
        CheckoutTests.check(arrayList.getLast() == Checkout.Result.OWNED && fake.debits == 1);
        ++n;
        Fake fake2 = new Fake();
        fake2.balance = 199;
        checkout.buy(uUID, fake2, Runnable::run, arrayList::add);
        CheckoutTests.check(arrayList.getLast() == Checkout.Result.INSUFFICIENT && !fake2.owned && fake2.debits == 0);
        ++n;
        Fake fake3 = new Fake();
        checkout.buy(uUID, fake3, Runnable::run, arrayList::add);
        fake3.saved.completeExceptionally(new IllegalStateException("simulated save failure"));
        CheckoutTests.check(arrayList.getLast() == Checkout.Result.REFUNDED && fake3.balance == 1000 && fake3.refunds == 1 && !fake3.owned && !checkout.busy(uUID));
        ++n;
        Fake fake4 = new Fake();
        fake4.owned = true;
        checkout.buy(uUID, fake4, Runnable::run, arrayList::add);
        CheckoutTests.check(arrayList.getLast() == Checkout.Result.OWNED && fake4.debits == 0);
        ++n;
        for (int n2 : new int[]{100, 150}) {
            Fake fake5 = new Fake();
            fake5.price = n2;
            checkout.buy(uUID, fake5, Runnable::run, arrayList::add);
            fake5.saved.complete(null);
            CheckoutTests.check(fake5.balance == 1000 - n2 && fake5.owned && fake5.debits == 1);
            ++n;
            checkout.buy(uUID, fake5, Runnable::run, arrayList::add);
            CheckoutTests.check(fake5.debits == 1 && fake5.balance == 1000 - n2 && arrayList.getLast() == Checkout.Result.OWNED);
            ++n;
        }
        return n;
    }

    public static void main(String[] stringArray) {
        System.out.println("Checkout tests passed: " + CheckoutTests.run());
    }

    static final class Fake
    implements Checkout.Account {
        boolean owned;
        int balance = 1000;
        int debits;
        int refunds;
        int price = 200;
        CompletableFuture<Void> saved = new CompletableFuture();

        Fake() {
        }

        @Override
        public boolean owned() {
            return this.owned;
        }

        @Override
        public boolean debit() {
            if (this.balance < this.price) {
                return false;
            }
            this.balance -= this.price;
            ++this.debits;
            return true;
        }

        @Override
        public void grant() {
            this.owned = true;
        }

        @Override
        public CompletionStage<Void> save() {
            return this.saved;
        }

        @Override
        public void revoke() {
            this.owned = false;
        }

        @Override
        public void refund() {
            this.balance += this.price;
            ++this.refunds;
        }
    }
}

