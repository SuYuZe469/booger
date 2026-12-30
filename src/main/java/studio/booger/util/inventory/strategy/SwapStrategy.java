package studio.booger.util.inventory.strategy;

import studio.booger.util.inventory.Result;

public interface SwapStrategy {
    boolean swap(Result result);

    boolean swapBack(int last, Result result);
}
