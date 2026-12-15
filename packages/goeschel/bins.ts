/** Bin labels: each bin is ×1.82 the previous one. */
export const goeschelBins = ["1", "1.82", "3.30", "6.01", "10.9", "≥19.8"] as const;

/** Expected share of balls per bin: ½, ¼, ⅛ … and the last bin keeps the remainder. */
export const goeschelShares = ["½", "¼", "⅛", "1/16", "1/32", "1/32"] as const;
