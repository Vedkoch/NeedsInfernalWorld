package io.infernalworlds.gen;

/** Supplies the dry surface Y of a column, or NONE if the column is unusable (liquid, crater, void). */
@FunctionalInterface
public interface Surface {
    int NONE = Integer.MIN_VALUE;

    int topY(int x, int z);
}
