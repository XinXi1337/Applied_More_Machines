package com.appliedmoremachines.genebank;

public enum GeneBankTraits {
    PRODUCTIVITY(new int[]{1,8,32,64}, new int[]{0x276234,0x233e9b,0x672680,0x991f32}),
    WEATHER(new int[]{1,2,8}, new int[]{0x276234,0x672680,0x991f32}),
    BEHAVIOR(new int[]{1,8,8}, new int[]{0x276234,0x672680,0x991f32}),
    TEMPER(new int[]{1,2,4,8}, new int[]{0x672680,0x991f32,0x233e9b,0x276234}),
    ENDURANCE(new int[]{1,8,32,64}, new int[]{0x276234,0x233e9b,0x672680,0x991f32});

    public static final int COUNT = 5;
    private static final GeneBankTraits[] ORDER = values();
    private final int[] costs, colors;

    GeneBankTraits(int[] costs, int[] colors) { this.costs = costs; this.colors = colors; }
    public static GeneBankTraits at(int i) { return ORDER[i]; }
    public int maximum() { return costs.length - 1; }
    public int clamp(int value) { return Math.clamp(value, 0, maximum()); }
    public int color(int level) { return 0xff000000 | colors[clamp(level)]; }
    public int cost(int level) {
        int sum = 0;
        for (int i = 0; i <= clamp(level); i++) sum += costs[i];
        return sum;
    }
    public String key() { return "gui.ae2mm.gene_bank." + name().toLowerCase(java.util.Locale.ROOT); }
}
