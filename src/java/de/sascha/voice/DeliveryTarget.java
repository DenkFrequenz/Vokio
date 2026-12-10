package de.sascha.voice;

/** Exactly one chosen insertion authority per delivery. Never try a second editor bridge. */
interface DeliveryTarget {
    /** Main thread only. Must not retry internally; see {@link TextDelivery.Attempt}. */
    TextDelivery.Attempt deliver(String text);

    /**
     * Dictation target that can insert the original early and refine only its own untouched range.
     * Editor reads happen off the main thread; callbacks run once on the main thread.
     */
    interface Progressive extends DeliveryTarget {
        /** ready is re-checked right before the write; Insert.NONE leaves the target unspent. */
        void early(String original,java.util.function.BooleanSupplier ready,java.util.function.Consumer<ProgressiveInsertion.Insert> done);
        /** At most one replacement of the region returned through early; live re-checked before writing. */
        void refine(ProgressiveInsertion.Region region,String finalText,java.util.function.BooleanSupplier live,java.util.function.Consumer<ProgressiveInsertion.Refine> done);
    }
}
